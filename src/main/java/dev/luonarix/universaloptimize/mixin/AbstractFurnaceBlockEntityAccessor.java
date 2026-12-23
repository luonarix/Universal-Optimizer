package dev.luonarix.universaloptimize.mixin;

import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractFurnaceBlockEntity.class)
public interface AbstractFurnaceBlockEntityAccessor {
    @Accessor("litTime")
    int uo$getLitTime();

    @Accessor("cookingProgress")
    int uo$getCookingProgress();

    @Accessor("items")
    NonNullList<ItemStack> uo$getItems();
}
