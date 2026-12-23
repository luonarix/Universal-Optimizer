package dev.luonarix.universaloptimize.mixin;

import dev.luonarix.universaloptimize.OptimizeConfig;
import dev.luonarix.universaloptimize.OptimizeStats;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Quầy pha chế đang không brew, không còn fuel, không có bột lửa để nạp thêm và
 * trạng thái chai lọ khớp với lastPotionCount: serverTick của vanilla không làm gì.
 */
@Mixin(BrewingStandBlockEntity.class)
public abstract class BrewingStandBlockEntityMixin {
    @Inject(
        method = "serverTick(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/BrewingStandBlockEntity;)V",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private static void uo$skipIdleBrewingStandTick(Level level, BlockPos blockPos, BlockState blockState, BrewingStandBlockEntity stand, CallbackInfo ci) {
        if (!OptimizeConfig.enabled || !OptimizeConfig.brewingStandIdleFastPaths) {
            return;
        }
        BrewingStandBlockEntityAccessor accessor = (BrewingStandBlockEntityAccessor) stand;
        if (accessor.uo$getBrewTime() != 0 || accessor.uo$getFuel() != 0) {
            return;
        }
        NonNullList<ItemStack> items = accessor.uo$getItems();
        if (items.get(4).is(Items.BLAZE_POWDER)) {
            return;
        }
        boolean[] lastPotionCount = accessor.uo$getLastPotionCount();
        if (lastPotionCount == null) {
            return;
        }
        for (int i = 0; i < 3; i++) {
            // Bit hiện tại = !isEmpty(); lệch với cache nghĩa là vanilla sẽ cập nhật block state.
            if (items.get(i).isEmpty() == lastPotionCount[i]) {
                return;
            }
        }
        OptimizeStats.idleTicksSkipped.increment();
        ci.cancel();
    }
}
