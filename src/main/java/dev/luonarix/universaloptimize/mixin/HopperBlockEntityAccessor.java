package dev.luonarix.universaloptimize.mixin;

import net.minecraft.world.level.block.entity.HopperBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(HopperBlockEntity.class)
public interface HopperBlockEntityAccessor {
    @Accessor("cooldownTime")
    int uo$getCooldownTime();

    @Accessor("cooldownTime")
    void uo$setCooldownTime(int value);

    @Accessor("tickedGameTime")
    void uo$setTickedGameTime(long value);
}
