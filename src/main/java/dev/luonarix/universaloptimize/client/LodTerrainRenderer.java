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
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * LoD (Level of Detail) renderer cho terrain ở xa theo phong cách Distant Horizons.
 *
 * <p>Trong bán kính render distance gốc của game, terrain được render đầy đủ như bình thường.
 * LoD bắt đầu ngay từ rìa render distance đó và kéo ra tới bán kính riêng
 * {@link OptimizeConfig#lodMaxChunkDistance} chunk. Các section chunk đầy đủ bị ẩn khỏi đường vẽ (vanilla qua
 * {@code LevelRendererMixin}, Sodium qua {@code SodiumRenderSectionManagerMixin}) và được thay bằng
 * mesh LoD theo dải độ phân giải:</p>
 * <ul>
 *   <li>Mỗi chunk có dữ liệu 16x16 cột: độ cao mặt trên, màu chủ đạo mặt trên/vách (đã gồm biome tint)
 *       và cờ chất lỏng. Không lưu hay lấy texture gốc của block.</li>
 *   <li>Dữ liệu chunk được gom thành mesh vùng 4x4 chunk, có mặt trên và vách đứng nối các ô lệch
 *       độ cao nên terrain liền mạch, không hở; vùng ranh giới lấy mẫu theo lưới vùng kế bên.</li>
 *   <li>Độ phân giải theo khoảng cách: dải gần 3/4 (12 ô/chunk), dải giữa 1/2 (8 ô/chunk), dải xa
 *       1/8 (2 ô/chunk).</li>
 *   <li>Mọi mặt chỉ tô màu chủ đạo phẳng bằng vertex color qua một texture trắng 1x1 dùng chung;
 *       mỗi vùng là một VBO tĩnh, được frustum cull theo AABB và vẽ bằng shader block có hoà sương
 *       mờ theo khoảng cách.</li>
 *   <li>Dữ liệu chunk đã dựng được giữ lại trong bộ nhớ khi chunk bị dỡ; ở thế giới đơn, luồng nền
 *       đọc thêm file vùng ({@code region/r.x.z.mca}) để hiển thị phần đã khám phá ngoài render
 *       distance của game.</li>
 * </ul>
 */
public final class LodTerrainRenderer {
    private static final int MAX_DISK_RESULTS_PER_TICK = 128;
    private static final long MAX_DISK_RESULT_NANOS = 5_000_000L;
    private static final int MAX_DISK_REQUESTS_PER_TICK = 512;
    private static final int MAX_LOADED_CHUNK_RADIUS = 32;

    private static final Map<Long, LodChunkData> CHUNK_DATA = new HashMap<>();
    private static final Map<Long, LodRegion> REGIONS = new HashMap<>();
    private static final Set<Long> DIRTY_REGIONS = new HashSet<>();
    private static final BlockPos.MutableBlockPos MUTABLE_POS = new BlockPos.MutableBlockPos();

    private static ClientLevel cachedLevel;
    private static ClientLevel activeLevel;
    private static LodWorldCache worldCache;
    private static Path worldCachePath;
    private static int worldCacheGeneration;
    private static long lastPruneMs;
    private static int lastFingerprint;
    private static Frustum frustum;
    private static volatile int activeCameraChunkX;
    private static volatile int activeCameraChunkZ;
    private static volatile int activeRenderDistanceChunks;
    private static int dirtyCameraChunkX = Integer.MIN_VALUE;
    private static int dirtyCameraChunkZ = Integer.MIN_VALUE;
    private static int dirtyRenderDistance = -1;
    private static int dirtyLodRadius = -1;

