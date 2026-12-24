package dev.luonarix.universaloptimize.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Matrix4f;
import dev.luonarix.universaloptimize.OptimizeConfig;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;

import java.util.Map;

/**
 * Mesh LoD cho một vùng 4x4 chunk (64x64 block).
 *
 * <p>Vùng được gom thành một VBO tĩnh: mỗi ô có mặt trên và các vách đứng nối sang ô láng
 * giềng thấp hơn để terrain liền mạch, không hở. Kích thước ô lấy theo cấp LoD của vùng
 * (1/2/4/8/16 block) nên càng xa càng ít đa giác. Màu vertex đã gồm biome tint, vách được
 * làm tối nhẹ; shader rendertype_solid lo phần texture atlas và hoà sương mờ theo khoảng cách.</p>
 */
final class LodRegion {
    static final int REGION_CHUNKS = 4;
    static final int REGION_BLOCKS = REGION_CHUNKS * 16;

    final int regionX;
    final int regionZ;
    final int cellSize;
    final int builtNear;
    final int builtRadius;
    final int builtFingerprint;
    final long builtStamp;
    final VertexBuffer buffer;
    final AABB bounds;
    final int quadCount;

    private LodRegion(
        int regionX,
        int regionZ,
        int cellSize,
        int builtNear,
        int builtRadius,
        int builtFingerprint,
        long builtStamp,
        VertexBuffer buffer,
        AABB bounds,
        int quadCount
    ) {
        this.regionX = regionX;
        this.regionZ = regionZ;
        this.cellSize = cellSize;
        this.builtNear = builtNear;
        this.builtRadius = builtRadius;
        this.builtFingerprint = builtFingerprint;
        this.builtStamp = builtStamp;
        this.buffer = buffer;
        this.bounds = bounds;
        this.quadCount = quadCount;
    }

    boolean hasGeometry() {
        return buffer != null;
    }

    void close() {
        if (buffer != null) {
            buffer.close();
        }
    }

    void draw(
        Matrix4f poseMatrix,
        Matrix4f projectionMatrix,
        ShaderInstance shader,
        double cameraX,
        double cameraY,
        double cameraZ
    ) {
        if (buffer == null) {
            return;
        }
        // Dùng multiplyWithTranslation (post-multiply) thay vì translate(): translate() của
        // Matrix4f chỉ cộng thẳng vào cột dịch nên offset sẽ nằm trong view space và trôi
        // theo góc nhìn. Ở đây offset phải được xoay theo pose của camera giống terrain gốc.
        Matrix4f matrix = new Matrix4f(poseMatrix);
        matrix.multiplyWithTranslation(
            (float) (regionX * REGION_BLOCKS - cameraX),
            (float) (-cameraY),
            (float) (regionZ * REGION_BLOCKS - cameraZ)
        );
        buffer.drawWithShader(matrix, projectionMatrix, shader);
    }

    static int cellSizeForDistance(int chunkDistance, int nearChunkDistance) {
        int near = OptimizeConfig.sanitizeNearCellSize(OptimizeConfig.lodNearCellSize);
        int max = OptimizeConfig.sanitizeMaxCellSize(OptimizeConfig.lodMaxCellSize);
        if (!OptimizeConfig.lodAdaptiveDetail || near >= max) {
            return near;
        }
        int width = Math.max(2, Math.min(16, OptimizeConfig.lodLevelWidthChunks));
        int level = Math.max(0, (chunkDistance - nearChunkDistance) / width);
        int size = near;
        for (int i = 0; i < level && size < max; i++) {
            size <<= 1;
        }
        return Math.min(max, size);
    }

    static int configFingerprint(int cellSize, int near, int radius, boolean textures, boolean walls) {
        int result = 17;
        result = 31 * result + cellSize;
        result = 31 * result + near;
        result = 31 * result + radius;
        result = 31 * result + (textures ? 1 : 0);
        result = 31 * result + (walls ? 1 : 0);
        return result;
    }

