package dev.luonarix.universaloptimize.mixin;

import dev.luonarix.universaloptimize.BlockEntityPacketCache;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Xả cache gói BlockEntity của mọi kết nối khi server dừng để giải phóng bộ nhớ ngay.
 */
@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {
    @Inject(method = "stopServer", at = @At("HEAD"), require = 0)
    private void uo$clearPacketCachesOnStop(CallbackInfo ci) {
        for (ServerPlayer player : ((MinecraftServer) (Object) this).getPlayerList().getPlayers()) {
            if (player.connection instanceof BlockEntityPacketCache cache) {
                cache.uo$clearBlockEntityPacketCache();
            }
        }
    }
}
