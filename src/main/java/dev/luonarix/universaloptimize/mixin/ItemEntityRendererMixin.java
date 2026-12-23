package dev.luonarix.universaloptimize.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.luonarix.universaloptimize.ClientRenderContext;
import dev.luonarix.universaloptimize.OptimizeConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tắt enchantment glint của item rơi khi ở xa.
 */
@Mixin(ItemEntityRenderer.class)
public abstract class ItemEntityRendererMixin {
    @Inject(method = "render", at = @At("HEAD"), require = 0)
    private void uo$beginItemGlintCull(
        ItemEntity itemEntity,
        float yaw,
        float partialTick,
        PoseStack poseStack,
        MultiBufferSource bufferSource,
        int packedLight,
        CallbackInfo ci
    ) {
        int maxDistance = OptimizeConfig.effectiveDistance(OptimizeConfig.enchantmentGlintDistance);
        boolean suppress = false;
        if (OptimizeConfig.enabled && OptimizeConfig.entityCulling && maxDistance > 0 && itemEntity.getItem().hasFoil()) {
            Vec3 cameraPos = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            double dx = itemEntity.getX() - cameraPos.x;
            double dy = itemEntity.getY() - cameraPos.y;
            double dz = itemEntity.getZ() - cameraPos.z;
            double maxSquared = (double) maxDistance * (double) maxDistance;
            suppress = dx * dx + dy * dy + dz * dz > maxSquared;
        }
        ClientRenderContext.setSuppressItemGlint(suppress);
    }

    @Inject(method = "render", at = @At("RETURN"), require = 0)
    private void uo$endItemGlintCull(
        ItemEntity itemEntity,
        float yaw,
        float partialTick,
        PoseStack poseStack,
        MultiBufferSource bufferSource,
        int packedLight,
        CallbackInfo ci
    ) {
        ClientRenderContext.setSuppressItemGlint(false);
    }
}
