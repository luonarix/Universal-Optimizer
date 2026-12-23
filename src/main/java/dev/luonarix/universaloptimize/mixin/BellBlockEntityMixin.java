package dev.luonarix.universaloptimize.mixin;

import dev.luonarix.universaloptimize.OptimizeConfig;
import dev.luonarix.universaloptimize.OptimizeStats;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Chuông ở trạng thái rảnh (không rung, không cộng hưởng, ticks = 0) không làm gì trong ticker.
 */
@Mixin(BellBlockEntity.class)
public abstract class BellBlockEntityMixin {
    @Inject(
        method = "clientTick(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/BellBlockEntity;)V",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private static void uo$skipIdleClientTick(Level level, BlockPos blockPos, BlockState blockState, BellBlockEntity bell, CallbackInfo ci) {
        if (OptimizeConfig.enabled && OptimizeConfig.idleBlockEntityFastPaths
            && !bell.shaking && bell.ticks == 0 && !((BellBlockEntityAccessor) bell).uo$isResonating()) {
            OptimizeStats.idleTicksSkipped.increment();
            ci.cancel();
        }
    }

    @Inject(
        method = "serverTick(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/BellBlockEntity;)V",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private static void uo$skipIdleServerTick(Level level, BlockPos blockPos, BlockState blockState, BellBlockEntity bell, CallbackInfo ci) {
        if (OptimizeConfig.enabled && OptimizeConfig.idleBlockEntityFastPaths
            && !bell.shaking && bell.ticks == 0 && !((BellBlockEntityAccessor) bell).uo$isResonating()) {
            OptimizeStats.idleTicksSkipped.increment();
            ci.cancel();
        }
    }
}
