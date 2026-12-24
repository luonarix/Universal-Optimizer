package dev.luonarix.universaloptimize.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Matrix4f;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;

import java.util.Map;

/**
 * Mesh LoD cho một vùng 4x4 chunk (64x64 block).
 *
 * <p>Vùng được gom thành một VBO tĩnh: mỗi ô có mặt trên và các vách đứng nối sang ô láng
 * giềng thấp hơn để terrain liền mạch, không hở. Độ phân giải tính theo số ô mỗi chunk:
 * dải gần 3/4 (12 ô/chunk, rộng 4/3 block), dải giữa 1/2 (8 ô/chunk, 2 block) và dải xa
 * 1/8 (2 ô/chunk, 8 block). Mặt trên/vách chỉ dùng màu chủ đạo bằng vertex color (không lấy
 * texture gốc của block) nên GPU không phải lấy mẫu/lặp tile atlas theo từng loại block.</p>
 */
final class LodRegion {
    static final int REGION_CHUNKS = 4;
    static final int REGION_BLOCKS = REGION_CHUNKS * 16;

    static final int NEAR_SAMPLES_PER_CHUNK = 12; // 3/4 độ phân giải (12 ô / chunk)
    static final int MID_SAMPLES_PER_CHUNK = 8;   // 1/2 độ phân giải (8 ô / chunk)
    static final int FAR_SAMPLES_PER_CHUNK = 2;   // 1/8 độ phân giải (2 ô / chunk)

    final int regionX;
    final int regionZ;
    final int samplesPerChunk;
    final int builtNearBand;
    final int builtMidBand;
    final int builtRadius;
    final int builtRenderDistance;
    final int builtCameraChunkX;
    final int builtCameraChunkZ;
    final int builtFingerprint;
    final long builtStamp;
    final VertexBuffer buffer;
    final AABB bounds;
    final int quadCount;