    static LodRegion build(
        int regionX,
        int regionZ,
        int cellSize,
        int near,
        int radius,
        Map<Long, LodChunkData> data,
        boolean textures,
        boolean walls,
        int fingerprint,
        long builtStamp,
        int minBuildHeight
    ) {
        int cellsPerSide = REGION_BLOCKS / cellSize;
        int padded = cellsPerSide + 2;
        Cell[] cells = new Cell[padded * padded];
        int baseCellX = (regionX * REGION_BLOCKS) / cellSize;
        int baseCellZ = (regionZ * REGION_BLOCKS) / cellSize;
        for (int gz = -1; gz <= cellsPerSide; gz++) {
            for (int gx = -1; gx <= cellsPerSide; gx++) {
                cells[(gz + 1) * padded + (gx + 1)] = sampleCell(
                    data,
                    baseCellX + gx,
                    baseCellZ + gz,
                    cellSize,
                    radius,
                    minBuildHeight
                );
            }
        }

        BufferBuilder builder = new BufferBuilder(32768);
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
        int quads = 0;
        float minY = Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;

        for (int gz = 0; gz < cellsPerSide; gz++) {
            for (int gx = 0; gx < cellsPerSide; gx++) {
                Cell cell = cells[(gz + 1) * padded + (gx + 1)];
                if (cell == null) {
                    continue;
                }
                int worldCellX = baseCellX + gx;
                int worldCellZ = baseCellZ + gz;
                int worldX = worldCellX * cellSize;
                int worldZ = worldCellZ * cellSize;
                int chunkX = worldX >> 4;
                int chunkZ = worldZ >> 4;
                // Guard bắt buộc: không dựng ô LoD cho chunk đã tải hoặc còn trong
                // render distance thực tế của game để không bao giờ mất/đè chunk vanilla.
                if (!LodTerrainRenderer.shouldRenderLodForChunk(chunkX, chunkZ)) {
                    continue;
                }
                float height = cell.height;
                if (height < minY) {
                    minY = height;
                }
                if (height > maxY) {
                    maxY = height;
                }

                float x0 = gx * cellSize;
                float x1 = x0 + cellSize;
                float z0 = gz * cellSize;
                float z1 = z0 + cellSize;

                short topVisual = textures ? cell.topVisual : LodBlockVisuals.FLAT;
                boolean topTextured = textures && topVisual != LodBlockVisuals.FLAT;
                int topColor = topTextured ? cell.topTint : cell.topColor;
                quads += addTop(builder, x0, x1, z0, z1, height, topColor, topVisual, cellSize, topTextured);

                if (!walls) {
                    continue;
                }

                short sideVisual = textures ? cell.sideVisual : LodBlockVisuals.FLAT;
                boolean sideTextured = textures && sideVisual != LodBlockVisuals.FLAT;
                int sideColor = sideTextured ? cell.sideTint : cell.sideColor;
                // Bắc (z-)
                Cell north = cells[gz * padded + (gx + 1)];
                float northY = wallBottom(north, height);
                if (northY < height - 0.02F) {
                    quads += addWall(
                        builder,
                        x0, z0, x1, z0,
                        northY, height,
                        0.0F, 1.0F,
                        cell.sideColor, sideColor, sideVisual, sideTextured,
                        cellSize, 0.80F
                    );
                    if (northY < minY) {
                        minY = northY;
                    }
                }
                // Nam (z+)
                Cell south = cells[(gz + 2) * padded + (gx + 1)];
                float southY = wallBottom(south, height);
                if (southY < height - 0.02F) {
                    quads += addWall(
                        builder,
                        x1, z1, x0, z1,
                        southY, height,
                        0.0F, -1.0F,
                        cell.sideColor, sideColor, sideVisual, sideTextured,
                        cellSize, 0.80F
                    );
                    if (southY < minY) {
                        minY = southY;
                    }
                }
                // Tây (x-)
                Cell west = cells[(gz + 1) * padded + gx];
                float westY = wallBottom(west, height);
                if (westY < height - 0.02F) {
                    quads += addWall(
                        builder,
                        x0, z1, x0, z0,
                        westY, height,
                        -1.0F, 0.0F,
                        cell.sideColor, sideColor, sideVisual, sideTextured,
                        cellSize, 0.62F
                    );
                    if (westY < minY) {
                        minY = westY;
                    }
                }
                // Đông (x+)
                Cell east = cells[(gz + 1) * padded + (gx + 2)];
                float eastY = wallBottom(east, height);
                if (eastY < height - 0.02F) {
                    quads += addWall(
                        builder,
                        x1, z0, x1, z1,
                        eastY, height,
                        1.0F, 0.0F,
                        cell.sideColor, sideColor, sideVisual, sideTextured,
                        cellSize, 0.62F
                    );
                    if (eastY < minY) {
                        minY = eastY;
                    }
                }
            }
        }

        builder.end();
        VertexBuffer buffer = null;
        if (quads > 0) {
            buffer = new VertexBuffer();
            buffer.upload(builder);
        } else {
            builder.clear();
        }
        AABB bounds;
        if (quads == 0) {
            bounds = new AABB(
                regionX * REGION_BLOCKS,
                minBuildHeight,
                regionZ * REGION_BLOCKS,
                (regionX + 1) * REGION_BLOCKS,
                minBuildHeight + 1,
                (regionZ + 1) * REGION_BLOCKS
            );
        } else {
            bounds = new AABB(
                regionX * REGION_BLOCKS,
                minY - 1.0,
                regionZ * REGION_BLOCKS,
                (regionX + 1) * REGION_BLOCKS,
                maxY + 1.0,
                (regionZ + 1) * REGION_BLOCKS
            );
        }
        return new LodRegion(
            regionX,
            regionZ,
            cellSize,
            near,
            radius,
            fingerprint,
            builtStamp,
            buffer,
            bounds,
            quads
        );
    }

