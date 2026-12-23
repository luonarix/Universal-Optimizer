package dev.luonarix.universaloptimize.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.luonarix.universaloptimize.OptimizeConfig;
import dev.luonarix.universaloptimize.OptimizeStats;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.Painting;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Culling entity phía client theo nhóm khoảng cách và bỏ render bóng đổ/Không
 * tạo cấp phát trong đường render: chỉ dùng tọa độ nguyên thủy.
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
    @Unique
    private static final ThreadLocal<BlockPos.MutableBlockPos> UO_SHADOW_POS =
        ThreadLocal.withInitial(BlockPos.MutableBlockPos::new);

    @Inject(
        method = "render",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private void uo$cullDistantEntity(
        Entity entity,
        double x,
        double y,
        double z,
        float yaw,
        float partialTick,
        PoseStack poseStack,
        MultiBufferSource bufferSource,
        int packedLight,
        CallbackInfo ci
    ) {
        if (!OptimizeConfig.enabled || !OptimizeConfig.entityCulling) {
            return;
        }
        int distance;
        if (entity instanceof ItemEntity) {
            distance = OptimizeConfig.effectiveDistance(OptimizeConfig.itemEntityRenderDistance);
        } else if (entity instanceof ExperienceOrb) {
            distance = OptimizeConfig.effectiveDistance(OptimizeConfig.experienceOrbRenderDistance);
        } else if (entity instanceof ArmorStand || entity instanceof Painting || entity instanceof ItemFrame) {
            distance = OptimizeConfig.effectiveDistance(OptimizeConfig.decorationEntityRenderDistance);
        } else if (entity instanceof LivingEntity living
            && !(living instanceof Player)
            && !(living instanceof EnderDragon)
            && !(living instanceof WitherBoss)) {
            distance = OptimizeConfig.effectiveDistance(OptimizeConfig.mobEntityRenderDistance);
        } else {
            return;
        }
        if (distance <= 0) {
            return;
        }
        double dx = x;
        double dy = y;
        double dz = z;
        // EntityRenderDispatcher.render nhận tọa độ tương đối so với camera.
        double maxSquared = (double) distance * (double) distance;
        if (dx * dx + dy * dy + dz * dz > maxSquared) {
            OptimizeStats.entityRendersSkipped.increment();
            ci.cancel();
        }
    }

    @Inject(
        method = "renderShadow",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private static void uo$cullShadow(
        PoseStack poseStack,
        MultiBufferSource bufferSource,
        Entity entity,
        float opacity,
        float partialTick,
        LevelReader levelReader,
        float radius,
        CallbackInfo ci
    ) {
        if (!OptimizeConfig.enabled) {
            return;
        }
        int maxDistance = OptimizeConfig.effectiveDistance(OptimizeConfig.shadowRenderDistance);
        if (maxDistance > 0) {
            Vec3 cameraPos = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            double dx = entity.getX() - cameraPos.x;
            double dy = entity.getY() - cameraPos.y;
            double dz = entity.getZ() - cameraPos.z;
            double maxSquared = (double) maxDistance * (double) maxDistance;
            if (dx * dx + dy * dy + dz * dz > maxSquared) {
                OptimizeStats.shadowsSkipped.increment();
                ci.cancel();
                return;
            }
        }
        if (!entity.isOnGround()) {
            OptimizeStats.shadowsSkipped.increment();
            ci.cancel();
            return;
        }
        int minLight = OptimizeConfig.shadowMinLight;
        if (minLight > 0) {
            BlockPos.MutableBlockPos pos = UO_SHADOW_POS.get();
            pos.set(entity.getBlockX(), entity.getBlockY(), entity.getBlockZ());
            if (levelReader.getRawBrightness(pos, 0) < minLight) {
                OptimizeStats.shadowsSkipped.increment();
                ci.cancel();
            }
        }
    }
}
