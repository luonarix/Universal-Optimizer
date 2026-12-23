package dev.luonarix.universaloptimize.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Matrix4f;
import dev.luonarix.universaloptimize.OptimizeConfig;
import dev.luonarix.universaloptimize.OptimizeStats;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Material;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * LoD (Level of Detail) renderer cho terrain ở xa theo phong cách Distant Horizons.
 *
 * <p>Trong bán kính {@link OptimizeConfig#lodStartChunkDistance} chunk, terrain được render đầy đủ
 * như bình thường. Ngoài bán kính đó, các section chunk đầy đủ bị ẩn khỏi đường vẽ (vanilla qua
 * {@code LevelRendererMixin}, Sodium qua {@code SodiumRenderSectionManagerMixin}) và được thay bằng
 * mesh LoD đa cấp:</p>
 * <ul>
 *   <li>Mỗi chunk có dữ liệu 16x16 cột: độ cao mặt trên, màu mặt trên/vách (đã gồm biome tint),
 *       sprite texture atlas và cờ chất lỏng.</li>
 *   <li>Dữ liệu chunk được gom thành mesh vùng 4x4 chunk, có mặt trên và vách đứng nối các ô lệch
 *       độ cao nên terrain liền mạch, không hở.</li>
 *   <li>Kích thước ô tự động thô dần theo khoảng cách (1/2 -> 4 -> 8 -> 16 block), càng xa càng
 *       ít đa giác.</li>
 *   <li>Mỗi vùng là một VBO tĩnh, được frustum cull theo AABB và vẽ bằng shader block có hoà sương
 *       mờ theo khoảng cách.</li>
 *   <li>Dữ liệu chunk đã dựng được giữ lại trong bộ nhớ khi chunk bị dỡ; ở thế giới đơn, luồng nền
 *       đọc thêm file vùng ({@code region/r.x.z.mca}) để hiển thị phần đã khám phá ngoài render
 *       distance của game.</li>
 * </ul>
 */
public final class LodTerrainRenderer {
    private static final int MAX_CACHED_CHUNKS = 16000;
    private static final int PRUNE_TARGET_CHUNKS = 12000;
    private static final int MAX_DISK_RESULTS_PER_FRAME = 16;

    private static final Map<Long, LodChunkData> CHUNK_DATA = new HashMap<>();
    private static final Map<Long, LodRegion> REGIONS = new HashMap<>();
    private static final Set<Long> DIRTY_REGIONS = new HashSet<>();
    private static final BlockPos.MutableBlockPos MUTABLE_POS = new BlockPos.MutableBlockPos();

    private static ClientLevel cachedLevel;
    private static LodWorldCache worldCache;
    private static Path worldCachePath;
    private static int worldCacheGeneration;
    private static long lastPruneMs;
    private static int lastFingerprint;
    private static Frustum frustum;
    private static volatile int activeCameraChunkX;
    private static volatile int activeCameraChunkZ;

    public static volatile int lastRenderedChunks;
    public static volatile int lastRenderedCells;
    public static volatile int lastRenderedRegions;
    public static volatile int lastRenderedQuads;
    public static volatile int cachedDiskChunks;
    public static volatile int pendingDiskRequests;
    public static volatile int activeRadiusChunks;

    private LodTerrainRenderer() {
    }

    public static boolean isActive(ClientLevel level) {
        if (!OptimizeConfig.enabled || !OptimizeConfig.lodRenderer || level == null) {
            return false;
        }
        return OptimizeConfig.lodOtherDimensions || level.dimension() == Level.OVERWORLD;
    }

    public static void setFrustum(Frustum newFrustum) {
        frustum = newFrustum;
    }

    public static void reset() {
        for (LodRegion region : REGIONS.values()) {
            closeRegion(region);
        }
        REGIONS.clear();
        DIRTY_REGIONS.clear();
        CHUNK_DATA.clear();
        closeWorldCache();
        cachedLevel = null;
        lastFingerprint = 0;
        lastPruneMs = 0L;
        frustum = null;
        lastRenderedChunks = 0;
        lastRenderedCells = 0;
        lastRenderedRegions = 0;
        lastRenderedQuads = 0;
        cachedDiskChunks = 0;
        pendingDiskRequests = 0;
        activeRadiusChunks = 0;
    }

    /** Gọi khi resource pack đổi để texture atlas và các VBO LoD được dựng lại. */
    public static void reloadResources() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft != null) {
            minecraft.execute(() -> {
                LodBlockVisuals.clear();
                reset();
            });
        } else {
            LodBlockVisuals.clear();
            reset();
        }
    }

    public static int cachedChunkCount() {
        return CHUNK_DATA.size();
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

    static int chunkDistance(int chunkX, int chunkZ) {
        return Math.max(Math.abs(chunkX - activeCameraChunkX), Math.abs(chunkZ - activeCameraChunkZ));
    }

    public static void render(PoseStack poseStack, Matrix4f projectionMatrix, Camera camera, float tickDelta) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (!isActive(level) || minecraft.player == null || minecraft.options == null) {
            lastRenderedChunks = 0;
            lastRenderedCells = 0;
            lastRenderedRegions = 0;
            lastRenderedQuads = 0;
            activeRadiusChunks = 0;
            return;
        }
        long nowMs = System.currentTimeMillis();
        if (cachedLevel != level) {
            reset();
            cachedLevel = level;
            lastFingerprint = 0;
            lastPruneMs = 0L;
        }

        Vec3 cameraPos = camera.getPosition();
        double cameraX = cameraPos.x;
        double cameraY = cameraPos.y;
        double cameraZ = cameraPos.z;
        int cameraChunkX = Mth.floor(cameraX) >> 4;
        int cameraChunkZ = Mth.floor(cameraZ) >> 4;
        activeCameraChunkX = cameraChunkX;
        activeCameraChunkZ = cameraChunkZ;
        int near = OptimizeConfig.effectiveLodStartChunks();
        int renderDistance = minecraft.options.getEffectiveRenderDistance();
        int radius;
        if (OptimizeConfig.lodMaxChunkDistance > 0) {
            radius = OptimizeConfig.lodMaxChunkDistance;
        } else {
            radius = renderDistance;
        }
        radius = Math.max(2, Math.min(128, radius));
        activeRadiusChunks = radius;
        if (radius <= near) {
            lastRenderedChunks = 0;
            lastRenderedCells = 0;
            lastRenderedRegions = 0;
            lastRenderedQuads = 0;
            pendingDiskRequests = 0;
            return;
        }

        int maxBuilds = Math.max(1, Math.min(16, OptimizeConfig.lodMaxBuildsPerFrame));
        int maxRegionBuilds = Math.max(1, maxBuilds / 2);
        int refreshSeconds = Math.max(0, Math.min(60, OptimizeConfig.lodRefreshSeconds));
        long refreshMs = refreshSeconds * 1000L;

        updateWorldCache(level, minecraft);

        int cellNear = OptimizeConfig.sanitizeNearCellSize(OptimizeConfig.lodNearCellSize);
        int cellMax = OptimizeConfig.sanitizeMaxCellSize(OptimizeConfig.lodMaxCellSize);
        boolean adaptive = OptimizeConfig.lodAdaptiveDetail;
        int levelWidth = Math.max(2, Math.min(16, OptimizeConfig.lodLevelWidthChunks));
        boolean textures = OptimizeConfig.lodBlockTextures;
        boolean walls = OptimizeConfig.lodVerticalWalls;
        int fingerprint = cellNear;
        fingerprint = 31 * fingerprint + cellMax;
        fingerprint = 31 * fingerprint + (adaptive ? 1 : 0);
        fingerprint = 31 * fingerprint + levelWidth;
        fingerprint = 31 * fingerprint + (textures ? 1 : 0);
        fingerprint = 31 * fingerprint + (walls ? 1 : 0);
        if (fingerprint != lastFingerprint) {
            lastFingerprint = fingerprint;
            DIRTY_REGIONS.addAll(REGIONS.keySet());
        }

        // 1. Dựng dữ liệu cột cho các chunk đang tải, giới hạn mỗi frame.
        int buildsThisFrame = 0;
        int loadedScanRadius = Math.min(radius, renderDistance + 1);
        for (int dz = -loadedScanRadius; dz <= loadedScanRadius && buildsThisFrame < maxBuilds; dz++) {
            int chunkZ = cameraChunkZ + dz;
            for (int dx = -loadedScanRadius; dx <= loadedScanRadius && buildsThisFrame < maxBuilds; dx++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) <= near) {
                    continue;
                }
                int chunkX = cameraChunkX + dx;
                long key = ChunkPos.asLong(chunkX, chunkZ);
                LodChunkData existing = CHUNK_DATA.get(key);
                boolean stale = existing == null || !existing.fromLoadedChunk
                    || (refreshMs > 0L && nowMs - existing.lastBuiltMs >= refreshMs);
                if (!stale) {
                    continue;
                }
                LevelChunk chunk = getLoadedChunk(level, chunkX, chunkZ);
                if (chunk == null) {
                    continue;
                }
                LodChunkData built = buildFromLoadedChunk(level, minecraft, chunk, chunkX, chunkZ, nowMs);
                CHUNK_DATA.put(key, built);
                markDirtyForChunk(chunkX, chunkZ);
                buildsThisFrame++;
            }
        }

        // 2. Chuyển kết quả đọc từ file vùng sang dữ liệu cột (có ngân sách).
        int diskResults = 0;
        if (worldCache != null) {
            LodWorldCache.Result result;
            while (diskResults < MAX_DISK_RESULTS_PER_FRAME && (result = worldCache.pollResult()) != null) {
                diskResults++;
                if (result.generation != worldCacheGeneration) {
                    continue;
                }
                int dist = Math.max(Math.abs(result.chunkX - cameraChunkX), Math.abs(result.chunkZ - cameraChunkZ));
                if (dist > radius + 1) {
                    continue;
                }
                long key = ChunkPos.asLong(result.chunkX, result.chunkZ);
                LodChunkData existing = CHUNK_DATA.get(key);
                if (existing != null && existing.fromLoadedChunk) {
                    continue;
                }
                LodChunkData built = buildFromDiskResult(result);
                if (built != null) {
                    CHUNK_DATA.put(key, built);
                    markDirtyForChunk(result.chunkX, result.chunkZ);
                    OptimizeStats.lodChunksFromDisk.increment();
                }
            }
            // 3. Yêu cầu đọc nền các chunk còn thiếu trong bán kính LoD.
            int requestsThisFrame = 0;
            for (int dz = -radius; dz <= radius && requestsThisFrame < 512; dz++) {
                int chunkZ = cameraChunkZ + dz;
                for (int dx = -radius; dx <= radius && requestsThisFrame < 512; dx++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) <= near) {
                        continue;
                    }
                    int chunkX = cameraChunkX + dx;
                    if (CHUNK_DATA.containsKey(ChunkPos.asLong(chunkX, chunkZ))) {
                        continue;
                    }
                    if (worldCache.request(chunkX, chunkZ, worldCacheGeneration)) {
                        requestsThisFrame++;
                    }
                }
            }
            pendingDiskRequests = worldCache.queuedCount();
            cachedDiskChunks = worldCache.absentCount();
        } else {
            pendingDiskRequests = 0;
            cachedDiskChunks = 0;
        }

        // 4. Dựng/cập nhật mesh vùng theo ngân sách.
        int regionsBuilt = 0;
        int minRegionX = (cameraChunkX - radius) >> 2;
        int maxRegionX = (cameraChunkX + radius) >> 2;
        int minRegionZ = (cameraChunkZ - radius) >> 2;
        int maxRegionZ = (cameraChunkZ + radius) >> 2;
        int minBuildHeight = level.getMinBuildHeight();
        for (int regionZ = minRegionZ; regionZ <= maxRegionZ && regionsBuilt < maxRegionBuilds; regionZ++) {
            for (int regionX = minRegionX; regionX <= maxRegionX && regionsBuilt < maxRegionBuilds; regionX++) {
                if (regionChunkDistance(regionX, regionZ, cameraChunkX, cameraChunkZ) > radius) {
                    continue;
                }
                long key = ChunkPos.asLong(regionX, regionZ);
                int centerChunkX = regionX * LodRegion.REGION_CHUNKS + 2;
                int centerChunkZ = regionZ * LodRegion.REGION_CHUNKS + 2;
                int centerDistance = Math.max(Math.abs(centerChunkX - cameraChunkX), Math.abs(centerChunkZ - cameraChunkZ));
                int cellSize = LodRegion.cellSizeForDistance(centerDistance, near);
                int regionFingerprint = LodRegion.configFingerprint(cellSize, near, radius, textures, walls);
                LodRegion existing = REGIONS.get(key);
                boolean dirty = DIRTY_REGIONS.contains(key);
                if (existing != null && !dirty && existing.builtFingerprint == regionFingerprint) {
                    continue;
                }
                LodRegion built = LodRegion.build(
                    regionX,
                    regionZ,
                    cellSize,
                    near,
                    radius,
                    CHUNK_DATA,
                    textures,
                    walls,
                    regionFingerprint,
                    nowMs,
                    minBuildHeight
                );
                REGIONS.put(key, built);
                DIRTY_REGIONS.remove(key);
                if (existing != null) {
                    closeRegion(existing);
                }
                regionsBuilt++;
                if (built.hasGeometry()) {
                    OptimizeStats.lodRegionsBuilt.increment();
                }
            }
        }

        // 5. Vẽ các vùng LoD còn trong frustum.
        int renderedRegions = 0;
        int renderedQuads = 0;
        ShaderInstance solidShader = GameRenderer.getRendertypeSolidShader();
        if (solidShader != null && !REGIONS.isEmpty()) {
            if (solidShader.CHUNK_OFFSET != null) {
                solidShader.CHUNK_OFFSET.set(0.0F, 0.0F, 0.0F);
            }
            LightTexture lightTexture = minecraft.gameRenderer.lightTexture();
            float oldFogStart = RenderSystem.getShaderFogStart();
            float oldFogEnd = RenderSystem.getShaderFogEnd();
            boolean fogChanged = false;
            if (OptimizeConfig.lodFogBlend) {
                float nearBlocks = near * 16.0F;
                float farBlocks = radius * 16.0F;
                float newStart = Math.max(oldFogStart, nearBlocks);
                float newEnd = Math.max(oldFogEnd, farBlocks * 0.96F);
                if (newEnd <= newStart) {
                    newEnd = newStart + 16.0F;
                }
                RenderSystem.setShaderFogStart(newStart);
                RenderSystem.setShaderFogEnd(newEnd);
                fogChanged = true;
            }
            try {
                RenderSystem.setShader(GameRenderer::getRendertypeSolidShader);
                RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
                RenderSystem.enableDepthTest();
                RenderSystem.depthMask(true);
                RenderSystem.disableBlend();
                RenderSystem.disableCull();
                RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_BLOCKS);
                lightTexture.turnOnLightLayer();
                Matrix4f matrix = poseStack.last().pose();
                Frustum activeFrustum = frustum;
                for (LodRegion region : REGIONS.values()) {
                    if (!region.hasGeometry()) {
                        continue;
                    }
                    if (activeFrustum != null && !activeFrustum.isVisible(region.bounds)) {
                        continue;
                    }
                    region.draw(matrix, projectionMatrix, solidShader, cameraX, cameraY, cameraZ);
                    renderedRegions++;
                    renderedQuads += region.quadCount;
                }
                lightTexture.turnOffLightLayer();
            } catch (Throwable throwable) {
                // Lỗi vẽ LoD không được làm hỏng cả frame của game.
            } finally {
                if (fogChanged) {
                    RenderSystem.setShaderFogStart(oldFogStart);
                    RenderSystem.setShaderFogEnd(oldFogEnd);
                }
                RenderSystem.enableCull();
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            }
        }

        lastRenderedChunks = renderedRegions;
        lastRenderedCells = renderedQuads;
        lastRenderedRegions = renderedRegions;
        lastRenderedQuads = renderedQuads;
        activeRadiusChunks = radius;

        if (lastPruneMs == 0L || nowMs - lastPruneMs > 5000L) {
            lastPruneMs = nowMs;
            prune(level, cameraChunkX, cameraChunkZ, radius);
        }
    }

    private static void updateWorldCache(ClientLevel level, Minecraft minecraft) {
        Path desired = null;
        if (OptimizeConfig.lodLoadWorldCache) {
            IntegratedServer server = minecraft.getSingleplayerServer();
            if (server != null) {
                try {
                    Path root = server.getWorldPath(LevelResource.ROOT);
                    if (root != null) {
                        desired = resolveRegionDir(root, level.dimension().location());
                    }
                } catch (Throwable throwable) {
                    desired = null;
                }
            }
        }
        if (desired == null) {
            if (worldCache != null) {
                closeWorldCache();
            }
            return;
        }
        if (worldCache == null || !desired.equals(worldCachePath)) {
            closeWorldCache();
            worldCachePath = desired;
            worldCacheGeneration++;
            worldCache = new LodWorldCache(desired);
            worldCache.beginGeneration(worldCacheGeneration);
        }
    }

    private static Path resolveRegionDir(Path root, ResourceLocation dimension) {
        String namespace = dimension.getNamespace();
        String path = dimension.getPath();
        if ("minecraft".equals(namespace) && "overworld".equals(path)) {
            return root.resolve("region");
        }
        if ("minecraft".equals(namespace) && "the_nether".equals(path)) {
            return root.resolve("DIM-1").resolve("region");
        }
        if ("minecraft".equals(namespace) && "the_end".equals(path)) {
            return root.resolve("DIM1").resolve("region");
        }
        return root.resolve("dimensions").resolve(namespace).resolve(path).resolve("region");
    }

    private static void closeWorldCache() {
        if (worldCache != null) {
            worldCache.close();
            worldCache = null;
        }
        worldCachePath = null;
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

    private static LodChunkData buildFromLoadedChunk(
        ClientLevel level,
        Minecraft minecraft,
        LevelChunk chunk,
        int chunkX,
        int chunkZ,
        long nowMs
    ) {
        LodChunkData data = new LodChunkData(chunkX, chunkZ);
        data.fromLoadedChunk = true;
        data.lastBuiltMs = nowMs;
        int baseX = chunkX << 4;
        int baseZ = chunkZ << 4;
        int minBuildHeight = level.getMinBuildHeight();
        int maxBuildHeight = level.getMaxBuildHeight();
        for (int localZ = 0; localZ < 16; localZ++) {
            for (int localX = 0; localX < 16; localX++) {
                int index = LodChunkData.index(localX, localZ);
                int topY = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, localX, localZ) - 1;
                if (topY < minBuildHeight) {
                    continue;
                }
                if (topY >= maxBuildHeight) {
                    topY = maxBuildHeight - 1;
                }
                int worldX = baseX + localX;
                int worldZ = baseZ + localZ;
                MUTABLE_POS.set(worldX, topY, worldZ);
                BlockState state = chunk.getBlockState(MUTABLE_POS);
                int guard = 0;
                while (state.isAir() && topY > minBuildHeight && guard++ < 8) {
                    topY--;
                    MUTABLE_POS.set(worldX, topY, worldZ);
                    state = chunk.getBlockState(MUTABLE_POS);
                }
                if (state.isAir()) {
                    continue;
                }
                Material material = state.getMaterial();
                boolean liquid = material.isLiquid();
                boolean water = material == Material.WATER;
                float height = topY + (liquid ? 0.9F : 1.0F);
                int topColor;
                if (water) {
                    topColor = 0x3F76E4;
                } else if (material == Material.LAVA) {
                    topColor = 0xD45A12;
                } else {
                    topColor = LodBlockVisuals.colorFor(minecraft, state, level, MUTABLE_POS);
                }
                BlockState below = null;
                if (topY > minBuildHeight) {
                    MUTABLE_POS.set(worldX, topY - 1, worldZ);
                    below = chunk.getBlockState(MUTABLE_POS);
                }
                int sideColor = LodBlockVisuals.sideColorFor(state, below, topColor);
                short topVisual = liquid ? LodBlockVisuals.FLAT : LodBlockVisuals.idFor(state);
                short sideVisual = liquid ? LodBlockVisuals.FLAT : LodBlockVisuals.sideIdFor(state);
                data.height[index] = height;
                data.topColor[index] = topColor & 0xFFFFFF;
                data.sideColor[index] = sideColor & 0xFFFFFF;
                data.topVisual[index] = topVisual;
                data.sideVisual[index] = sideVisual;
                data.setWater(index, water);
            }
        }
        return data;
    }

    private static LodChunkData buildFromDiskResult(LodWorldCache.Result result) {
        LodChunkData data = new LodChunkData(result.chunkX, result.chunkZ);
        data.fromLoadedChunk = false;
        data.lastBuiltMs = System.currentTimeMillis();
        for (int localZ = 0; localZ < 16; localZ++) {
            for (int localX = 0; localX < 16; localX++) {
                int index = LodChunkData.index(localX, localZ);
                short topY = result.topY[index];
                int stateId = result.stateIds[index];
                if (topY == Short.MIN_VALUE || stateId < 0) {
                    continue;
                }
                BlockState state;
                try {
                    state = Block.stateById(stateId);
                } catch (Throwable throwable) {
                    state = null;
                }
                if (state == null || state.isAir()) {
                    continue;
                }
                Material material = state.getMaterial();
                boolean liquid = material.isLiquid();
                boolean water = material == Material.WATER;
                float height = topY + (liquid ? 0.9F : 1.0F);
                int topColor = LodBlockVisuals.offlineColor(state) & 0xFFFFFF;
                int sideColor;
                if (state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.SNOW) || state.is(Blocks.PODZOL) || state.is(Blocks.MYCELIUM)) {
                    sideColor = 0x866043;
                } else {
                    sideColor = topColor;
                }
                short topVisual = liquid ? LodBlockVisuals.FLAT : LodBlockVisuals.idFor(state);
                short sideVisual = liquid ? LodBlockVisuals.FLAT : LodBlockVisuals.sideIdFor(state);
                data.height[index] = height;
                data.topColor[index] = topColor;
                data.sideColor[index] = sideColor;
                data.topVisual[index] = topVisual;
                data.sideVisual[index] = sideVisual;
                data.setWater(index, water);
            }
        }
        return data;
    }

    private static void markDirtyForChunk(int chunkX, int chunkZ) {
        int regionX = chunkX >> 2;
        int regionZ = chunkZ >> 2;
        DIRTY_REGIONS.add(ChunkPos.asLong(regionX, regionZ));
        int localX = chunkX & 3;
        int localZ = chunkZ & 3;
        if (localX == 0) {
            DIRTY_REGIONS.add(ChunkPos.asLong(regionX - 1, regionZ));
            if (localZ == 0) {
                DIRTY_REGIONS.add(ChunkPos.asLong(regionX - 1, regionZ - 1));
            } else if (localZ == 3) {
                DIRTY_REGIONS.add(ChunkPos.asLong(regionX - 1, regionZ + 1));
            }
        } else if (localX == 3) {
            DIRTY_REGIONS.add(ChunkPos.asLong(regionX + 1, regionZ));
            if (localZ == 0) {
                DIRTY_REGIONS.add(ChunkPos.asLong(regionX + 1, regionZ - 1));
            } else if (localZ == 3) {
                DIRTY_REGIONS.add(ChunkPos.asLong(regionX + 1, regionZ + 1));
            }
        }
        if (localZ == 0) {
            DIRTY_REGIONS.add(ChunkPos.asLong(regionX, regionZ - 1));
        } else if (localZ == 3) {
            DIRTY_REGIONS.add(ChunkPos.asLong(regionX, regionZ + 1));
        }
        // Vùng lân cận có thể chưa tồn tại; xoá cờ rác để tập dirty không phình to.
        if (DIRTY_REGIONS.size() > 256) {
            DIRTY_REGIONS.retainAll(REGIONS.keySet());
        }
    }

    private static int regionChunkDistance(int regionX, int regionZ, int cameraChunkX, int cameraChunkZ) {
        int minX = regionX * LodRegion.REGION_CHUNKS;
        int maxX = minX + LodRegion.REGION_CHUNKS - 1;
        int minZ = regionZ * LodRegion.REGION_CHUNKS;
        int maxZ = minZ + LodRegion.REGION_CHUNKS - 1;
        int dx = cameraChunkX < minX ? minX - cameraChunkX : (cameraChunkX > maxX ? cameraChunkX - maxX : 0);
        int dz = cameraChunkZ < minZ ? minZ - cameraChunkZ : (cameraChunkZ > maxZ ? cameraChunkZ - maxZ : 0);
        return Math.max(dx, dz);
    }

    private static void prune(ClientLevel level, int cameraChunkX, int cameraChunkZ, int radius) {
        int keepRadius = radius + 4;
        Iterator<Map.Entry<Long, LodChunkData>> dataIterator = CHUNK_DATA.entrySet().iterator();
        while (dataIterator.hasNext()) {
            Map.Entry<Long, LodChunkData> entry = dataIterator.next();
            long key = entry.getKey();
            int chunkX = ChunkPos.getX(key);
            int chunkZ = ChunkPos.getZ(key);
            int distance = Math.max(Math.abs(chunkX - cameraChunkX), Math.abs(chunkZ - cameraChunkZ));
            if (distance > keepRadius) {
                dataIterator.remove();
            }
        }
        if (CHUNK_DATA.size() > MAX_CACHED_CHUNKS) {
            List<Map.Entry<Long, LodChunkData>> entries = new ArrayList<>(CHUNK_DATA.entrySet());
            entries.sort((a, b) -> Integer.compare(distanceOf(b.getKey(), cameraChunkX, cameraChunkZ), distanceOf(a.getKey(), cameraChunkX, cameraChunkZ)));
            int removeCount = Math.min(entries.size(), CHUNK_DATA.size() - PRUNE_TARGET_CHUNKS);
            for (int i = 0; i < removeCount; i++) {
                CHUNK_DATA.remove(entries.get(i).getKey());
            }
        }
        Iterator<Map.Entry<Long, LodRegion>> regionIterator = REGIONS.entrySet().iterator();
        while (regionIterator.hasNext()) {
            Map.Entry<Long, LodRegion> entry = regionIterator.next();
            LodRegion region = entry.getValue();
            if (regionChunkDistance(region.regionX, region.regionZ, cameraChunkX, cameraChunkZ) > radius + 2) {
                closeRegion(region);
                regionIterator.remove();
                DIRTY_REGIONS.remove(entry.getKey());
            }
        }
        if (DIRTY_REGIONS.size() > 256) {
            DIRTY_REGIONS.retainAll(REGIONS.keySet());
        }
    }

    private static int distanceOf(long key, int cameraChunkX, int cameraChunkZ) {
        int chunkX = ChunkPos.getX(key);
        int chunkZ = ChunkPos.getZ(key);
        return Math.max(Math.abs(chunkX - cameraChunkX), Math.abs(chunkZ - cameraChunkZ));
    }

    private static void closeRegion(LodRegion region) {
        if (region == null) {
            return;
        }
        if (RenderSystem.isOnRenderThread()) {
            region.close();
        } else {
            RenderSystem.recordRenderCall(region::close);
        }
    }
}