    /**
     * Ô láng giềng không có dữ liệu (chưa đọc kịp hoặc ngoài bán kính) thì không dựng vách,
     * tránh tạo các "bức tường" cao 16 block rải rác ở rìa vùng dữ liệu.
     */
    private static float wallBottom(Cell neighbor, float height) {
        if (neighbor == null) {
            return height;
        }
        return neighbor.height;
    }

    private static int addTop(
        BufferBuilder builder,
        float x0,
        float x1,
        float z0,
        float z1,
        float y,
        int color,
        short visualId,
        int cellSize,
        boolean textured
    ) {
        LodBlockVisuals.Visual visual = LodBlockVisuals.visual(visualId);
        float u0 = visual.u0;
        float u1 = visual.u1;
        float v0 = visual.v0;
        float v1 = visual.v1;
        int red = (color >> 16) & 0xFF;
        int green = (color >> 8) & 0xFF;
        int blue = color & 0xFF;
        int tiles = textured ? Math.max(1, Math.min(cellSize, 4)) : 1;
        float stepX = (x1 - x0) / tiles;
        float stepZ = (z1 - z0) / tiles;
        int quads = 0;
        for (int tz = 0; tz < tiles; tz++) {
            float zz0 = z0 + tz * stepZ;
            float zz1 = zz0 + stepZ;
            for (int tx = 0; tx < tiles; tx++) {
                float xx0 = x0 + tx * stepX;
                float xx1 = xx0 + stepX;
                vertex(builder, xx0, y, zz0, u0, v0, red, green, blue, 0.0F, 1.0F, 0.0F);
                vertex(builder, xx0, y, zz1, u0, v1, red, green, blue, 0.0F, 1.0F, 0.0F);
                vertex(builder, xx1, y, zz1, u1, v1, red, green, blue, 0.0F, 1.0F, 0.0F);
                vertex(builder, xx1, y, zz0, u1, v0, red, green, blue, 0.0F, 1.0F, 0.0F);
                quads++;
            }
        }
        return quads;
    }

    private static int addWall(
        BufferBuilder builder,
        float ax,
        float az,
        float bx,
        float bz,
        float bottomY,
        float topY,
        float nx,
        float nz,
        int flatColor,
        int texturedColor,
        short visualId,
        boolean textured,
        int cellSize,
        float shade
    ) {
        LodBlockVisuals.Visual visual = LodBlockVisuals.visual(visualId);
        float u0 = visual.u0;
        float u1 = visual.u1;
        float vTop = visual.v0;
        float vBottom = visual.v1;
        int color = textured ? texturedColor : flatColor;
        int shaded = LodBlockVisuals.darken(color, shade);
        int red = (shaded >> 16) & 0xFF;
        int green = (shaded >> 8) & 0xFF;
        int blue = shaded & 0xFF;
        int segsX = textured ? Math.max(1, Math.min(cellSize, 4)) : 1;
        int segsY = 1;
        if (textured && topY - bottomY > 2.05F) {
            float tileY = Math.max(1.0F, Math.min(2.0F, cellSize));
            segsY = Math.max(1, Math.min(16, (int) Math.ceil((topY - bottomY) / tileY)));
        }
        float stepX = (bx - ax) / segsX;
        float stepZ = (bz - az) / segsX;
        float stepY = (topY - bottomY) / segsY;
        int quads = 0;
        for (int sx = 0; sx < segsX; sx++) {
            float xa = ax + stepX * sx;
            float za = az + stepZ * sx;
            float xb = xa + stepX;
            float zb = za + stepZ;
            for (int sy = 0; sy < segsY; sy++) {
                float yTop = topY - stepY * sy;
                float yBottom = yTop - stepY;
                vertex(builder, xa, yTop, za, u0, vTop, red, green, blue, nx, 0.0F, nz);
                vertex(builder, xb, yTop, zb, u1, vTop, red, green, blue, nx, 0.0F, nz);
                vertex(builder, xb, yBottom, zb, u1, vBottom, red, green, blue, nx, 0.0F, nz);
                vertex(builder, xa, yBottom, za, u0, vBottom, red, green, blue, nx, 0.0F, nz);
                quads++;
            }
        }
        return quads;
    }

    private static void vertex(
        BufferBuilder builder,
        float x,
        float y,
        float z,
        float u,
        float v,
        int red,
        int green,
        int blue,
        float nx,
        float ny,
        float nz
    ) {
        builder.vertex(x, y, z)
            .color(red, green, blue, 255)
            .uv(u, v)
            .uv2(0xF000F0)
            .normal(nx, ny, nz)
            .endVertex();
    }

