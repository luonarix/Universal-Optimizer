package dev.luonarix.universaloptimize.mixin;

import dev.luonarix.universaloptimize.OptimizeConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.function.Function;

/**
 * Không tách/dựng chữ trên Sign khi ở xa, vẫn vẽ khung gỗ bình thường.
 */
@Mixin(net.minecraft.client.renderer.blockentity.SignRenderer.class)
public abstract class SignRendererMixin {
    @Unique
    private static final FormattedCharSequence[] UO_EMPTY_MESSAGES = new FormattedCharSequence[] {
        FormattedCharSequence.EMPTY,
        FormattedCharSequence.EMPTY,
        FormattedCharSequence.EMPTY,
        FormattedCharSequence.EMPTY
    };

    @Redirect(
        method = "render",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/entity/SignBlockEntity;getRenderMessages(ZLjava/util/function/Function;)[Lnet/minecraft/util/FormattedCharSequence;"
        ),
        require = 0
    )
    private FormattedCharSequence[] uo$cullSignText(
        SignBlockEntity sign,
        boolean filtering,
        Function<Component, FormattedCharSequence> splitter
    ) {
        int maxDistance = OptimizeConfig.effectiveDistance(OptimizeConfig.signTextRenderDistance);
        if (OptimizeConfig.enabled && OptimizeConfig.entityCulling && maxDistance > 0) {
            Vec3 cameraPos = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            double dx = (double) sign.getBlockPos().getX() + 0.5 - cameraPos.x;
            double dy = (double) sign.getBlockPos().getY() + 0.5 - cameraPos.y;
            double dz = (double) sign.getBlockPos().getZ() + 0.5 - cameraPos.z;
            double maxSquared = (double) maxDistance * (double) maxDistance;
            if (dx * dx + dy * dy + dz * dz > maxSquared) {
                return UO_EMPTY_MESSAGES;
            }
        }
        return sign.getRenderMessages(filtering, splitter);
    }
}