    // Con trỏ quét file vùng theo vòng gần -> xa để terrain gần hiện trước và không quét lại toàn bộ mỗi frame.
    private static int scanGeneration = -1;
    private static int scanCameraChunkX;
    private static int scanCameraChunkZ;
    private static int scanMinRing;
    private static int scanRing;
    private static int scanPos;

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
        if (!OptimizeConfig.enabled || !OptimizeConfig.lodEnabled || level == null) {
            return false;
        }
        return OptimizeConfig.lodOtherDimensions || level.dimension() == Level.OVERWORLD;
    }

    public static void setFrustum(Frustum newFrustum) {
        frustum = newFrustum;
    }

    /** Xoá toàn bộ VBO/dữ liệu LoD; gọi khi rời world, đổi chiều, tắt LoD hoặc reload resource. */
    public static void reset() {
        for (LodRegion region : REGIONS.values()) {
            closeRegion(region);
        }
        REGIONS.clear();
        DIRTY_REGIONS.clear();
        CHUNK_DATA.clear();
        closeWorldCache();
        cachedLevel = null;
        activeLevel = null;
        lastFingerprint = 0;
        lastPruneMs = 0L;
        frustum = null;
        activeCameraChunkX = 0;
        activeCameraChunkZ = 0;
        activeRenderDistanceChunks = 0;
        dirtyCameraChunkX = Integer.MIN_VALUE;
        dirtyCameraChunkZ = Integer.MIN_VALUE;
        dirtyRenderDistance = -1;
        dirtyLodRadius = -1;
        scanGeneration = -1;
        scanRing = 0;
        scanPos = 0;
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

    private static int actualRenderDistance(Minecraft minecraft) {
        if (minecraft == null || minecraft.options == null) {
            return 0;
        }
        return Math.max(2, minecraft.options.getEffectiveRenderDistance());
    }

    /**
     * Guard bắt buộc: không bao giờ ẩn section/chunk vanilla đã được tải hoặc còn nằm trong
     * render distance thực tế của game, kể cả khi vùng LoD đã dựng xong.
     */
    public static boolean shouldHideChunkColumn(int chunkX, int chunkZ, int cameraChunkX, int cameraChunkZ) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (!isActive(level)) {
            return false;
        }
        int renderDistance = actualRenderDistance(minecraft);
        if (Math.max(Math.abs(chunkX - cameraChunkX), Math.abs(chunkZ - cameraChunkZ)) <= renderDistance) {
            return false;
        }
        // Chunk đã tải nhưng nằm ngoài render distance thực tế vẫn không được vanilla vẽ
        // (client cache có thể rộng hơn render distance), nên LoD phải thay thế nó.
        // Chỉ ẩn khi dữ liệu LoD của chunk và vùng tương ứng đã dựng xong.
        if (!CHUNK_DATA.containsKey(ChunkPos.asLong(chunkX, chunkZ))) {
            return false;
        }
        long regionKey = ChunkPos.asLong(chunkX >> 2, chunkZ >> 2);
        LodRegion region = REGIONS.get(regionKey);
        return region != null && region.hasGeometry();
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

    static int chunkDistance(int chunkX, int chunkZ) {
        return Math.max(Math.abs(chunkX - activeCameraChunkX), Math.abs(chunkZ - activeCameraChunkZ));
    }

    /**
     * Guard khi dựng mesh LoD: bỏ qua mọi ô thuộc chunk đã tải hoặc trong render distance thực tế.
     */
    static boolean shouldRenderLodForChunk(int chunkX, int chunkZ) {
        if (activeLevel == null) {
            return false;
        }
        // Chỉ dựa vào khoảng cách tới render distance thực tế, không dựa vào việc chunk
        // còn trong cache tải của client (cache có thể rộng hơn phần vanilla thực sự vẽ).
        return Math.max(Math.abs(chunkX - activeCameraChunkX), Math.abs(chunkZ - activeCameraChunkZ))
            > activeRenderDistanceChunks;
    }

    private static boolean isRegionDataReady(
        int regionX,
        int regionZ,
        int cameraChunkX,
        int cameraChunkZ,
        int radius
    ) {
        LodWorldCache cache = worldCache;
        if (cache == null) {
            return true;
        }
        int baseX = regionX * LodRegion.REGION_CHUNKS;
        int baseZ = regionZ * LodRegion.REGION_CHUNKS;
        for (int dz = 0; dz < LodRegion.REGION_CHUNKS; dz++) {
            for (int dx = 0; dx < LodRegion.REGION_CHUNKS; dx++) {
                int chunkX = baseX + dx;
                int chunkZ = baseZ + dz;
                int distance = Math.max(Math.abs(chunkX - cameraChunkX), Math.abs(chunkZ - cameraChunkZ));
                if (distance <= activeRenderDistanceChunks || distance > radius) {
                    continue;
                }
                long key = ChunkPos.asLong(chunkX, chunkZ);
                if (!CHUNK_DATA.containsKey(key)) {
                    if (!cache.isAbsent(key)) {
                        return false;
                    }
                    // File vùng chưa có chunk này nhưng client vẫn đang giữ chunk đã tải:
                    // chờ bộ quét chunk đã tải dựng dữ liệu thay vì để hở ô.
                    ClientLevel level = activeLevel;
                    if (level != null && getLoadedChunk(level, chunkX, chunkZ) != null) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /**
     * Chỉ cập nhật cache dữ liệu/mesh LoD theo tick và có ngân sách; render() chỉ vẽ VBO đã dựng.
     * Khi rời world, đổi dimension hoặc tắt LoD, toàn bộ buffer được đóng và xoá.
     */
    public static void tick(Minecraft minecraft) {
        if (minecraft == null) {
            return;
        }
        ClientLevel level = minecraft.level;
        if (level == null || minecraft.player == null || minecraft.options == null) {
            if (cachedLevel != null || activeLevel != null || !REGIONS.isEmpty() || !CHUNK_DATA.isEmpty()
                || !DIRTY_REGIONS.isEmpty() || worldCache != null || frustum != null) {
                reset();
            }
            activeRadiusChunks = 0;
            pendingDiskRequests = 0;
            cachedDiskChunks = 0;
            return;
        }
        if (!isActive(level)) {
            if (cachedLevel != null || activeLevel != null || !REGIONS.isEmpty() || !CHUNK_DATA.isEmpty()
                || !DIRTY_REGIONS.isEmpty() || worldCache != null || frustum != null) {
                reset();
            }
            activeRadiusChunks = 0;
            pendingDiskRequests = 0;
            cachedDiskChunks = 0;
            return;
        }
        if (cachedLevel != level) {
            reset();
            cachedLevel = level;
            lastFingerprint = 0;
            lastPruneMs = 0L;
        }
        activeLevel = level;

        long nowMs = System.currentTimeMillis();
        Vec3 tickCameraPos = minecraft.gameRenderer != null
            ? minecraft.gameRenderer.getMainCamera().getPosition()
            : minecraft.player.position();
        int cameraChunkX = Mth.floor(tickCameraPos.x) >> 4;
        int cameraChunkZ = Mth.floor(tickCameraPos.z) >> 4;
        activeCameraChunkX = cameraChunkX;
        activeCameraChunkZ = cameraChunkZ;
        int renderDistance = actualRenderDistance(minecraft);
        activeRenderDistanceChunks = renderDistance;
        int radius = OptimizeConfig.sanitizeLodMaxChunkDistance(OptimizeConfig.lodMaxChunkDistance);
        activeRadiusChunks = radius;
        if (radius <= renderDistance) {
            pendingDiskRequests = 0;
            return;
        }

        int maxBuilds = Math.max(1, Math.min(16, OptimizeConfig.lodMaxBuildsPerFrame));
        int maxRegionBuilds = Math.max(1, Math.min(8, OptimizeConfig.lodMaxMeshBuildsPerTick));
        int refreshSeconds = Math.max(0, Math.min(60, OptimizeConfig.lodRefreshSeconds));
        long refreshMs = refreshSeconds * 1000L;

        updateWorldCache(level, minecraft);

        int nearBand = Math.max(1, Math.min(64, OptimizeConfig.lodNearBandChunks));
        int midBand = Math.max(1, Math.min(256, OptimizeConfig.lodMidBandChunks));
        boolean walls = OptimizeConfig.lodVerticalWalls;
        int fingerprint = nearBand;
        fingerprint = 31 * fingerprint + midBand;
        fingerprint = 31 * fingerprint + (walls ? 1 : 0);
        if (fingerprint != lastFingerprint) {
            lastFingerprint = fingerprint;
            DIRTY_REGIONS.addAll(REGIONS.keySet());
        }
        if (renderDistance != dirtyRenderDistance) {
            boolean hadRenderDistance = dirtyRenderDistance >= 0;
            dirtyRenderDistance = renderDistance;
            if (hadRenderDistance) {
                DIRTY_REGIONS.addAll(REGIONS.keySet());
                markCachedRegionsDirty(cameraChunkX, cameraChunkZ, radius);
            }
        }
        if (radius != dirtyLodRadius) {
            boolean hadLodRadius = dirtyLodRadius >= 0;
            dirtyLodRadius = radius;
            if (hadLodRadius) {
                DIRTY_REGIONS.addAll(REGIONS.keySet());
                markCachedRegionsDirty(cameraChunkX, cameraChunkZ, radius);
            }
        }
        if (cameraChunkX != dirtyCameraChunkX || cameraChunkZ != dirtyCameraChunkZ) {
            boolean hadCamera = dirtyCameraChunkX != Integer.MIN_VALUE;
            int oldCameraChunkX = dirtyCameraChunkX;
            int oldCameraChunkZ = dirtyCameraChunkZ;
            dirtyCameraChunkX = cameraChunkX;
            dirtyCameraChunkZ = cameraChunkZ;
            if (hadCamera) {
                markBoundaryChangedRegions(
                    oldCameraChunkX,
                    oldCameraChunkZ,
                    cameraChunkX,
                    cameraChunkZ,
                    renderDistance
                );
                for (LodRegion region : REGIONS.values()) {
                    int desiredSamples = LodRegion.samplesForRegion(
                        region.regionX,
                        region.regionZ,
                        cameraChunkX,
                        cameraChunkZ,
                        renderDistance,
                        nearBand,
                        midBand
                    );
                    if (region.samplesPerChunk != desiredSamples) {
                        DIRTY_REGIONS.add(ChunkPos.asLong(region.regionX, region.regionZ));
                    }
                }
            }
        }

        // 1. Dựng dữ liệu cột cho chunk đang tải, ưu tiên gần trước, giới hạn mỗi tick.
        int loadedScanRadius = Math.min(radius, MAX_LOADED_CHUNK_RADIUS);
        try {
            buildLoadedChunksNearFirst(
                level,
                minecraft,
                cameraChunkX,
                cameraChunkZ,
                renderDistance + 1,
                loadedScanRadius,
                maxBuilds,
                refreshMs,
                nowMs
            );
        } catch (Throwable throwable) {
            // Lỗi dữ liệu một chunk không được làm hỏng tick LoD.
        }

        // 2. Chuyển kết quả đọc từ file vùng sang dữ liệu cột (có ngân sách).
        int diskResults = 0;
        if (worldCache != null) {
            long resultStartNanos = System.nanoTime();
            while (diskResults < MAX_DISK_RESULTS_PER_TICK) {
                if (diskResults > 0 && System.nanoTime() - resultStartNanos >= MAX_DISK_RESULT_NANOS) {
                    break;
                }
                LodWorldCache.Result result = worldCache.pollResult();
                if (result == null) {
                    break;
                }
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

            // 3. Yêu cầu đọc nền các chunk ngoài render distance thực tế theo vòng gần -> xa.
            int minDiskRing = renderDistance + 1;
            if (scanGeneration != worldCacheGeneration
                || scanCameraChunkX != cameraChunkX
                || scanCameraChunkZ != cameraChunkZ
                || scanMinRing != minDiskRing) {
                scanGeneration = worldCacheGeneration;
                scanCameraChunkX = cameraChunkX;
                scanCameraChunkZ = cameraChunkZ;
                scanMinRing = minDiskRing;
                scanRing = minDiskRing;
                scanPos = 0;
            }
            int requestsThisTick = 0;
            while (scanRing <= radius && requestsThisTick < MAX_DISK_REQUESTS_PER_TICK) {
                int perimeter = scanRing == 0 ? 1 : 8 * scanRing;
                if (scanPos >= perimeter) {
                    scanRing++;
                    scanPos = 0;
                    continue;
                }
                int dx;
                int dz;
                if (scanRing == 0) {
                    dx = 0;
                    dz = 0;
                } else {
                    int r = scanRing;
                    int p = scanPos;
                    if (p < 2 * r) {
                        dx = -r + p;
                        dz = -r;
                    } else if (p < 4 * r) {
                        dx = r;
                        dz = -r + (p - 2 * r);
                    } else if (p < 6 * r) {
                        dx = r - (p - 4 * r);
                        dz = r;
                    } else {
                        dx = -r;
                        dz = r - (p - 6 * r);
                    }
                }
                int chunkX = cameraChunkX + dx;
                int chunkZ = cameraChunkZ + dz;
                if (CHUNK_DATA.containsKey(ChunkPos.asLong(chunkX, chunkZ))) {
                    scanPos++;
                    continue;
                }
                int requestResult = worldCache.request(chunkX, chunkZ, worldCacheGeneration);
                if (requestResult < 0) {
                    break;
                }
                scanPos++;
                if (requestResult > 0) {
                    requestsThisTick++;
                }
            }
            pendingDiskRequests = worldCache.queuedCount();
            cachedDiskChunks = worldCache.absentCount();
        } else {
            pendingDiskRequests = 0;
            cachedDiskChunks = 0;
        }

        // 4. Dựng/cập nhật các vùng đang dirty gần camera trước, giới hạn số mesh mỗi tick.
        int minBuildHeight = level.getMinBuildHeight();
        int regionsBuilt = 0;
        if (!DIRTY_REGIONS.isEmpty()) {
            List<Long> dirtyKeys = new ArrayList<>(DIRTY_REGIONS);
            dirtyKeys.sort(Comparator.comparingInt(key ->
                regionChunkDistance(ChunkPos.getX(key), ChunkPos.getZ(key), cameraChunkX, cameraChunkZ)
            ));
            int attempts = 0;
            int maxAttempts = Math.max(32, maxRegionBuilds * 16);
            for (long key : dirtyKeys) {
                if (regionsBuilt >= maxRegionBuilds || attempts >= maxAttempts) {
                    break;
                }
                int regionX = ChunkPos.getX(key);
                int regionZ = ChunkPos.getZ(key);
                if (regionChunkDistance(regionX, regionZ, cameraChunkX, cameraChunkZ) > radius + 2) {
                    continue;
                }
                attempts++;
                try {
                    if (tryBuildRegion(
                        regionX,
                        regionZ,
                        cameraChunkX,
                        cameraChunkZ,
                        renderDistance,
                        radius,
                        nearBand,
                        midBand,
                        walls,
                        minBuildHeight,
                        nowMs
                    )) {
                        regionsBuilt++;
                    }
                } catch (Throwable throwable) {
                    // Lỗi build/upload một vùng: giữ dirty để thử lại tick sau, không làm hỏng tick.
                    DIRTY_REGIONS.add(ChunkPos.asLong(regionX, regionZ));
                    regionsBuilt++;
                }
            }
        }

        if (lastPruneMs == 0L || nowMs - lastPruneMs > 5000L) {
            lastPruneMs = nowMs;
            prune(level, cameraChunkX, cameraChunkZ, radius);
        }
    }

    public static void render(PoseStack poseStack, Matrix4f projectionMatrix, Camera camera, float tickDelta) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (!isActive(level) || minecraft.player == null || minecraft.options == null) {
            lastRenderedChunks = 0;
            lastRenderedCells = 0;
            lastRenderedRegions = 0;
            lastRenderedQuads = 0;
            return;
        }
        if (cachedLevel != level) {
            reset();
            cachedLevel = level;
            activeLevel = level;
        }
        activeLevel = level;

        Vec3 cameraPos = camera.getPosition();
        double cameraX = cameraPos.x;
        double cameraY = cameraPos.y;
        double cameraZ = cameraPos.z;
        int cameraChunkX = Mth.floor(cameraX) >> 4;
        int cameraChunkZ = Mth.floor(cameraZ) >> 4;
        int renderDistance = actualRenderDistance(minecraft);
        int radius = activeRadiusChunks;
        if (radius <= 0) {
            lastRenderedChunks = 0;
            lastRenderedCells = 0;
            lastRenderedRegions = 0;
            lastRenderedQuads = 0;
            return;
        }
        int threshold = renderDistance;

        // Chỉ vẽ các VBO đã dựng sẵn từ tick(); tuyệt đối không dựng mesh trong render().
        int renderedRegions = 0;
        int renderedQuads = 0;
        ShaderInstance solidShader = GameRenderer.getRendertypeSolidShader();
        if (solidShader != null && !REGIONS.isEmpty()) {
            LightTexture lightTexture = minecraft.gameRenderer.lightTexture();
            float oldFogStart = RenderSystem.getShaderFogStart();
            float oldFogEnd = RenderSystem.getShaderFogEnd();
            boolean fogChanged = false;
            if (OptimizeConfig.lodFogBlend) {
                float nearBlocks = threshold * 16.0F;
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
            boolean lightLayerOn = false;
            try {
                if (solidShader.CHUNK_OFFSET != null) {
                    solidShader.CHUNK_OFFSET.set(0.0F, 0.0F, 0.0F);
                }
                RenderSystem.setShader(GameRenderer::getRendertypeSolidShader);
                RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
                RenderSystem.enableDepthTest();
                RenderSystem.depthMask(true);
                RenderSystem.disableBlend();
                RenderSystem.enableCull();
                LodBlockVisuals.bindFlatTexture();
                lightTexture.turnOnLightLayer();
                lightLayerOn = true;
                Matrix4f matrix = poseStack.last().pose();
                Frustum activeFrustum = frustum;
                for (LodRegion region : REGIONS.values()) {
                    if (!region.hasGeometry()) {
                        continue;
                    }
                    int regionMaxDist = regionMaxChunkDistance(region.regionX, region.regionZ, cameraChunkX, cameraChunkZ);
                    int regionMinDist = regionChunkDistance(region.regionX, region.regionZ, cameraChunkX, cameraChunkZ);
                    if (regionMaxDist <= threshold) {
                        continue;
                    }
                    // Vùng đang chờ dựng lại vẫn vẽ mesh cũ để không nhấp nháy/hở terrain
                    // khi xoay camera hoặc khi dữ liệu chunk được làm mới.
                    if (regionMinDist > radius) {
                        continue;
                    }
                    if (activeFrustum != null && !activeFrustum.isVisible(region.bounds)) {
                        continue;
                    }
                    region.draw(matrix, projectionMatrix, solidShader, cameraX, cameraY, cameraZ);
                    renderedRegions++;
                    renderedQuads += region.quadCount;
                }
            } catch (Throwable throwable) {
                // Lỗi vẽ LoD không được làm hỏng cả frame của game.
            } finally {
                if (lightLayerOn) {
                    try {
                        lightTexture.turnOffLightLayer();
                    } catch (Throwable throwable) {
                        // ignore
                    }
                }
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
    }

    private static void buildLoadedChunksNearFirst(
        ClientLevel level,
        Minecraft minecraft,
        int cameraChunkX,
        int cameraChunkZ,
        int minRing,
        int maxRing,
        int maxBuilds,
        long refreshMs,
        long nowMs
    ) {
        int builds = 0;
        for (int ring = minRing; ring <= maxRing && builds < maxBuilds; ring++) {
            int left = cameraChunkX - ring;
            int right = cameraChunkX + ring;
            int top = cameraChunkZ - ring;
            int bottom = cameraChunkZ + ring;
            for (int x = left; x <= right && builds < maxBuilds; x++) {
                if (tryBuildLoadedChunkAt(level, minecraft, x, top, refreshMs, nowMs)) {
                    builds++;
                }
            }
            for (int x = left; x <= right && builds < maxBuilds; x++) {
                if (tryBuildLoadedChunkAt(level, minecraft, x, bottom, refreshMs, nowMs)) {
                    builds++;
                }
            }
            for (int z = top + 1; z <= bottom - 1 && builds < maxBuilds; z++) {
                if (tryBuildLoadedChunkAt(level, minecraft, left, z, refreshMs, nowMs)) {
                    builds++;
                }
                if (builds < maxBuilds && tryBuildLoadedChunkAt(level, minecraft, right, z, refreshMs, nowMs)) {
                    builds++;
                }
            }
        }
    }

    private static boolean tryBuildLoadedChunkAt(
        ClientLevel level,
        Minecraft minecraft,
        int chunkX,
        int chunkZ,
        long refreshMs,
        long nowMs
    ) {
        long key = ChunkPos.asLong(chunkX, chunkZ);
        LodChunkData existing = CHUNK_DATA.get(key);
        int chunkDistance = Math.max(
            Math.abs(chunkX - activeCameraChunkX),
            Math.abs(chunkZ - activeCameraChunkZ)
        );
        boolean nearBand = chunkDistance <= activeRenderDistanceChunks + 2;
        if (existing != null && !existing.fromLoadedChunk && !nearBand) {
            // Ngoài dải sát render distance, dữ liệu đọc từ file vùng đủ dùng; tránh ghi đè
            // lặp lại cùng một chunk từ cache đã tải làm dirty mesh liên tục.
            return false;
        }
        boolean stale = existing == null || !existing.fromLoadedChunk
            || (refreshMs > 0L && nowMs - existing.lastBuiltMs >= refreshMs);
        if (!stale) {
            return false;
        }
        LevelChunk chunk = getLoadedChunk(level, chunkX, chunkZ);
        if (chunk == null) {
            return false;
        }
        LodChunkData built = buildFromLoadedChunk(level, minecraft, chunk, chunkX, chunkZ, nowMs);
        if (existing != null && existing.fromLoadedChunk && existing.sameContent(built)) {
            existing.lastBuiltMs = nowMs;
            return false;
        }
        CHUNK_DATA.put(key, built);
        markDirtyForChunk(chunkX, chunkZ);
        return true;
    }

    private static boolean tryBuildRegion(
        int regionX,
        int regionZ,
        int cameraChunkX,
        int cameraChunkZ,
        int renderDistance,
        int radius,
        int nearBand,
        int midBand,
        boolean walls,
        int minBuildHeight,
        long nowMs
    ) {
        if (regionChunkDistance(regionX, regionZ, cameraChunkX, cameraChunkZ) > radius) {
            return false;
        }
        long key = ChunkPos.asLong(regionX, regionZ);
        int samplesPerChunk = LodRegion.samplesForRegion(
            regionX,
            regionZ,
            cameraChunkX,
            cameraChunkZ,
            renderDistance,
            nearBand,
            midBand
        );
        int regionFingerprint = LodRegion.configFingerprint(
            samplesPerChunk,
            nearBand,
            midBand,
            radius,
            renderDistance,
            walls
        );
        int vanillaThreshold = activeRenderDistanceChunks;
        if (regionMaxChunkDistance(regionX, regionZ, cameraChunkX, cameraChunkZ) <= vanillaThreshold) {
            DIRTY_REGIONS.remove(key);
            LodRegion removed = REGIONS.remove(key);
            if (removed != null) {
                closeRegion(removed);
            }
            return false;
        }
        LodRegion existing = REGIONS.get(key);
        boolean dirty = DIRTY_REGIONS.contains(key);
        if (existing != null && !dirty && existing.builtFingerprint == regionFingerprint) {
            return false;
        }
        if (!isRegionDataReady(regionX, regionZ, cameraChunkX, cameraChunkZ, radius)) {
            DIRTY_REGIONS.add(key);
            return false;
        }
        LodRegion built = LodRegion.build(
            regionX,
            regionZ,
            samplesPerChunk,
            nearBand,
            midBand,
            radius,
            renderDistance,
            cameraChunkX,
            cameraChunkZ,
            CHUNK_DATA,
            walls,
            regionFingerprint,
            nowMs,
            minBuildHeight
        );
        REGIONS.put(key, built);
        DIRTY_REGIONS.remove(key);
        if (existing != null) {
            if (existing.samplesPerChunk != samplesPerChunk) {
                // Độ phân giải vùng đổi thì vách nối với 4 vùng kế bên cũng phải lấy mẫu lại.
                markRegionNeighborsDirty(regionX, regionZ);
            }
            closeRegion(existing);
        }
        if (built.hasGeometry()) {
            OptimizeStats.lodRegionsBuilt.increment();
        }
        return true;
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
            scanGeneration = -1;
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
        scanGeneration = -1;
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
                boolean water = material == Material.WATER;
                int topColor;
                if (water) {
                    topColor = 0x3F76E4;
                } else if (material == Material.LAVA) {
                    topColor = 0xD45A12;
                } else {
                    int tint = LodBlockVisuals.tintFor(minecraft, state, level, MUTABLE_POS);
                    topColor = tint != -1 ? tint : LodBlockVisuals.mapColor(state);
                }
                BlockState below = null;
                if (topY > minBuildHeight) {
                    MUTABLE_POS.set(worldX, topY - 1, worldZ);
                    below = chunk.getBlockState(MUTABLE_POS);
                }
                int sideColor = material.isLiquid()
                    ? (water ? LodBlockVisuals.darken(topColor, 0.82F) : topColor)
                    : LodBlockVisuals.sideColorFor(state, below, topColor);
                data.topY[index] = (short) topY;
                data.topColor[index] = topColor & 0xFFFFFF;
                data.sideColor[index] = sideColor & 0xFFFFFF;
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
                boolean water = material == Material.WATER;
                int topColor;
                if (water) {
                    topColor = 0x3F76E4;
                } else if (material == Material.LAVA) {
                    topColor = 0xD45A12;
                } else {
                    topColor = LodBlockVisuals.offlineColor(state) & 0xFFFFFF;
                }
                int sideColor;
                if (state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.SNOW) || state.is(Blocks.PODZOL) || state.is(Blocks.MYCELIUM)) {
                    sideColor = 0x866043;
                } else if (water) {
                    sideColor = LodBlockVisuals.darken(topColor, 0.82F);
                } else {
                    sideColor = topColor;
                }
                data.topY[index] = topY;
                data.topColor[index] = topColor;
                data.sideColor[index] = sideColor;
                data.setWater(index, water);
            }
        }
        return data;
    }

    /** Chỉ đánh dấu các vùng thực sự đổi trạng thái cắt theo render distance khi camera dịch chuyển. */
    private static void markBoundaryChangedRegions(
        int oldCameraChunkX,
        int oldCameraChunkZ,
        int newCameraChunkX,
        int newCameraChunkZ,
        int renderDistance
    ) {
        if (Math.abs(newCameraChunkX - oldCameraChunkX) > 4
            || Math.abs(newCameraChunkZ - oldCameraChunkZ) > 4) {
            DIRTY_REGIONS.addAll(REGIONS.keySet());
            return;
        }
        for (int ring = Math.max(1, renderDistance - 1); ring <= renderDistance + 1; ring++) {
            markBoundaryRingChanges(
                oldCameraChunkX,
                oldCameraChunkZ,
                newCameraChunkX,
                newCameraChunkZ,
                renderDistance,
                ring
            );
        }
    }

    private static void markBoundaryRingChanges(
        int oldCameraChunkX,
        int oldCameraChunkZ,
        int newCameraChunkX,
        int newCameraChunkZ,
        int renderDistance,
        int ring
    ) {
        if (ring <= 0) {
            return;
        }
        for (int dx = -ring; dx <= ring; dx++) {
            markChunkIfBoundaryChanged(newCameraChunkX + dx, newCameraChunkZ - ring, oldCameraChunkX, oldCameraChunkZ, newCameraChunkX, newCameraChunkZ, renderDistance);
            markChunkIfBoundaryChanged(newCameraChunkX + dx, newCameraChunkZ + ring, oldCameraChunkX, oldCameraChunkZ, newCameraChunkX, newCameraChunkZ, renderDistance);
        }
        for (int dz = -ring + 1; dz <= ring - 1; dz++) {
            markChunkIfBoundaryChanged(newCameraChunkX - ring, newCameraChunkZ + dz, oldCameraChunkX, oldCameraChunkZ, newCameraChunkX, newCameraChunkZ, renderDistance);
            markChunkIfBoundaryChanged(newCameraChunkX + ring, newCameraChunkZ + dz, oldCameraChunkX, oldCameraChunkZ, newCameraChunkX, newCameraChunkZ, renderDistance);
        }
    }

    private static void markChunkIfBoundaryChanged(
        int chunkX,
        int chunkZ,
        int oldCameraChunkX,
        int oldCameraChunkZ,
        int newCameraChunkX,
        int newCameraChunkZ,
        int renderDistance
    ) {
        int oldDistance = Math.max(Math.abs(chunkX - oldCameraChunkX), Math.abs(chunkZ - oldCameraChunkZ));
        int newDistance = Math.max(Math.abs(chunkX - newCameraChunkX), Math.abs(chunkZ - newCameraChunkZ));
        if ((oldDistance > renderDistance) == (newDistance > renderDistance)) {
            return;
        }
        DIRTY_REGIONS.add(ChunkPos.asLong(chunkX >> 2, chunkZ >> 2));
    }

    private static void markCachedRegionsDirty(int cameraChunkX, int cameraChunkZ, int radius) {
        for (long key : CHUNK_DATA.keySet()) {
            int chunkX = ChunkPos.getX(key);
            int chunkZ = ChunkPos.getZ(key);
            if (Math.max(Math.abs(chunkX - cameraChunkX), Math.abs(chunkZ - cameraChunkZ)) <= radius + 2) {
                DIRTY_REGIONS.add(ChunkPos.asLong(chunkX >> 2, chunkZ >> 2));
            }
        }
    }

    private static void markRegionNeighborsDirty(int regionX, int regionZ) {
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                long key = ChunkPos.asLong(regionX + dx, regionZ + dz);
                if (REGIONS.containsKey(key)) {
                    DIRTY_REGIONS.add(key);
                }
            }
        }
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
    }

    private static int regionMaxChunkDistance(int regionX, int regionZ, int cameraChunkX, int cameraChunkZ) {
        int minX = regionX * LodRegion.REGION_CHUNKS;
        int maxX = minX + LodRegion.REGION_CHUNKS - 1;
        int minZ = regionZ * LodRegion.REGION_CHUNKS;
        int maxZ = minZ + LodRegion.REGION_CHUNKS - 1;
        int dx = Math.max(Math.abs(cameraChunkX - minX), Math.abs(cameraChunkX - maxX));
        int dz = Math.max(Math.abs(cameraChunkZ - minZ), Math.abs(cameraChunkZ - maxZ));
        return Math.max(dx, dz);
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
        Iterator<Long> dirtyIterator = DIRTY_REGIONS.iterator();
        while (dirtyIterator.hasNext()) {
            long key = dirtyIterator.next();
            int regionX = ChunkPos.getX(key);
            int regionZ = ChunkPos.getZ(key);
            if (regionChunkDistance(regionX, regionZ, cameraChunkX, cameraChunkZ) > radius + 2) {
                dirtyIterator.remove();
            }
        }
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
