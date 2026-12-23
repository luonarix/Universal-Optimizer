package dev.luonarix.universaloptimize.mixin;

import dev.luonarix.universaloptimize.OptimizeConfig;
import dev.luonarix.universaloptimize.OptimizeStats;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lò nung/lò nướng/lò hun khói đang tắt, không còn tiến độ nấu và thiếu nguyên liệu,
 * thiếu nhiên liệu hoặc đầu ra đã đầy: serverTick của vanilla không thay đổi trạng thái nào.
 */
@Mixin(AbstractFurnaceBlockEntity.class)
public abstract class AbstractFurnaceBlockEntityMixin {
    @Inject(
        method = "serverTick(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/AbstractFurnaceBlockEntity;)V",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private static void uo$skipIdleFurnaceTick(Level level, BlockPos blockPos, BlockState blockState, AbstractFurnaceBlockEntity furnace, CallbackInfo ci) {
        if (!OptimizeConfig.enabled || !OptimizeConfig.furnaceIdleFastPaths) {
            return;
        }
        AbstractFurnaceBlockEntityAccessor accessor = (AbstractFurnaceBlockEntityAccessor) furnace;
        if (accessor.uo$getLitTime() > 0 || accessor.uo$getCookingProgress() != 0) {
            return;
        }
        NonNullList<ItemStack> items = accessor.uo$getItems();
        ItemStack input = items.get(0);
        ItemStack fuel = items.get(1);
        ItemStack output = items.get(2);
        boolean outputFull = !output.isEmpty() && output.getCount() >= output.getMaxStackSize();
        if (!input.isEmpty() && !fuel.isEmpty() && !outputFull) {
            return;
        }
        OptimizeStats.idleTicksSkipped.increment();
        ci.cancel();
    }
}
