package dev.luonarix.universaloptimize.mixin;

import dev.luonarix.universaloptimize.OptimizeConfig;
import dev.luonarix.universaloptimize.OptimizeStats;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Campfire rỗng (không có món ăn) và campfire đã nguội hết tiến độ là hai trường hợp
 * mà cookTick/cooldownTick của vanilla chắc chắn không thay đổi bất kỳ trạng thái nào.
 */
@Mixin(CampfireBlockEntity.class)
public abstract class CampfireBlockEntityMixin {
    @Inject(
        method = "cookTick(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/CampfireBlockEntity;)V",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private static void uo$skipEmptyCookTick(Level level, BlockPos blockPos, BlockState blockState, CampfireBlockEntity campfire, CallbackInfo ci) {
        if (!OptimizeConfig.enabled || !OptimizeConfig.idleBlockEntityFastPaths) {
            return;
        }
        NonNullList<ItemStack> items = campfire.getItems();
        for (int i = 0; i < items.size(); i++) {
            if (!items.get(i).isEmpty()) {
                return;
            }
        }
        OptimizeStats.idleTicksSkipped.increment();
        ci.cancel();
    }

    @Inject(
        method = "cooldownTick(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/CampfireBlockEntity;)V",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private static void uo$skipIdleCooldownTick(Level level, BlockPos blockPos, BlockState blockState, CampfireBlockEntity campfire, CallbackInfo ci) {
        if (!OptimizeConfig.enabled || !OptimizeConfig.idleBlockEntityFastPaths) {
            return;
        }
        int[] progress = ((CampfireBlockEntityAccessor) campfire).uo$getCookingProgress();
        for (int value : progress) {
            if (value > 0) {
                return;
            }
        }
        OptimizeStats.idleTicksSkipped.increment();
        ci.cancel();
    }
}
