package dev.luonarix.universaloptimize.mixin;

import net.minecraft.world.level.block.entity.BellBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(BellBlockEntity.class)
public interface BellBlockEntityAccessor {
    @Accessor("resonating")
    boolean uo$isResonating();
}
