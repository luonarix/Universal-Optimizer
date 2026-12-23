package dev.luonarix.universaloptimize.mixin;

import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(BrewingStandBlockEntity.class)
public interface BrewingStandBlockEntityAccessor {
    @Accessor("brewTime")
    int uo$getBrewTime();

    @Accessor("fuel")
    int uo$getFuel();

    @Accessor("items")
    NonNullList<ItemStack> uo$getItems();

    @Accessor("lastPotionCount")
    boolean[] uo$getLastPotionCount();
}
