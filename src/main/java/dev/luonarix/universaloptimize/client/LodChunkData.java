package dev.luonarix.universaloptimize.client;

import java.util.Arrays;

/**
 * Dữ liệu cột 16x16 của một chunk cho LoD.
 *
 * <p>Mỗi cột lưu độ cao block mặt trên (short, {@link #NO_COLUMN} nếu trống), màu chủ đạo
 * mặt trên, màu vách và cờ nước. Không lưu texture/sprite của block: LoD chỉ tô màu chủ đạo
 * bằng vertex color để giảm tải texture cho GPU. Dữ liệu của chunk đã tải được dựng lại theo
 * chu kỳ cấu hình; dữ liệu đọc từ file vùng chỉ dùng khi chunk chưa được tải.</p>
 */
final class LodChunkData {
    static final int SIZE = 16;
    static final int COUNT = SIZE * SIZE;
    static final short NO_COLUMN = Short.MIN_VALUE;

    final int chunkX;
    final int chunkZ;
    /** Toạ độ Y của block mặt trên; {@link #NO_COLUMN} nếu cột không có dữ liệu. */
    final short[] topY = new short[COUNT];
    final int[] topColor = new int[COUNT];
    final int[] sideColor = new int[COUNT];
    final byte[] flags = new byte[COUNT];
    boolean fromLoadedChunk;
    long lastBuiltMs;

    LodChunkData(int chunkX, int chunkZ) {
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        Arrays.fill(topY, NO_COLUMN);
    }

    static int index(int localX, int localZ) {
        return (localZ << 4) | (localX & 15);
    }

    boolean hasColumn(int index) {
        return topY[index] != NO_COLUMN;
    }

    boolean isWater(int index) {
        return (flags[index] & 1) != 0;
    }

    void setWater(int index, boolean water) {
        if (water) {
            flags[index] = (byte) (flags[index] | 1);
        } else {
            flags[index] = (byte) (flags[index] & ~1);
        }
    }

    float heightAt(int index) {
        short y = topY[index];
        if (y == NO_COLUMN) {
            return Float.NaN;
        }
        return y + (isWater(index) ? 0.9F : 1.0F);
    }

    /** So sánh nội dung bề mặt để bỏ qua các lần làm mới chunk không có thay đổi. */
    boolean sameContent(LodChunkData other) {
        if (other == null || other.chunkX != chunkX || other.chunkZ != chunkZ) {
            return false;
        }
        return Arrays.equals(topY, other.topY)
            && Arrays.equals(topColor, other.topColor)
            && Arrays.equals(sideColor, other.sideColor)
            && Arrays.equals(flags, other.flags);
    }
}
