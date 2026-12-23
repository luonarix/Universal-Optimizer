package dev.luonarix.universaloptimize;

/**
 * Hợp đồng nội bộ để các mixin khác (ví dụ khi server dừng) xả cache gói tin
 * mà không cần giữ tham chiếu tĩnh tới người chơi hay cấp độ.
 */
public interface BlockEntityPacketCache {
    void uo$clearBlockEntityPacketCache();
}
