package dev.luonarix.universaloptimize.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.luonarix.universaloptimize.OptimizeConfig;
import dev.luonarix.universaloptimize.OptimizeStats;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.EnchantmentTableBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Cắt bớt BlockEntityRenderer ở khoảng cách xa. Beacon, End Gateway, Banner và Sign
 * được miễn trừ. Một số renderer phụ (rương, shulker, bàn phù phép, đầu, chuông,
 * spawner, lectern) có thể bị cắt sớm hơn theo secondaryBlockEntityRenderDistance.
 */
@Mixin(BlockEntityRenderDispatcher.class)
public abstract class BlockEntityRenderDispatcherMixin {
    @Shadow
    public Camera camera;

    @Inject(
        method = "render(Lnet/minecraft/world/level/block/entity/BlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;)V",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private void uo$cullDistantBlockEntity(BlockEntity blockEntity, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource, CallbackInfo ci) {
        if (!OptimizeConfig.enabled) {
            return;
        }
        int maxDistance = OptimizeConfig.effectiveDistance(OptimizeConfig.blockEntityRenderDistance);
        if (maxDistance <= 0 || this.camera == null) {
            return;
        }
        if (blockEntity instanceof BeaconBlockEntity
            || blockEntity instanceof TheEndGatewayBlockEntity
            || blockEntity instanceof BannerBlockEntity
            || blockEntity instanceof SignBlockEntity) {
            return;
        }
        int secondaryDistance = OptimizeConfig.effectiveDistance(OptimizeConfig.secondaryBlockEntityRenderDistance);
        if (secondaryDistance > 0
            && secondaryDistance < maxDistance
            && uo$isSecondaryRenderer(blockEntity)) {
            maxDistance = secondaryDistance;
        }
        Vec3 cameraPos = this.camera.getPosition();
        BlockPos pos = blockEntity.getBlockPos();
        double dx = (double) pos.getX() + 0.5 - cameraPos.x;
        double dy = (double) pos.getY() + 0.5 - cameraPos.y;
        double dz = (double) pos.getZ() + 0.5 - cameraPos.z;
        double maxSquared = (double) maxDistance * (double) maxDistance;
        if (dx * dx + dy * dy + dz * dz > maxSquared) {
            OptimizeStats.blockEntityRendersSkipped.increment();
            ci.cancel();
        }
    }

    private static boolean uo$isSecondaryRenderer(BlockEntity blockEntity) {
        return blockEntity instanceof ChestBlockEntity
            || blockEntity instanceof EnderChestBlockEntity
            || blockEntity instanceof ShulkerBoxBlockEntity
            || blockEntity instanceof EnchantmentTableBlockEntity
            || blockEntity instanceof SkullBlockEntity
            || blockEntity instanceof BellBlockEntity
            || blockEntity instanceof SpawnerBlockEntity
            || blockEntity instanceof LecternBlockEntity;
    }
}