    private LodRegion(
        int regionX,
        int regionZ,
        int samplesPerChunk,
        int builtNearBand,
        int builtMidBand,
        int builtRadius,
        int builtRenderDistance,
        int builtCameraChunkX,
        int builtCameraChunkZ,
        int builtFingerprint,
        long builtStamp,
        VertexBuffer buffer,
        AABB bounds,
        int quadCount
    ) {
        this.regionX = regionX;
        this.regionZ = regionZ;
        this.samplesPerChunk = samplesPerChunk;
        this.builtNearBand = builtNearBand;
        this.builtMidBand = builtMidBand;
        this.builtRadius = builtRadius;
        this.builtRenderDistance = builtRenderDistance;
        this.builtCameraChunkX = builtCameraChunkX;
        this.builtCameraChunkZ = builtCameraChunkZ;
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

    static int samplesPerChunkForDistance(
        int chunkDistance,
        int renderDistance,
        int nearBandChunks,
        int midBandChunks
    ) {
        int nearEnd = renderDistance + Math.max(1, nearBandChunks);
        int midEnd = nearEnd + Math.max(1, midBandChunks);
        if (chunkDistance <= nearEnd) {
            return NEAR_SAMPLES_PER_CHUNK;
        }
        if (chunkDistance <= midEnd) {
            return MID_SAMPLES_PER_CHUNK;
        }
        return FAR_SAMPLES_PER_CHUNK;
    }

    static int samplesForRegion(
        int regionX,
        int regionZ,
        int cameraChunkX,
        int cameraChunkZ,
        int renderDistance,
        int nearBandChunks,
        int midBandChunks
    ) {
        int centerChunkX = regionX * REGION_CHUNKS + REGION_CHUNKS / 2;
        int centerChunkZ = regionZ * REGION_CHUNKS + REGION_CHUNKS / 2;
        int centerDistance = Math.max(
            Math.abs(centerChunkX - cameraChunkX),
            Math.abs(centerChunkZ - cameraChunkZ)
        );
        return samplesPerChunkForDistance(centerDistance, renderDistance, nearBandChunks, midBandChunks);
    }

    static int configFingerprint(
        int samplesPerChunk,
        int nearBand,
        int midBand,
        int radius,
        int renderDistance,
        boolean walls
    ) {
        int result = 17;
        result = 31 * result + samplesPerChunk;
        result = 31 * result + nearBand;
        result = 31 * result + midBand;
        result = 31 * result + radius;
        result = 31 * result + renderDistance;
        result = 31 * result + (walls ? 1 : 0);
        return result;
    }

    static LodRegion build(
        int regionX,
        int regionZ,
        int samplesPerChunk,
        int nearBand,
        int midBand,
        int radius,
        int renderDistance,
        int cameraChunkX,
        int cameraChunkZ,
        Map<Long, LodChunkData> data,
        boolean walls,
        int fingerprint,
        long builtStamp,
        int minBuildHeight
    ) {
        int cellsPerSide = REGION_CHUNKS * samplesPerChunk;
        int padded = cellsPerSide + 2;
        Cell[] cells = new Cell[padded * padded];
        int baseCellX = regionX * cellsPerSide;
        int baseCellZ = regionZ * cellsPerSide;
        for (int gz = -1; gz <= cellsPerSide; gz++) {
            for (int gx = -1; gx <= cellsPerSide; gx++) {
                boolean insideRegion = gx >= 0 && gx < cellsPerSide && gz >= 0 && gz < cellsPerSide;
                Cell cell;
                if (insideRegion) {
                    int globalCellX = baseCellX + gx;
                    int globalCellZ = baseCellZ + gz;
                    cell = sampleCell(
                        data,
                        Math.floorDiv(globalCellX, samplesPerChunk),
                        Math.floorDiv(globalCellZ, samplesPerChunk),
                        Math.floorMod(globalCellX, samplesPerChunk),
                        Math.floorMod(globalCellZ, samplesPerChunk),
                        samplesPerChunk,
                        radius
                    );
                } else {
                    cell = sampleNeighborCell(
                        data,
                        regionX,
                        regionZ,
                        gx,
                        gz,
                        cellsPerSide,
                        samplesPerChunk,
                        nearBand,
                        midBand,
                        renderDistance,
                        cameraChunkX,
                        cameraChunkZ,
                        radius
                    );
                }
                cells[(gz + 1) * padded + (gx + 1)] = cell;
            }
        }
        LodBlockVisuals.Visual flat = LodBlockVisuals.flatVisual();
        float flatU0 = flat.u0;
        float flatV0 = flat.v0;
        float flatU1 = flat.u1;
        float flatV1 = flat.v1;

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
                int globalCellX = baseCellX + gx;
                int globalCellZ = baseCellZ + gz;
                int chunkX = Math.floorDiv(globalCellX, samplesPerChunk);
                int chunkZ = Math.floorDiv(globalCellZ, samplesPerChunk);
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

                float x0 = cellCoord(gx, samplesPerChunk);
                float x1 = cellCoord(gx + 1, samplesPerChunk);
                float z0 = cellCoord(gz, samplesPerChunk);
                float z1 = cellCoord(gz + 1, samplesPerChunk);

                quads += addTop(
                    builder, x0, x1, z0, z1, height, cell.topColor,
                    flatU0, flatV0, flatU1, flatV1
                );

                if (!walls) {
                    continue;
                }

                // Chỉ dùng màu chủ đạo (không lấy texture block) để giảm tải GPU:
                // mỗi mặt trên/vách đúng 1 quad, không lặp tile texture.
                // Bắc (z-)
                Cell north = cells[gz * padded + (gx + 1)];
                float northY = wallBottom(north, height, minBuildHeight);
                if (northY < height - 0.02F) {
                    quads += addWall(
                        builder,
                        x0, z0, x1, z0,
                        northY, height,
                        0.0F, 1.0F,
                        cell.sideColor, 0.80F,
                        flatU0, flatV0, flatU1, flatV1
                    );
                    if (northY < minY) {
                        minY = northY;
                    }
                }
                // Nam (z+)
                Cell south = cells[(gz + 2) * padded + (gx + 1)];
                float southY = wallBottom(south, height, minBuildHeight);
                if (southY < height - 0.02F) {
                    quads += addWall(
                        builder,
                        x1, z1, x0, z1,
                        southY, height,
                        0.0F, -1.0F,
                        cell.sideColor, 0.80F,
                        flatU0, flatV0, flatU1, flatV1
                    );
                    if (southY < minY) {
                        minY = southY;
                    }
                }
                // Tây (x-)
                Cell west = cells[(gz + 1) * padded + gx];
                float westY = wallBottom(west, height, minBuildHeight);
                if (westY < height - 0.02F) {
                    quads += addWall(
                        builder,
                        x0, z1, x0, z0,
                        westY, height,
                        -1.0F, 0.0F,
                        cell.sideColor, 0.62F,
                        flatU0, flatV0, flatU1, flatV1
                    );
                    if (westY < minY) {
                        minY = westY;
                    }
                }
                // Đông (x+)
                Cell east = cells[(gz + 1) * padded + (gx + 2)];
                float eastY = wallBottom(east, height, minBuildHeight);
                if (eastY < height - 0.02F) {
                    quads += addWall(
                        builder,
                        x1, z0, x1, z1,
                        eastY, height,
                        1.0F, 0.0F,
                        cell.sideColor, 0.62F,
                        flatU0, flatV0, flatU1, flatV1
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
            samplesPerChunk,
            nearBand,
            midBand,
            radius,
            renderDistance,
            cameraChunkX,
            cameraChunkZ,
            fingerprint,
            builtStamp,
            buffer,
            bounds,
            quads
        );
    }

    private static float cellCoord(int localCell, int samplesPerChunk) {
        int chunkOffset = Math.floorDiv(localCell, samplesPerChunk);
        int cellInChunk = Math.floorMod(localCell, samplesPerChunk);
        return chunkOffset * 16.0F + cellInChunk * (16.0F / samplesPerChunk);
    }

    /**
     * Ô láng giềng không có dữ liệu (chưa đọc kịp hoặc ngoài bán kính) thì không dựng vách,
     * tránh tạo các "bức tường" cao 16 block rải rác ở rìa vùng dữ liệu.
     */
    private static float wallBottom(Cell neighbor, float height, int minBuildHeight) {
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
        float u0,
        float v0,
        float u1,
        float v1
    ) {
        int red = (color >> 16) & 0xFF;
        int green = (color >> 8) & 0xFF;
        int blue = color & 0xFF;
        vertex(builder, x0, y, z0, u0, v0, red, green, blue, 0.0F, 1.0F, 0.0F);
        vertex(builder, x0, y, z1, u0, v1, red, green, blue, 0.0F, 1.0F, 0.0F);
        vertex(builder, x1, y, z1, u1, v1, red, green, blue, 0.0F, 1.0F, 0.0F);
        vertex(builder, x1, y, z0, u1, v0, red, green, blue, 0.0F, 1.0F, 0.0F);
        return 1;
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
        int color,
        float shade,
        float u0,
        float v0,
        float u1,
        float v1
    ) {
        int shaded = LodBlockVisuals.darken(color, shade);
        int red = (shaded >> 16) & 0xFF;
        int green = (shaded >> 8) & 0xFF;
        int blue = shaded & 0xFF;
        vertex(builder, ax, topY, az, u0, v0, red, green, blue, nx, 0.0F, nz);
        vertex(builder, bx, topY, bz, u1, v0, red, green, blue, nx, 0.0F, nz);
        vertex(builder, bx, bottomY, bz, u1, v1, red, green, blue, nx, 0.0F, nz);
        vertex(builder, ax, bottomY, az, u0, v1, red, green, blue, nx, 0.0F, nz);
        return 1;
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

    /**
     * Lấy ô láng giềng nằm ngoài vùng. Nếu vùng kế bên dùng độ phân giải khác thì mẫu theo
     * đúng lưới của vùng đó và lấy độ cao thấp nhất trong các ô chồng lấn, để vách nối kín
     * ranh giới mà không hở hay z-fight khi xoay camera.
     */
    private static Cell sampleNeighborCell(
        Map<Long, LodChunkData> data,
        int regionX,
        int regionZ,
        int gx,
        int gz,
        int cellsPerSide,
        int samplesPerChunk,
        int nearBand,
        int midBand,
        int renderDistance,
        int cameraChunkX,
        int cameraChunkZ,
        int radius
    ) {
        boolean outsideX = gx < 0 || gx >= cellsPerSide;
        boolean outsideZ = gz < 0 || gz >= cellsPerSide;
        if (outsideX && outsideZ) {
            return null;
        }
        int neighborRegionX = regionX;
        int neighborRegionZ = regionZ;
        if (outsideX) {
            neighborRegionX = gx < 0 ? regionX - 1 : regionX + 1;
        }
        if (outsideZ) {
            neighborRegionZ = gz < 0 ? regionZ - 1 : regionZ + 1;
        }
        int neighborSamples = samplesForRegion(
            neighborRegionX,
            neighborRegionZ,
            cameraChunkX,
            cameraChunkZ,
            renderDistance,
            nearBand,
            midBand
        );
        int neighborCellsPerSide = REGION_CHUNKS * neighborSamples;

        // Khoảng toạ độ block (tương đối theo lưới của vùng hiện tại) của ô đệm.
        double cellStartX = (regionX * (double) cellsPerSide + gx) * (16.0 / samplesPerChunk);
        double cellEndX = cellStartX + 16.0 / samplesPerChunk;
        double cellStartZ = (regionZ * (double) cellsPerSide + gz) * (16.0 / samplesPerChunk);
        double cellEndZ = cellStartZ + 16.0 / samplesPerChunk;

        int fixedCellX = -1;
        int fixedCellZ = -1;
        int fromX;
        int toX;
        int fromZ;
        int toZ;
        if (outsideX) {
            fixedCellX = gx < 0
                ? (neighborRegionX + 1) * neighborCellsPerSide - 1
                : neighborRegionX * neighborCellsPerSide;
            fromX = fixedCellX;
            toX = fixedCellX;
            fromZ = cellIndexFloor(cellStartZ, neighborSamples);
            toZ = cellIndexCeilMinusOne(cellEndZ, neighborSamples);
        } else {
            fixedCellZ = gz < 0
                ? (neighborRegionZ + 1) * neighborCellsPerSide - 1
                : neighborRegionZ * neighborCellsPerSide;
            fromZ = fixedCellZ;
            toZ = fixedCellZ;
            fromX = cellIndexFloor(cellStartX, neighborSamples);
            toX = cellIndexCeilMinusOne(cellEndX, neighborSamples);
        }
        if (toX < fromX) {
            toX = fromX;
        }
        if (toZ < fromZ) {
            toZ = fromZ;
        }
        // Giới hạn theo vùng kế bên để không lấn sang vùng khác khi lưới lệch.
        int neighborMinX = neighborRegionX * neighborCellsPerSide;
        int neighborMaxX = neighborMinX + neighborCellsPerSide - 1;
        int neighborMinZ = neighborRegionZ * neighborCellsPerSide;
        int neighborMaxZ = neighborMinZ + neighborCellsPerSide - 1;
        if (outsideX) {
            fromZ = Math.max(fromZ, neighborMinZ);
            toZ = Math.min(toZ, neighborMaxZ);
        } else {
            fromX = Math.max(fromX, neighborMinX);
            toX = Math.min(toX, neighborMaxX);
        }
        Cell best = null;
        for (int cellZ = fromZ; cellZ <= toZ; cellZ++) {
            for (int cellX = fromX; cellX <= toX; cellX++) {
                Cell sampled = sampleCell(
                    data,
                    Math.floorDiv(cellX, neighborSamples),
                    Math.floorDiv(cellZ, neighborSamples),
                    Math.floorMod(cellX, neighborSamples),
                    Math.floorMod(cellZ, neighborSamples),
                    neighborSamples,
                    radius
                );
                if (sampled == null) {
                    continue;
                }
                if (best == null || sampled.height < best.height) {
                    best = sampled;
                }
            }
        }
        return best;
    }

    private static int cellIndexFloor(double worldBlock, int samplesPerChunk) {
        return (int) Math.floor((worldBlock * samplesPerChunk) / 16.0 + 1.0E-4);
    }

    private static int cellIndexCeilMinusOne(double worldBlock, int samplesPerChunk) {
        return (int) Math.ceil((worldBlock * samplesPerChunk) / 16.0 - 1.0E-4) - 1;
    }

    private static Cell sampleCell(
        Map<Long, LodChunkData> data,
        int chunkX,
        int chunkZ,
        int localCellX,
        int localCellZ,
        int samplesPerChunk,
        int radius
    ) {
        if (LodTerrainRenderer.chunkDistance(chunkX, chunkZ) > radius) {
            return null;
        }
        LodChunkData chunk = data.get(ChunkPos.asLong(chunkX, chunkZ));
        if (chunk == null) {
            return null;
        }
        // Chia 16 block của chunk thành samplesPerChunk ô liên tiếp, không chồng lấn và phủ kín
        // mọi block (với 12 ô/chunk sẽ có 4 ô lấy 2 block và 8 ô lấy 1 block).
        int startX = localCellX * 16 / samplesPerChunk;
        int endX = (localCellX + 1) * 16 / samplesPerChunk;
        int startZ = localCellZ * 16 / samplesPerChunk;
        int endZ = (localCellZ + 1) * 16 / samplesPerChunk;
        if (endX <= startX) {
            endX = Math.min(16, startX + 1);
        }
        if (endZ <= startZ) {
            endZ = Math.min(16, startZ + 1);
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
        int waterRed = 0;
        int waterGreen = 0;
        int waterBlue = 0;

        for (int dz = startZ; dz < endZ; dz++) {
            for (int dx = startX; dx < endX; dx++) {
                int index = LodChunkData.index(dx, dz);
                if (!chunk.hasColumn(index)) {
                    continue;
                }
                float h = chunk.heightAt(index);
                int top = chunk.topColor[index];
                if (chunk.isWater(index)) {
                    waterCount++;
                    waterHeightSum += h;
                    waterRed += (top >> 16) & 0xFF;
                    waterGreen += (top >> 8) & 0xFF;
                    waterBlue += top & 0xFF;
                } else {
                    int side = chunk.sideColor[index];
                    solidCount++;
                    solidHeightSum += h;
                    topRed += (top >> 16) & 0xFF;
                    topGreen += (top >> 8) & 0xFF;
                    topBlue += top & 0xFF;
                    sideRed += (side >> 16) & 0xFF;
                    sideGreen += (side >> 8) & 0xFF;
                    sideBlue += side & 0xFF;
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
            cell.sideColor = LodBlockVisuals.darken(color, 0.82F);
            return cell;
        }
        cell.water = false;
        cell.height = solidHeightSum / solidCount;
        cell.topColor = ((topRed / solidCount) << 16) | ((topGreen / solidCount) << 8) | (topBlue / solidCount);
        cell.sideColor = ((sideRed / solidCount) << 16) | ((sideGreen / solidCount) << 8) | (sideBlue / solidCount);
        return cell;
    }

    private static final class Cell {
        float height;
        int topColor;
        int sideColor;
        boolean water;
    }
}
