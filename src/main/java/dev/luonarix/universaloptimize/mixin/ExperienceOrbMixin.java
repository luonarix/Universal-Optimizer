package dev.luonarix.universaloptimize.mixin;

import dev.luonarix.universaloptimize.OptimizeConfig;
import dev.luonarix.universaloptimize.OptimizeStats;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Giảm tần suất va chạm/di chuyển của ExperienceOrb đang nằm yên trên server.
 * Age, despawn, scanForEntities và hút về người chơi vẫn được giữ nguyên.
 */
@Mixin(ExperienceOrb.class)
public abstract class ExperienceOrbMixin {
    @Redirect(
        method = "tick",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;noCollision(Lnet/minecraft/world/phys/AABB;)Z"
        ),
        require = 0
    )
    private boolean uo$throttleIdleOrbCollision(Level level, AABB box) {
        ExperienceOrb orb = (ExperienceOrb) (Object) this;
        if (uo$shouldThrottle(orb)) {
            return true;
        }
        return level.noCollision(box);
    }

    @Redirect(
        method = "tick",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ExperienceOrb;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V"
        ),
        require = 0
    )
    private void uo$throttleIdleOrbMove(ExperienceOrb orb, MoverType moverType, Vec3 movement) {
        if (uo$shouldThrottle(orb)) {
            OptimizeStats.idleEntityTicksSkipped.increment();
            return;
        }
        orb.move(moverType, movement);
    }

    private static boolean uo$shouldThrottle(ExperienceOrb orb) {
        if (!OptimizeConfig.enabled || !OptimizeConfig.idleEntityThrottle) {
            return false;
        }
        if (orb.level.isClientSide || !orb.isOnGround()) {
            return false;
        }
        Vec3 movement = orb.getDeltaMovement();
        if (movement.x * movement.x + movement.z * movement.z > 1.0E-4F) {
            return false;
        }
        int interval = Math.max(2, OptimizeConfig.idleEntityThrottleInterval);
        return orb.level.getGameTime() % interval != 0L;
    }
}
