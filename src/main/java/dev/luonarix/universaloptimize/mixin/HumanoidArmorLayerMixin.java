package dev.luonarix.universaloptimize.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.luonarix.universaloptimize.ClientRenderContext;
import dev.luonarix.universaloptimize.OptimizeConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tắt enchantment glint của giáp trên mob/người chơi khi ở xa.
 */
@Mixin(HumanoidArmorLayer.class)
public abstract class HumanoidArmorLayerMixin {
    @Inject(
        method = "renderArmorPiece(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;ILnet/minecraft/client/model/HumanoidModel;)V",
        at = @At("HEAD"),
        require = 0
    )
    private void uo$beginArmorGlintCull(
        PoseStack poseStack,
        MultiBufferSource bufferSource,
        LivingEntity livingEntity,
        EquipmentSlot slot,
        int packedLight,
        HumanoidModel<?> model,
        CallbackInfo ci
    ) {
        int maxDistance = OptimizeConfig.effectiveDistance(OptimizeConfig.enchantmentGlintDistance);
        boolean suppress = false;
        if (OptimizeConfig.enabled && OptimizeConfig.entityCulling && maxDistance > 0) {
            Vec3 cameraPos = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            double dx = livingEntity.getX() - cameraPos.x;
            double dy = livingEntity.getY() - cameraPos.y;
            double dz = livingEntity.getZ() - cameraPos.z;
            double maxSquared = (double) maxDistance * (double) maxDistance;
            suppress = dx * dx + dy * dy + dz * dz > maxSquared;
        }
        ClientRenderContext.setSuppressArmorGlint(suppress);
    }

    @Inject(
        method = "renderArmorPiece(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;ILnet/minecraft/client/model/HumanoidModel;)V",
        at = @At("RETURN"),
        require = 0
    )
    private void uo$endArmorGlintCull(
        PoseStack poseStack,
        MultiBufferSource bufferSource,
        LivingEntity livingEntity,
        EquipmentSlot slot,
        int packedLight,
        HumanoidModel<?> model,
        CallbackInfo ci
    ) {
        ClientRenderContext.setSuppressArmorGlint(false);
    }
}
