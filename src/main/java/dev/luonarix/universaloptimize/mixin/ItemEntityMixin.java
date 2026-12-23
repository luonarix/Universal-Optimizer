package dev.luonarix.universaloptimize.mixin;

import dev.luonarix.universaloptimize.OptimizeConfig;
import dev.luonarix.universaloptimize.OptimizeStats;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Giảm tần suất kiểm tra va chạm vật lý của ItemEntity đang nằm yên trên server.
 * Không đụng tới pickupDelay, age, merge hay nhặt đồ/hopper.
 */
@Mixin(ItemEntity.class)
public abstract class ItemEntityMixin {
    @Redirect(
        method = "tick",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;noCollision(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Z"
        ),
        require = 0
    )
    private boolean uo$throttleIdleItemCollision(Level level, Entity entity, AABB box) {
        ItemEntity item = (ItemEntity) (Object) this;
        if (uo$shouldThrottle(item)) {
            OptimizeStats.idleEntityTicksSkipped.increment();
            return !item.noPhysics;
        }
        return level.noCollision(entity, box);
    }

    private static boolean uo$shouldThrottle(ItemEntity item) {
        if (!OptimizeConfig.enabled || !OptimizeConfig.idleEntityThrottle) {
            return false;
        }
        if (item.level.isClientSide || !item.isOnGround()) {
            return false;
        }
        Vec3 movement = item.getDeltaMovement();
        if (movement.x * movement.x + movement.z * movement.z > 1.0E-5F || Math.abs(movement.y) > 0.02) {
            return false;
        }
        int interval = Math.max(2, OptimizeConfig.idleEntityThrottleInterval);
        return item.level.getGameTime() % interval != 0L;
    }
}