    private static Cell sampleCell(
        Map<Long, LodChunkData> data,
        int cellX,
        int cellZ,
        int cellSize,
        int radius,
        int minBuildHeight
    ) {
        int worldX = cellX * cellSize;
        int worldZ = cellZ * cellSize;
        int chunkX = worldX >> 4;
        int chunkZ = worldZ >> 4;
        if (LodTerrainRenderer.chunkDistance(chunkX, chunkZ) > radius) {
            return null;
        }
        LodChunkData chunk = data.get(ChunkPos.asLong(chunkX, chunkZ));
        if (chunk == null) {
            return null;
        }
        int localX = worldX & 15;
        int localZ = worldZ & 15;
        if (localX + cellSize > 16 || localZ + cellSize > 16) {
            return null;
        }
        float solidHeightSum = 0.0F;
        float waterHeightSum = 0.0F;
        int solidCount = 0;
        int waterCount = 0;
        int topRed = 0;
        int topGreen = 0;
        int topBlue = 0;
        int sideRed = 0;
        int sideGreen = 0;
        int sideBlue = 0;
        int topTintRed = 0;
        int topTintGreen = 0;
        int topTintBlue = 0;
        int sideTintRed = 0;
        int sideTintGreen = 0;
        int sideTintBlue = 0;
        int waterRed = 0;
        int waterGreen = 0;
        int waterBlue = 0;
        short firstTopVisual = 0;
        short firstSideVisual = 0;
        boolean haveVisual = false;

        for (int dz = 0; dz < cellSize; dz++) {
            for (int dx = 0; dx < cellSize; dx++) {
                int index = LodChunkData.index(localX + dx, localZ + dz);
                float h = chunk.height[index];
                if (Float.isNaN(h)) {
                    continue;
                }
                int top = chunk.topColor[index];
                int side = chunk.sideColor[index];
                int tint = chunk.topTint[index];
                int sideTint = chunk.sideTint[index];
                if (chunk.isWater(index)) {
                    waterCount++;
                    waterHeightSum += h;
                    waterRed += (top >> 16) & 0xFF;
                    waterGreen += (top >> 8) & 0xFF;
                    waterBlue += top & 0xFF;
                } else {
                    solidCount++;
                    solidHeightSum += h;
                    topRed += (top >> 16) & 0xFF;
                    topGreen += (top >> 8) & 0xFF;
                    topBlue += top & 0xFF;
                    topTintRed += (tint >> 16) & 0xFF;
                    topTintGreen += (tint >> 8) & 0xFF;
                    topTintBlue += tint & 0xFF;
                    sideRed += (side >> 16) & 0xFF;
                    sideGreen += (side >> 8) & 0xFF;
                    sideBlue += side & 0xFF;
                    sideTintRed += (sideTint >> 16) & 0xFF;
                    sideTintGreen += (sideTint >> 8) & 0xFF;
                    sideTintBlue += sideTint & 0xFF;
                    if (!haveVisual) {
                        firstTopVisual = chunk.topVisual[index];
                        firstSideVisual = chunk.sideVisual[index];
                        haveVisual = true;
                    }
                }
            }
        }
        if (solidCount == 0 && waterCount == 0) {
            return null;
        }
        Cell cell = new Cell();
        if (waterCount > 0 && waterCount >= solidCount) {
            cell.water = true;
            cell.height = waterHeightSum / waterCount;
            int color = ((waterRed / waterCount) << 16) | ((waterGreen / waterCount) << 8) | (waterBlue / waterCount);
            cell.topColor = color;
            cell.topTint = color;
            cell.sideColor = LodBlockVisuals.darken(color, 0.82F);
            cell.sideTint = cell.sideColor;
            cell.topVisual = LodBlockVisuals.FLAT;
            cell.sideVisual = LodBlockVisuals.FLAT;
            return cell;
        }
        cell.water = false;
        cell.height = solidHeightSum / solidCount;
        cell.topColor = ((topRed / solidCount) << 16) | ((topGreen / solidCount) << 8) | (topBlue / solidCount);
        cell.topTint = ((topTintRed / solidCount) << 16) | ((topTintGreen / solidCount) << 8) | (topTintBlue / solidCount);
        cell.sideColor = ((sideRed / solidCount) << 16) | ((sideGreen / solidCount) << 8) | (sideBlue / solidCount);
        cell.sideTint = ((sideTintRed / solidCount) << 16) | ((sideTintGreen / solidCount) << 8) | (sideTintBlue / solidCount);
        cell.topVisual = firstTopVisual;
        cell.sideVisual = firstSideVisual;
        return cell;
    }

    private static final class Cell {
        float height;
        int topColor;
        int sideColor;
        int topTint;
        int sideTint;
        short topVisual;
        short sideVisual;
        boolean water;
    }
}
