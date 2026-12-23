package dev.luonarix.universaloptimize.client;

import java.util.Arrays;

/**
 * Dữ liệu cột 16x16 của một chunk cho LoD.
 *
 * <p>Mỗi cột lưu độ cao mặt trên (toạ độ Y của mặt quad), màu mặt trên, màu vách, chỉ số
 * texture mặt trên/vách và cờ nước. Dữ liệu của chunk đã tải được dựng lại theo chu kỳ cấu hình;
 * dữ liệu đọc từ file vùng chỉ dùng khi chunk chưa được tải.</p>
 */
final class LodChunkData {
    static final int SIZE = 16;
    static final int COUNT = SIZE * SIZE;

    final int chunkX;
    final int chunkZ;
    final float[] height = new float[COUNT];
    final int[] topColor = new int[COUNT];
    final int[] sideColor = new int[COUNT];
    final int[] topTint = new int[COUNT];
    final int[] sideTint = new int[COUNT];
    final short[] topVisual = new short[COUNT];
    final short[] sideVisual = new short[COUNT];
    final byte[] flags = new byte[COUNT];
    boolean fromLoadedChunk;
    long lastBuiltMs;

    LodChunkData(int chunkX, int chunkZ) {
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        Arrays.fill(height, Float.NaN);
        Arrays.fill(topTint, 0xFFFFFF);
        Arrays.fill(sideTint, 0xFFFFFF);
    }

    static int index(int localX, int localZ) {
        return (localZ << 4) | (localX & 15);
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

    /** So sánh nội dung bề mặt để bỏ qua các lần làm mới chunk không có thay đổi. */
    boolean sameContent(LodChunkData other) {
        if (other == null || other.chunkX != chunkX || other.chunkZ != chunkZ) {
            return false;
        }
        return Arrays.equals(height, other.height)
            && Arrays.equals(topColor, other.topColor)
            && Arrays.equals(sideColor, other.sideColor)
            && Arrays.equals(topTint, other.topTint)
            && Arrays.equals(sideTint, other.sideTint)
            && Arrays.equals(topVisual, other.topVisual)
            && Arrays.equals(sideVisual, other.sideVisual)
            && Arrays.equals(flags, other.flags);
    }
}
