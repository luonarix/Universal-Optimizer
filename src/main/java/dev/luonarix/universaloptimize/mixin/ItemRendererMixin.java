package dev.luonarix.universaloptimize.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.luonarix.universaloptimize.ClientRenderContext;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Bỏ lớp foil/glint khi ClientRenderContext yêu cầu (item rơi/giáp ở xa).
 */
@Mixin(ItemRenderer.class)
public abstract class ItemRendererMixin {
    @Inject(
        method = "getFoilBuffer(Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/renderer/RenderType;ZZ)Lcom/mojang/blaze3d/vertex/VertexConsumer;",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private static void uo$suppressItemFoil(
        MultiBufferSource bufferSource,
        RenderType renderType,
        boolean bl,
        boolean hasFoil,
        CallbackInfoReturnable<VertexConsumer> cir
    ) {
        if (ClientRenderContext.isSuppressItemGlint()) {
            cir.setReturnValue(bufferSource.getBuffer(renderType));
        }
    }

    @Inject(
        method = "getFoilBufferDirect(Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/renderer/RenderType;ZZ)Lcom/mojang/blaze3d/vertex/VertexConsumer;",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private static void uo$suppressItemFoilDirect(
        MultiBufferSource bufferSource,
        RenderType renderType,
        boolean bl,
        boolean hasFoil,
        CallbackInfoReturnable<VertexConsumer> cir
    ) {
        if (ClientRenderContext.isSuppressItemGlint()) {
            cir.setReturnValue(bufferSource.getBuffer(renderType));
        }
    }

    @Inject(
        method = "getArmorFoilBuffer(Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/renderer/RenderType;ZZ)Lcom/mojang/blaze3d/vertex/VertexConsumer;",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private static void uo$suppressArmorFoil(
        MultiBufferSource bufferSource,
        RenderType renderType,
        boolean bl,
        boolean hasFoil,
        CallbackInfoReturnable<VertexConsumer> cir
    ) {
        if (ClientRenderContext.isSuppressArmorGlint()) {
            cir.setReturnValue(bufferSource.getBuffer(renderType));
        }
    }

    @Inject(
        method = "getCompassFoilBuffer(Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/renderer/RenderType;Lcom/mojang/blaze3d/vertex/PoseStack$Pose;)Lcom/mojang/blaze3d/vertex/VertexConsumer;",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private static void uo$suppressCompassFoil(
        MultiBufferSource bufferSource,
        RenderType renderType,
        PoseStack.Pose pose,
        CallbackInfoReturnable<VertexConsumer> cir
    ) {
        if (ClientRenderContext.isSuppressItemGlint()) {
            cir.setReturnValue(bufferSource.getBuffer(renderType));
        }
    }

    @Inject(
        method = "getCompassFoilBufferDirect(Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/renderer/RenderType;Lcom/mojang/blaze3d/vertex/PoseStack$Pose;)Lcom/mojang/blaze3d/vertex/VertexConsumer;",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private static void uo$suppressCompassFoilDirect(
        MultiBufferSource bufferSource,
        RenderType renderType,
        PoseStack.Pose pose,
        CallbackInfoReturnable<VertexConsumer> cir
    ) {
        if (ClientRenderContext.isSuppressItemGlint()) {
            cir.setReturnValue(bufferSource.getBuffer(renderType));
        }
    }
}
