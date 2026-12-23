package dev.luonarix.universaloptimize.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Matrix4f;
import dev.luonarix.universaloptimize.OptimizeConfig;
import dev.luonarix.universaloptimize.OptimizeStats;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MaterialColor;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * LoD (Level of Detail) renderer cho terrain ở xa.
 *
 * <p>Trong bán kính {@link OptimizeConfig#lodStartChunkDistance} chunk, terrain được render đầy đủ
 * như bình thường. Ngoài bán kính đó, các section chunk đầy đủ bị ẩn khỏi đường vẽ (vanilla qua
 * {@code LevelRendererMixin}, Sodium qua {@code SodiumRenderSectionManagerMixin}) và được thay bằng
 * bề mặt heightmap gộp ô: mỗi chunk chia thành {@code lodResolution x lodResolution} ô, mỗi ô là
 * một quad phẳng tại độ cao mặt đất với màu map color + biome tint. Dữ liệu được cache theo chunk
 * và dựng lại giới hạn mỗi frame nên không gây khựng khi bay nhanh.</p>
 */
public final class LodTerrainRenderer {
    private static final Map<Long, LodChunk> CACHE = new HashMap<>();
    private static final float CELL_TOP_OFFSET = 0.03F;
    private static ClientLevel cachedLevel;
    private static long lastPruneMs;

    public static volatile int lastRenderedChunks;
    public static volatile int lastRenderedCells;

    private LodTerrainRenderer() {
    }

    public static boolean isActive(ClientLevel level) {
        if (!OptimizeConfig.enabled || !OptimizeConfig.lodRenderer || level == null) {
            return false;
        }
        return OptimizeConfig.lodOtherDimensions || level.dimension() == Level.OVERWORLD;
    }

    public static void reset() {
        CACHE.clear();
        cachedLevel = null;
        lastRenderedChunks = 0;
        lastRenderedCells = 0;
    }

    public static void recordHiddenSections(int count) {
        if (count > 0) {
            OptimizeStats.lodSectionsHidden.add(count);
        }
    }

    /** Trả về true nếu section có origin (block) nằm ngoài bán kính render đầy đủ. */
    public static boolean shouldHideSection(int originX, int originZ, double cameraX, double cameraZ) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!isActive(minecraft.level) || minecraft.player == null) {
            return false;
        }
        int cameraChunkX = Mth.floor(cameraX) >> 4;
        int cameraChunkZ = Mth.floor(cameraZ) >> 4;
        return shouldHideChunkColumn(originX >> 4, originZ >> 4, cameraChunkX, cameraChunkZ);
    }

    /** Kiểm tra theo toạ độ chunk (dùng cho cả vanilla và Sodium). */
    public static boolean shouldHideChunkColumn(int chunkX, int chunkZ, int cameraChunkX, int cameraChunkZ) {
        int near = OptimizeConfig.effectiveLodStartChunks();
        return Math.max(Math.abs(chunkX - cameraChunkX), Math.abs(chunkZ - cameraChunkZ)) > near;
    }

    public static void render(PoseStack poseStack, Matrix4f projectionMatrix, Camera camera, float tickDelta) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (!isActive(level) || minecraft.player == null || minecraft.options == null) {
            lastRenderedChunks = 0;
            lastRenderedCells = 0;
            return;
        }
        if (cachedLevel != level) {
            CACHE.clear();
            cachedLevel = level;
            lastPruneMs = 0L;
        }

        Vec3 cameraPos = camera.getPosition();
        double cameraX = cameraPos.x;
        double cameraY = cameraPos.y;
        double cameraZ = cameraPos.z;
        int cameraChunkX = Mth.floor(cameraX) >> 4;
        int cameraChunkZ = Mth.floor(cameraZ) >> 4;
        int near = OptimizeConfig.effectiveLodStartChunks();
        int radius = minecraft.options.getEffectiveRenderDistance();
        int configuredMax = OptimizeConfig.lodMaxChunkDistance;
        if (configuredMax > 0) {
            radius = Math.min(radius, configuredMax);
        }
        radius = Math.min(radius, 64);
        if (radius <= near) {
            lastRenderedChunks = 0;
            lastRenderedCells = 0;
            return;
        }

        int resolution = Math.max(1, Math.min(8, OptimizeConfig.lodResolution));
        int maxBuilds = Math.max(1, Math.min(32, OptimizeConfig.lodMaxBuildsPerFrame));
        int refreshSeconds = Math.max(0, Math.min(60, OptimizeConfig.lodRefreshSeconds));
        long nowMs = System.currentTimeMillis();
        long refreshMs = refreshSeconds * 1000L;
        int buildsThisFrame = 0;

        // Dựng/cập nhật cache có giới hạn mỗi frame.
        for (int dz = -radius; dz <= radius; dz++) {
            int chunkZ = cameraChunkZ + dz;
            for (int dx = -radius; dx <= radius; dx++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) <= near) {
                    continue;
                }
                int chunkX = cameraChunkX + dx;
                long key = ChunkPos.asLong(chunkX, chunkZ);
                LevelChunk chunk = getLoadedChunk(level, chunkX, chunkZ);
                if (chunk == null) {
                    CACHE.remove(key);
                    continue;
                }
                LodChunk cached = CACHE.get(key);
                boolean stale = cached == null
                    || (refreshMs > 0L && nowMs - cached.builtAtMs >= refreshMs);
                if (stale && buildsThisFrame < maxBuilds) {
                    cached = buildChunk(level, minecraft, chunk, chunkX, chunkZ, resolution, nowMs);
                    CACHE.put(key, cached);
                    buildsThisFrame++;
                }
                // Nếu chưa kịp dựng thì bỏ qua frame này; chunk sẽ xuất hiện ở frame kế tiếp.
            }
        }

        int renderedChunks = 0;
        int renderedCells = 0;
        float maxDistanceBlocks = radius * 16.0F;
        boolean fade = OptimizeConfig.lodDistanceFade && maxDistanceBlocks > 16.0F;
        float fadeStart = maxDistanceBlocks * 0.65F;
        float fadeRange = Math.max(1.0F, maxDistanceBlocks - fadeStart);

        Tesselator tesselator = Tesselator.getInstance();
        BufferBuilder bufferBuilder = tesselator.getBuilder();
        Matrix4f matrix = poseStack.last().pose();

        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.disableTexture();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();

        bufferBuilder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int dz = -radius; dz <= radius; dz++) {
            int chunkZ = cameraChunkZ + dz;
            for (int dx = -radius; dx <= radius; dx++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) <= near) {
                    continue;
                }
                int chunkX = cameraChunkX + dx;
                LodChunk lod = CACHE.get(ChunkPos.asLong(chunkX, chunkZ));
                if (lod == null || lod.cellCount == 0) {
                    continue;
                }
                renderedChunks++;
                for (int i = 0; i < lod.cellCount; i++) {
                    int base = i * 5;
                    float minX = lod.geometry[base];
                    float maxX = lod.geometry[base + 1];
                    float minZ = lod.geometry[base + 2];
                    float maxZ = lod.geometry[base + 3];
                    float y = lod.geometry[base + 4] + CELL_TOP_OFFSET;
                    int color = lod.colors[i];
                    float red = ((color >> 16) & 0xFF) / 255.0F;
                    float green = ((color >> 8) & 0xFF) / 255.0F;
                    float blue = (color & 0xFF) / 255.0F;

                    int alpha = 255;
                    if (fade) {
                        double centerX = (minX + maxX) * 0.5;
                        double centerZ = (minZ + maxZ) * 0.5;
                        double ddx = centerX - cameraX;
                        double ddz = centerZ - cameraZ;
                        float distance = (float) Math.sqrt(ddx * ddx + ddz * ddz);
                        if (distance > fadeStart) {
                            float t = Math.min(1.0F, (distance - fadeStart) / fadeRange);
                            alpha = Math.round(255.0F - t * 190.0F);
                        }
                    }

                    float x0 = minX - (float) cameraX;
                    float x1 = maxX - (float) cameraX;
                    float yv = y - (float) cameraY;
                    float z0 = minZ - (float) cameraZ;
                    float z1 = maxZ - (float) cameraZ;

                    bufferBuilder.vertex(matrix, x0, yv, z0).color(red, green, blue, alpha / 255.0F).endVertex();
                    bufferBuilder.vertex(matrix, x0, yv, z1).color(red, green, blue, alpha / 255.0F).endVertex();
                    bufferBuilder.vertex(matrix, x1, yv, z1).color(red, green, blue, alpha / 255.0F).endVertex();
                    bufferBuilder.vertex(matrix, x1, yv, z0).color(red, green, blue, alpha / 255.0F).endVertex();
                    renderedCells++;
                }
            }
        }

        bufferBuilder.end();
        if (renderedCells > 0) {
            BufferUploader.end(bufferBuilder);
        } else {
            bufferBuilder.clear();
        }

        RenderSystem.enableCull();
        RenderSystem.enableTexture();
        RenderSystem.disableBlend();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        lastRenderedChunks = renderedChunks;
        lastRenderedCells = renderedCells;

        if (lastPruneMs == 0L || nowMs - lastPruneMs > 5000L) {
            lastPruneMs = nowMs;
            pruneCache(level, cameraChunkX, cameraChunkZ, radius + 6);
        }
    }

    private static LevelChunk getLoadedChunk(ClientLevel level, int chunkX, int chunkZ) {
        LevelChunk chunk = level.getChunkSource().getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
        if (chunk == null) {
            return null;
        }
        ChunkPos pos = chunk.getPos();
        if (pos.x != chunkX || pos.z != chunkZ) {
            return null;
        }
        return chunk;
    }

    private static LodChunk buildChunk(
        ClientLevel level,
        Minecraft minecraft,
        LevelChunk chunk,
        int chunkX,
        int chunkZ,
        int resolution,
        long nowMs
    ) {
        int cellsPerSide = resolution;
        int total = cellsPerSide * cellsPerSide;
        float[] geometry = new float[total * 5];
        int[] colors = new int[total];
        int cellCount = 0;
        float cellSize = 16.0F / cellsPerSide;
        int minBuildHeight = level.getMinBuildHeight();
        int maxBuildHeight = level.getMaxBuildHeight();
        int baseX = chunkX << 4;
        int baseZ = chunkZ << 4;

        for (int cellZ = 0; cellZ < cellsPerSide; cellZ++) {
            int localZ = Math.min(15, (int) ((cellZ + 0.5F) * cellSize));
            for (int cellX = 0; cellX < cellsPerSide; cellX++) {
                int localX = Math.min(15, (int) ((cellX + 0.5F) * cellSize));
                int y = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, localX, localZ);
                if (y < minBuildHeight || y >= maxBuildHeight) {
                    continue;
                }
                int worldX = baseX + localX;
                int worldZ = baseZ + localZ;
                BlockPos pos = new BlockPos(worldX, y, worldZ);
                BlockState state = chunk.getBlockState(pos);
                if (state.isAir()) {
                    continue;
                }
                MaterialColor mapColor = state.getMapColor(level, pos);
                int color = mapColor == null ? 0 : mapColor.col;
                int tint = minecraft.getBlockColors().getColor(state, level, pos);
                if (tint != -1) {
                    color = tint;
                }
                int base = cellCount * 5;
                geometry[base] = baseX + cellX * cellSize;
                geometry[base + 1] = baseX + (cellX + 1) * cellSize;
                geometry[base + 2] = baseZ + cellZ * cellSize;
                geometry[base + 3] = baseZ + (cellZ + 1) * cellSize;
                geometry[base + 4] = y + 1.0F;
                colors[cellCount] = color & 0xFFFFFF;
                cellCount++;
            }
        }

        return new LodChunk(geometry, colors, cellCount, nowMs);
    }

    private static void pruneCache(ClientLevel level, int cameraChunkX, int cameraChunkZ, int keepRadius) {
        if (CACHE.isEmpty()) {
            return;
        }
        Iterator<Map.Entry<Long, LodChunk>> iterator = CACHE.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Long, LodChunk> entry = iterator.next();
            long key = entry.getKey();
            int chunkX = ChunkPos.getX(key);
            int chunkZ = ChunkPos.getZ(key);
            int distance = Math.max(Math.abs(chunkX - cameraChunkX), Math.abs(chunkZ - cameraChunkZ));
            if (distance > keepRadius || getLoadedChunk(level, chunkX, chunkZ) == null) {
                iterator.remove();
            }
        }
    }

    private static final class LodChunk {
        final float[] geometry;
        final int[] colors;
        final int cellCount;
        final long builtAtMs;

        LodChunk(float[] geometry, int[] colors, int cellCount, long builtAtMs) {
            this.geometry = geometry;
            this.colors = colors;
            this.cellCount = cellCount;
            this.builtAtMs = builtAtMs;
        }
    }
}
