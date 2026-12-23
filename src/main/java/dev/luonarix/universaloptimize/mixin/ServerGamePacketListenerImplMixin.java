package dev.luonarix.universaloptimize.mixin;

import dev.luonarix.universaloptimize.BlockEntityPacketCache;
import dev.luonarix.universaloptimize.OptimizeConfig;
import dev.luonarix.universaloptimize.OptimizeStats;
import io.netty.util.concurrent.Future;
import io.netty.util.concurrent.GenericFutureListener;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Objects;

/**
 * Lọc gói dữ liệu BlockEntity trước khi gửi cho người chơi:
 * - Bỏ gói có tag null/rỗng (client không làm gì với tag null).
 * - Bỏ gói trùng khớp hoàn toàn (cùng vị trí, loại BlockEntity và NBT) đã gửi trong cùng tick.
 *
 * Cache nằm trên từng kết nối (không map static), được clear + trim mỗi khi đổi tick,
 * giới hạn số phần tử mỗi tick và xả khi người chơi ngắt kết nối hoặc server dừng.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerImplMixin implements BlockEntityPacketCache {
    /** Trần số gói BlockEntity được ghi nhớ trên một kết nối trong một tick. */
    @Unique
    private static final int UO_MAX_CACHED_PACKETS_PER_TICK = 2048;

    @Shadow
    @Final
    public Connection connection;

    @Shadow
    @Final
    private MinecraftServer server;

    @Unique
    @Nullable
    private Long2ObjectOpenHashMap<ClientboundBlockEntityDataPacket> uo$lastBlockEntityPackets;

    @Unique
    private int uo$lastBlockEntityTick = Integer.MIN_VALUE;

    @Inject(
        method = "send(Lnet/minecraft/network/protocol/Packet;Lio/netty/util/concurrent/GenericFutureListener;)V",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private void uo$filterBlockEntityPacket(Packet<?> packet, @Nullable GenericFutureListener<? extends Future<? super Void>> listener, CallbackInfo ci) {
        if (!OptimizeConfig.enabled || !(packet instanceof ClientboundBlockEntityDataPacket blockEntityPacket)) {
            return;
        }

        CompoundTag tag = blockEntityPacket.getTag();
        if (OptimizeConfig.dropEmptyBlockEntityPackets && tag == null) {
            OptimizeStats.emptyPacketsDropped.increment();
            ci.cancel();
            return;
        }

        // Gói có listener cần được gửi ngay để giữ nguyên ngữ nghĩa callback.
        if (!OptimizeConfig.deduplicateBlockEntityPackets || listener != null) {
            return;
        }

        int currentTick = this.server.getTickCount();
        if (currentTick != this.uo$lastBlockEntityTick) {
            this.uo$lastBlockEntityTick = currentTick;
            this.uo$clearPacketCache(false);
        }

        long key = blockEntityPacket.getPos().asLong();
        if (this.uo$lastBlockEntityPackets == null) {
            this.uo$lastBlockEntityPackets = new Long2ObjectOpenHashMap<>();
        } else {
            ClientboundBlockEntityDataPacket previous = this.uo$lastBlockEntityPackets.get(key);
            if (previous != null
                && previous.getType() == blockEntityPacket.getType()
                && Objects.equals(previous.getTag(), tag)) {
                OptimizeStats.duplicatePacketsDropped.increment();
                ci.cancel();
                return;
            }
            if (this.uo$lastBlockEntityPackets.size() >= UO_MAX_CACHED_PACKETS_PER_TICK) {
                // Vượt trần thì xả cache thay vì phình bộ nhớ; dedupe có thể bỏ sót vài gói trong tick bất thường này.
                this.uo$clearPacketCache(true);
            }
        }
        this.uo$lastBlockEntityPackets.put(key, blockEntityPacket);
    }

    @Inject(
        method = "onDisconnect(Lnet/minecraft/network/chat/Component;)V",
        at = @At("HEAD"),
        require = 0
    )
    private void uo$clearBlockEntityCache(Component reason, CallbackInfo ci) {
        this.uo$clearPacketCache(true);
        this.uo$lastBlockEntityPackets = null;
        this.uo$lastBlockEntityTick = Integer.MIN_VALUE;
    }

    @Override
    public void uo$clearBlockEntityPacketCache() {
        this.uo$clearPacketCache(true);
        this.uo$lastBlockEntityTick = Integer.MIN_VALUE;
    }

    @Unique
    private void uo$clearPacketCache(boolean trim) {
        Long2ObjectOpenHashMap<ClientboundBlockEntityDataPacket> cache = this.uo$lastBlockEntityPackets;
        if (cache == null) {
            return;
        }
        cache.clear();
        if (trim) {
            cache.trim();
        }
    }
}
