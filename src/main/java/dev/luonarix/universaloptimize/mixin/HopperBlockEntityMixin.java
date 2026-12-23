package dev.luonarix.universaloptimize.mixin;

import dev.luonarix.universaloptimize.OptimizeConfig;
import dev.luonarix.universaloptimize.OptimizeStats;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.WorldlyContainerHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

/**
 * Tối ưu Hopper:
 * - Bỏ qua tick vô ích của hopper đang bị tắt (trạng thái cuối giống hệt vanilla).
 * - Không tạo IntStream/lambda cho các vòng kiểm tra container.
 * - Dùng BlockPos.Mutable dùng lại theo luồng khi dò container phía trên.
 * - Dựng danh sách ItemEntity bằng vòng lặp thay vì stream + flatMap + collect.
 */
@Mixin(HopperBlockEntity.class)
public abstract class HopperBlockEntityMixin {
    @Unique
    private static final ThreadLocal<BlockPos.MutableBlockPos> UO_MUTABLE_POS = ThreadLocal.withInitial(BlockPos.MutableBlockPos::new);

    @Inject(
        method = "pushItemsTick(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/HopperBlockEntity;)V",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private static void uo$skipDisabledIdleHopper(Level level, BlockPos blockPos, BlockState blockState, HopperBlockEntity hopper, CallbackInfo ci) {
        if (!OptimizeConfig.enabled || !OptimizeConfig.idleBlockEntityFastPaths || level.isClientSide) {
            return;
        }
        HopperBlockEntityAccessor accessor = (HopperBlockEntityAccessor) hopper;
        if (accessor.uo$getCooldownTime() <= 0 && !blockState.getValue(HopperBlock.ENABLED)) {
            // Vanilla giảm cooldown <= 0, đặt lại về 0 rồi gọi tryMoveItems(); nhánh đó lập tức
            // thoát vì hopper đang tắt nên không có tác dụng phụ nào khác.
            accessor.uo$setCooldownTime(0);
            accessor.uo$setTickedGameTime(level.getGameTime());
            OptimizeStats.idleTicksSkipped.increment();
            ci.cancel();
        }
    }

    @Inject(
        method = "isFullContainer(Lnet/minecraft/world/Container;Lnet/minecraft/core/Direction;)Z",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private static void uo$isFullContainerDirect(Container container, Direction direction, CallbackInfoReturnable<Boolean> cir) {
        if (!OptimizeConfig.enabled || !OptimizeConfig.hopperAllocationOptimizations) {
            return;
        }
        if (container instanceof WorldlyContainer worldlyContainer) {
            int[] slots = worldlyContainer.getSlotsForFace(direction);
            for (int slot : slots) {
                ItemStack stack = container.getItem(slot);
                if (stack.getCount() < stack.getMaxStackSize()) {
                    cir.setReturnValue(false);
                    return;
                }
            }
        } else {
            int size = container.getContainerSize();
            for (int slot = 0; slot < size; slot++) {
                ItemStack stack = container.getItem(slot);
                if (stack.getCount() < stack.getMaxStackSize()) {
                    cir.setReturnValue(false);
                    return;
                }
            }
        }
        cir.setReturnValue(true);
    }

    @Inject(
        method = "isEmptyContainer(Lnet/minecraft/world/Container;Lnet/minecraft/core/Direction;)Z",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private static void uo$isEmptyContainerDirect(Container container, Direction direction, CallbackInfoReturnable<Boolean> cir) {
        if (!OptimizeConfig.enabled || !OptimizeConfig.hopperAllocationOptimizations) {
            return;
        }
        if (container instanceof WorldlyContainer worldlyContainer) {
            int[] slots = worldlyContainer.getSlotsForFace(direction);
            for (int slot : slots) {
                if (!container.getItem(slot).isEmpty()) {
                    cir.setReturnValue(false);
                    return;
                }
            }
        } else {
            int size = container.getContainerSize();
            for (int slot = 0; slot < size; slot++) {
                if (!container.getItem(slot).isEmpty()) {
                    cir.setReturnValue(false);
                    return;
                }
            }
        }
        cir.setReturnValue(true);
    }

    @Inject(
        method = "getContainerAt(Lnet/minecraft/world/level/Level;DDD)Lnet/minecraft/world/Container;",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private static void uo$getContainerAtMutable(Level level, double x, double y, double z, CallbackInfoReturnable<Container> cir) {
        if (!OptimizeConfig.enabled || !OptimizeConfig.hopperAllocationOptimizations) {
            return;
        }
        BlockPos.MutableBlockPos pos = UO_MUTABLE_POS.get();
        pos.set(x, y, z);

        Container container = null;
        BlockState blockState = level.getBlockState(pos);
        Block block = blockState.getBlock();
        if (block instanceof WorldlyContainerHolder worldlyContainerHolder) {
            container = worldlyContainerHolder.getContainer(blockState, level, pos);
        } else if (blockState.hasBlockEntity()) {
            BlockEntity blockEntity = level.getBlockEntity(pos);
            if (blockEntity instanceof Container) {
                container = (Container) blockEntity;
                if (container instanceof ChestBlockEntity && block instanceof ChestBlock chestBlock) {
                    container = ChestBlock.getContainer(chestBlock, blockState, level, pos, true);
                }
            }
        }

        if (container == null) {
            List<Entity> entities = level.getEntities(
                (Entity) null,
                new AABB(x - 0.5, y - 0.5, z - 0.5, x + 0.5, y + 0.5, z + 0.5),
                EntitySelector.CONTAINER_ENTITY_SELECTOR
            );
            if (!entities.isEmpty()) {
                container = (Container) entities.get(level.random.nextInt(entities.size()));
            }
        }
        cir.setReturnValue(container);
    }

    @Inject(
        method = "getItemsAtAndAbove(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/block/entity/Hopper;)Ljava/util/List;",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private static void uo$getItemsAtAndAboveDirect(Level level, Hopper hopper, CallbackInfoReturnable<List<ItemEntity>> cir) {
        if (!OptimizeConfig.enabled || !OptimizeConfig.hopperAllocationOptimizations) {
            return;
        }
        List<AABB> boxes = hopper.getSuckShape().toAabbs();
        List<ItemEntity> result = new ArrayList<>();
        double offsetX = hopper.getLevelX() - 0.5;
        double offsetY = hopper.getLevelY() - 0.5;
        double offsetZ = hopper.getLevelZ() - 0.5;
        for (AABB box : boxes) {
            result.addAll(level.getEntitiesOfClass(
                ItemEntity.class,
                box.move(offsetX, offsetY, offsetZ),
                EntitySelector.ENTITY_STILL_ALIVE
            ));
        }
        cir.setReturnValue(result);
    }
}
