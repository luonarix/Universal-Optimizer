package dev.luonarix.universaloptimize.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.luonarix.universaloptimize.OptimizeConfig;
import dev.luonarix.universaloptimize.OptimizeStats;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Bỏ vẽ nameplate/nhãn tên của thực thể khi ở quá xa camera.
 */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
    @Shadow
    protected EntityRenderDispatcher entityRenderDispatcher;

    @Inject(
        method = "renderNameTag",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private void uo$cullNameplate(
        Entity entity,
        Component component,
        PoseStack poseStack,
        MultiBufferSource bufferSource,
        int packedLight,
        CallbackInfo ci
    ) {
        int maxDistance = OptimizeConfig.effectiveDistance(OptimizeConfig.nameplateRenderDistance);
        if (!OptimizeConfig.enabled || !OptimizeConfig.entityCulling || maxDistance <= 0) {
            return;
        }
        double maxSquared = (double) maxDistance * (double) maxDistance;
        if (this.entityRenderDispatcher.distanceToSqr(entity) > maxSquared) {
            OptimizeStats.nameplatesSkipped.increment();
            ci.cancel();
        }
    }
}
