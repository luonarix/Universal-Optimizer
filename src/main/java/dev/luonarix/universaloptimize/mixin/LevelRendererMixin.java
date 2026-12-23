package dev.luonarix.universaloptimize.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Matrix4f;
import dev.luonarix.universaloptimize.LodRenderChunkInfoAccess;
import dev.luonarix.universaloptimize.OptimizeConfig;
import dev.luonarix.universaloptimize.OptimizeStats;
import dev.luonarix.universaloptimize.client.FpsStabilizer;
import dev.luonarix.universaloptimize.client.LodTerrainRenderer;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Particle culling + giới hạn số particle mỗi tick, giảm bán kính quét mưa/tuyết,
 * ẩn section chunk xa khi LoD bật và lấy mẫu FPS cho bộ ổn định.
 */
@Mixin(net.minecraft.client.renderer.LevelRenderer.class)
public abstract class LevelRendererMixin {
    @Shadow
    @Final
    private ObjectArrayList<?> renderChunksInFrustum;

    @Unique
    private int uo$particleTick = Integer.MIN_VALUE;

    @Unique
    private int uo$particleCount;

    @Inject(
        method = "addParticleInternal(Lnet/minecraft/core/particles/ParticleOptions;ZZDDDDDD)Lnet/minecraft/client/particle/Particle;",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private void uo$limitParticle(
        ParticleOptions particleOptions,
        boolean overrideLimiter,
        boolean alwaysVisible,
        double x,
        double y,
        double z,
        double velocityX,
        double velocityY,
        double velocityZ,
        CallbackInfoReturnable<Particle> cir
    ) {
        if (!OptimizeConfig.enabled || !OptimizeConfig.particleOptimization) {
            return;
        }
        ParticleType<?> type = particleOptions.getType();
        if (type == ParticleTypes.EXPLOSION_EMITTER
            || type == ParticleTypes.EXPLOSION
            || type == ParticleTypes.DRAGON_BREATH
            || type == ParticleTypes.ELDER_GUARDIAN) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        long gameTime = minecraft.level.getGameTime();
        int currentTick = (int) gameTime;
        if (currentTick != this.uo$particleTick) {
            this.uo$particleTick = currentTick;
            this.uo$particleCount = 0;
        }
        int maxParticles = OptimizeConfig.maxParticlesPerTick;
        if (maxParticles > 0 && this.uo$particleCount >= maxParticles) {
            OptimizeStats.particlesCulled.increment();
            cir.setReturnValue(null);
            return;
        }
        int cullDistance = OptimizeConfig.effectiveDistance(OptimizeConfig.particleCullDistance);
        if (cullDistance > 0) {
            Vec3 cameraPos = minecraft.gameRenderer.getMainCamera().getPosition();
            double dx = x - cameraPos.x;
            double dy = y - cameraPos.y;
            double dz = z - cameraPos.z;
            double maxSquared = (double) cullDistance * (double) cullDistance;
            if (dx * dx + dy * dy + dz * dz > maxSquared) {
                OptimizeStats.particlesCulled.increment();
                cir.setReturnValue(null);
                return;
            }
        }
        this.uo$particleCount++;
    }

    @ModifyConstant(
        method = "renderSnowAndRain",
        constant = @Constant(intValue = 5),
        require = 0
    )
    private int uo$fastWeatherRadiusSmall(int original) {
        return uo$fastWeatherRadius(original);
    }

    @ModifyConstant(
        method = "renderSnowAndRain",
        constant = @Constant(intValue = 10),
        require = 0
    )
    private int uo$fastWeatherRadiusLarge(int original) {
        return uo$fastWeatherRadius(original);
    }

    @Unique
    private int uo$fastWeatherRadius(int original) {
        if (!OptimizeConfig.enabled || !OptimizeConfig.fastWeather) {
            return original;
        }
        int radius = Math.max(1, Math.min(10, OptimizeConfig.fastWeatherRadius));
        return Math.min(original, radius);
    }

    @Inject(method = "renderLevel", at = @At("HEAD"), require = 0)
    private void uo$sampleFrame(
        PoseStack poseStack,
        float tickDelta,
        long nanos,
        boolean renderBlockOutline,
        Camera camera,
        GameRenderer gameRenderer,
        LightTexture lightTexture,
        Matrix4f projectionMatrix,
        CallbackInfo ci
    ) {
        FpsStabilizer.onFrame(Minecraft.getInstance());
    }

    @Inject(
        method = "setupRender",
        at = @At("RETURN"),
        require = 0
    )
    private void uo$filterDistantVanillaSections(
        Camera camera,
        Frustum frustum,
        boolean hasForcedFrustum,
        boolean spectator,
        CallbackInfo ci
    ) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!LodTerrainRenderer.isActive(minecraft.level)) {
            LodTerrainRenderer.setFrustum(null);
            return;
        }
        if (frustum == null || camera == null) {
            LodTerrainRenderer.setFrustum(null);
            return;
        }
        LodTerrainRenderer.setFrustum(frustum);
        if (this.renderChunksInFrustum == null) {
            return;
        }
        Vec3 cameraPos = camera.getPosition();
        int hidden = 0;
        for (int i = this.renderChunksInFrustum.size() - 1; i >= 0; i--) {
            Object info = this.renderChunksInFrustum.get(i);
            if (!(info instanceof LodRenderChunkInfoAccess access)) {
                continue;
            }
            ChunkRenderDispatcher.RenderChunk renderChunk = access.uo$getChunk();
            BlockPos origin = renderChunk.getOrigin();
            if (LodTerrainRenderer.shouldHideSection(origin.getX(), origin.getZ(), cameraPos.x, cameraPos.z)) {
                this.renderChunksInFrustum.remove(i);
                hidden++;
            }
        }
        LodTerrainRenderer.recordHiddenSections(hidden);
    }

    @Inject(
        method = "renderLevel",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;renderChunkLayer(Lnet/minecraft/client/renderer/RenderType;Lcom/mojang/blaze3d/vertex/PoseStack;DDDLcom/mojang/math/Matrix4f;)V",
            ordinal = 2,
            shift = At.Shift.AFTER
        ),
        require = 0
    )
    private void uo$renderLodTerrain(
        PoseStack poseStack,
        float tickDelta,
        long nanos,
        boolean renderBlockOutline,
        Camera camera,
        GameRenderer gameRenderer,
        LightTexture lightTexture,
        Matrix4f projectionMatrix,
        CallbackInfo ci
    ) {
        Minecraft minecraft = Minecraft.getInstance();
        if (poseStack == null || projectionMatrix == null || camera == null
            || !LodTerrainRenderer.isActive(minecraft.level)) {
            return;
        }
        LodTerrainRenderer.render(poseStack, projectionMatrix, camera, tickDelta);
    }
}
