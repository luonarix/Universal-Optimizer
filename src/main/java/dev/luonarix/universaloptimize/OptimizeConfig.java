package dev.luonarix.universaloptimize;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Cấu hình runtime cho Universal Optimize.
 *
 * <p>Các trường static volatile được đọc trực tiếp trong mixin để tránh chi phí tra cứu
 * trên đường xử lý nóng. File cấu hình chỉ được đọc/ghi khi khởi động, reload, đổi preset
 * hoặc đổi giá trị.</p>
 */
public final class OptimizeConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger("UniversalOptimize");
    private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("universaloptimize.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    // --- Server / memory ---
    /** Công tắc tổng. Tắt sẽ đưa mọi hành vi về đúng vanilla. */
    public static volatile boolean enabled = true;
    /** Hiển thị overlay trạng thái Universal Optimize ở góc dưới bên trái khi mở màn hình F3. */
    public static volatile boolean f3Overlay = true;
    /** Fast-path cho các BlockEntity ticker chắc chắn không làm gì (campfire rỗng, bell rảnh, hopper bị tắt). */
    public static volatile boolean idleBlockEntityFastPaths = true;
    /** Giảm cấp phát tạm trong HopperBlockEntity (bỏ stream, dùng BlockPos.Mutable). */
    public static volatile boolean hopperAllocationOptimizations = true;
    /** Fast-path cho lò nung/lò nướng/lò hun khói đang nguội, trống nguyên liệu/nhiên liệu hoặc đầu ra đầy. */
    public static volatile boolean furnaceIdleFastPaths = true;
    /** Fast-path cho quầy pha chế không brewing, không fuel và không có thay đổi bình. */
    public static volatile boolean brewingStandIdleFastPaths = true;
    /** Giảm tần suất kiểm tra va chạm vật lý cho ItemEntity/ExperienceOrb đang nằm yên. */
    public static volatile boolean idleEntityThrottle = true;
    /** Chu kỳ (tick) chạy kiểm tra va chạm đầy đủ cho entity đang nằm yên (2-20). */
    public static volatile int idleEntityThrottleInterval = 4;
    /** Bỏ các ClientboundBlockEntityDataPacket có tag rỗng (client vốn không làm gì với chúng). */
    public static volatile boolean dropEmptyBlockEntityPackets = true;
    /** Bỏ gói dữ liệu BlockEntity trùng khớp hoàn toàn (cùng vị trí, loại, NBT) trong cùng tick. */
    public static volatile boolean deduplicateBlockEntityPackets = true;

    // --- Client rendering ---
    /** Bật/tắt culling entity, nameplate, shadow, particle và BER phía client. */
    public static volatile boolean entityCulling = true;
    /** Khoảng cách render tối đa cho ItemEntity đang rơi (0 = tắt culling riêng). */
    public static volatile int itemEntityRenderDistance = 48;
    /** Khoảng cách render tối đa cho ExperienceOrb (0 = tắt culling riêng). */
    public static volatile int experienceOrbRenderDistance = 32;
    /** Khoảng cách render tối đa cho ArmorStand/Painting/ItemFrame (0 = tắt culling riêng). */
    public static volatile int decorationEntityRenderDistance = 48;
    /** Khoảng cách render tối đa cho mob/động vật thường; Boss và người chơi luôn được giữ (0 = tắt). */
    public static volatile int mobEntityRenderDistance = 80;
    /** Bỏ render bóng đổ khi xa hơn khoảng này (0 = tắt). */
    public static volatile int shadowRenderDistance = 24;
    /** Bỏ render bóng đổ khi độ sáng nơi entity đứng thấp hơn ngưỡng này (0 = tắt). */
    public static volatile int shadowMinLight = 4;
    /** Khoảng cách tối đa để vẽ nameplate/nhãn tên (0 = tắt). */
    public static volatile int nameplateRenderDistance = 32;
    /** Bật/tắt culling và giới hạn particle phía client. */
    public static volatile boolean particleOptimization = true;
    /** Bỏ particle sinh ra xa hơn khoảng này so với camera (0 = tắt). */
    public static volatile int particleCullDistance = 32;
    /** Số particle tối đa được sinh mỗi tick (0 = không giới hạn). */
    public static volatile int maxParticlesPerTick = 200;
    /**
     * Khoảng cách render tối đa cho BlockEntityRenderer (0 = tắt culling).
     * Beacon và End Gateway luôn được miễn trừ.
     */
    public static volatile int blockEntityRenderDistance = 64;
    /** Khoảng cách render riêng, chặt hơn, cho nhóm BER phụ (rương, sign, banner, bed, campfire...). 0 = tắt. */
    public static volatile int secondaryBlockEntityRenderDistance = 48;
    /** Bỏ vẽ chữ trên Sign khi xa hơn khoảng này, vẫn vẽ khung gỗ (0 = tắt). */
    public static volatile int signTextRenderDistance = 24;
    /** Bỏ hiệu ứng enchantment glint trên item rơi/giáp ở xa (0 = tắt). */
    public static volatile int enchantmentGlintDistance = 24;
    /** Giảm bán kính quét cột mưa/tuyết của LevelRenderer.renderSnowAndRain. */
    public static volatile boolean fastWeather = false;
    /** Bán kính quét mưa/tuyết khi fastWeather bật (1-10). */
    public static volatile int fastWeatherRadius = 3;

    // --- LoD renderer (multi-level terrain mesh, Distant Horizons style) ---
    /** Công tắc bật/tắt LoD độc lập, không phụ thuộc công tắc tổng hay tối ưu khác. */
    public static volatile boolean lodEnabled = true;
    /** Trường cũ giữ lại để tương thích cấu hình cũ; luôn đồng bộ với {@link #lodEnabled}. */
    public static volatile boolean lodRenderer = true;
    /** Trường cũ giữ lại để tương thích cấu hình; LoD luôn bắt đầu từ rìa render distance gốc. */
    public static volatile int lodStartChunkDistance = 5;
    /** Bán kính chunk riêng cho LoD, độc lập với render distance gốc của game (2-128). */
    public static volatile int lodMaxChunkDistance = 24;
    /** Kích thước ô LoD gần nhất tính bằng block (1, 2 hoặc 4). */
    public static volatile int lodNearCellSize = 2;
    /** Tự động thô hoá ô LoD theo khoảng cách (2 -> 4 -> 8 -> 16 block). */
    public static volatile boolean lodAdaptiveDetail = true;
    /** Số chunk mỗi dải khoảng cách trước khi tăng gấp đôi kích thước ô LoD (2-16). */
    public static volatile int lodLevelWidthChunks = 4;
    /** Kích thước ô LoD thô nhất tính bằng block (4, 8 hoặc 16). */
    public static volatile int lodMaxCellSize = 16;
    /** Vẽ vách đứng nối các ô LoD lệch độ cao để terrain liền mạch, không hở. */
    public static volatile boolean lodVerticalWalls = true;
    /** Dùng texture block từ atlas cho mặt trên/vách LoD (tắt để chỉ dùng màu phẳng, nhẹ hơn). */
    public static volatile boolean lodBlockTextures = true;
    /** Hoà LoD vào màu sương mờ theo khoảng cách thay vì cắt ngang đường chân trời. */
    public static volatile boolean lodFogBlend = true;
    /** Đọc dữ liệu chunk đã khám phá từ file vùng (region) của thế giới đơn để mở rộng LoD ngoài render distance. */
    public static volatile boolean lodLoadWorldCache = true;
    /** Số luồng nền đọc file vùng cho LoD (1-8); 0 = tự động (nửa số core, giới hạn 1-4). */
    public static volatile int lodWorkerThreads = 0;
    /** Chu kỳ làm mới dữ liệu LoD của chunk đang tải (giây); 0 = chỉ dựng một lần khi vào vùng. */
    public static volatile int lodRefreshSeconds = 8;
    /** Số lượt dựng dữ liệu cột LoD tối đa mỗi tick (1-16). */
    public static volatile int lodMaxBuildsPerFrame = 4;
    /** Số mesh vùng LoD tối đa được dựng mỗi tick (1-8). */
    public static volatile int lodMaxMeshBuildsPerTick = 2;
    /** Cho phép LoD chạy cả ở Nether/End (mặc định chỉ Overworld). */
    public static volatile boolean lodOtherDimensions = false;

    // --- Fast FPS stabilizer ---
    /** Tự động siết culling/LoD khi FPS tụt dưới mục tiêu và hồi phục khi rảnh. */
    public static volatile boolean fpsStabilizer = true;
    /** Mục tiêu FPS tối thiểu cho bộ ổn định (20-240). */
    public static volatile int fpsStabilizerTarget = 55;
    /** Tỉ lệ khoảng cách culling tối thiểu (%) khi FPS thấp (20-100). */
    public static volatile int fpsStabilizerMinScale = 50;
    /** Thời gian FPS dư ổn định trước khi nới lại culling (ms, 500-10000). */
    public static volatile int fpsStabilizerRecoveryMs = 2500;
    /** Trường cũ giữ tương thích; LoD luôn bắt đầu từ rìa render distance gốc. */
    @Deprecated
    public static volatile boolean fpsStabilizerAdjustLod = true;

    // --- Runtime (không ghi vào file cấu hình) ---
    /** Hệ số khoảng cách culling động do FpsStabilizer điều khiển (1.0 = bình thường). */
    public static volatile float runtimeDistanceScale = 1.0F;
    /** Số chunk LoD bị đẩy vào gần thêm do FpsStabilizer. */
    public static volatile int runtimeLodStartOffset = 0;

    private OptimizeConfig() {
    }

    /** Khoảng cách culling sau khi áp dụng hệ số ổn định FPS. */
    public static int effectiveDistance(int configured) {
        if (configured <= 0) {
            return 0;
        }
        float scale = runtimeDistanceScale;
        if (scale >= 0.999F) {
            return configured;
        }
        int scaled = Math.round(configured * Math.max(0.1F, scale));
        return Math.max(1, Math.min(configured, scaled));
    }

    /** Trường cũ: LoD luôn bắt đầu tại rìa render distance thực tế của game. */
    @Deprecated
    public static int effectiveLodStartChunks() {
        return clamp(lodStartChunkDistance, 2, 32);
    }

    public static void load() {
        Data data = new Data();
        if (Files.isRegularFile(CONFIG_PATH)) {
            try (Reader reader = Files.newBufferedReader(CONFIG_PATH, StandardCharsets.UTF_8)) {
                Data parsed = GSON.fromJson(reader, Data.class);
                if (parsed != null) {
                    data = parsed;
                }
            } catch (IOException | JsonParseException exception) {
                LOGGER.warn("Không đọc được cấu hình {}, dùng giá trị mặc định", CONFIG_PATH, exception);
            }
        }
        apply(data);
        save();
    }

    public static void save() {
        Data data = new Data();
        data.enabled = enabled;
        data.f3Overlay = f3Overlay;
        data.idleBlockEntityFastPaths = idleBlockEntityFastPaths;
        data.hopperAllocationOptimizations = hopperAllocationOptimizations;
        data.furnaceIdleFastPaths = furnaceIdleFastPaths;
        data.brewingStandIdleFastPaths = brewingStandIdleFastPaths;
        data.idleEntityThrottle = idleEntityThrottle;
        data.idleEntityThrottleInterval = idleEntityThrottleInterval;
        data.dropEmptyBlockEntityPackets = dropEmptyBlockEntityPackets;
        data.deduplicateBlockEntityPackets = deduplicateBlockEntityPackets;
        data.entityCulling = entityCulling;
        data.itemEntityRenderDistance = itemEntityRenderDistance;
        data.experienceOrbRenderDistance = experienceOrbRenderDistance;
        data.decorationEntityRenderDistance = decorationEntityRenderDistance;
        data.mobEntityRenderDistance = mobEntityRenderDistance;
        data.shadowRenderDistance = shadowRenderDistance;
        data.shadowMinLight = shadowMinLight;
        data.nameplateRenderDistance = nameplateRenderDistance;
        data.particleOptimization = particleOptimization;
        data.particleCullDistance = particleCullDistance;
        data.maxParticlesPerTick = maxParticlesPerTick;
        data.blockEntityRenderDistance = blockEntityRenderDistance;
        data.secondaryBlockEntityRenderDistance = secondaryBlockEntityRenderDistance;
        data.signTextRenderDistance = signTextRenderDistance;
        data.enchantmentGlintDistance = enchantmentGlintDistance;
        data.fastWeather = fastWeather;
        data.fastWeatherRadius = fastWeatherRadius;
        data.lodEnabled = lodEnabled;
        data.lodRenderer = lodEnabled;
        data.lodStartChunkDistance = lodStartChunkDistance;
        data.lodMaxChunkDistance = lodMaxChunkDistance;
        data.lodNearCellSize = lodNearCellSize;
        data.lodAdaptiveDetail = lodAdaptiveDetail;
        data.lodLevelWidthChunks = lodLevelWidthChunks;
        data.lodMaxCellSize = lodMaxCellSize;
        data.lodVerticalWalls = lodVerticalWalls;
        data.lodBlockTextures = lodBlockTextures;
        data.lodFogBlend = lodFogBlend;
        data.lodLoadWorldCache = lodLoadWorldCache;
        data.lodWorkerThreads = lodWorkerThreads;
        data.lodRefreshSeconds = lodRefreshSeconds;
        data.lodMaxBuildsPerFrame = lodMaxBuildsPerFrame;
        data.lodOtherDimensions = lodOtherDimensions;
        data.fpsStabilizer = fpsStabilizer;
        data.fpsStabilizerTarget = fpsStabilizerTarget;
        data.fpsStabilizerMinScale = fpsStabilizerMinScale;
        data.fpsStabilizerRecoveryMs = fpsStabilizerRecoveryMs;
        data.fpsStabilizerAdjustLod = fpsStabilizerAdjustLod;

        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            try (Writer writer = Files.newBufferedWriter(CONFIG_PATH, StandardCharsets.UTF_8)) {
                GSON.toJson(data, writer);
            }
        } catch (IOException exception) {
            LOGGER.warn("Không ghi được cấu hình {}", CONFIG_PATH, exception);
        }
    }

    public static void resetDefaults() {
        apply(new Data());
        save();
    }

    /** Áp dụng preset balanced/aggressive/ultra. Trả về false nếu tên preset không hợp lệ. */
    public static boolean applyPreset(String name) {
        String preset = name.toLowerCase(Locale.ROOT);
        switch (preset) {
            case "balanced" -> applyBalanced();
            case "aggressive" -> applyAggressive();
            case "ultra" -> applyUltra();
            default -> {
                return false;
            }
        }
        save();
        return true;
    }

    public static String[] presets() {
        return new String[] {"balanced", "aggressive", "ultra"};
    }

    private static void applyBalanced() {
        enabled = true;
        f3Overlay = true;
        idleBlockEntityFastPaths = true;
        hopperAllocationOptimizations = true;
        furnaceIdleFastPaths = true;
        brewingStandIdleFastPaths = true;
        idleEntityThrottle = true;
        idleEntityThrottleInterval = 4;
        dropEmptyBlockEntityPackets = true;
        deduplicateBlockEntityPackets = true;
        entityCulling = true;
        itemEntityRenderDistance = 48;
        experienceOrbRenderDistance = 32;
        decorationEntityRenderDistance = 48;
        mobEntityRenderDistance = 80;
        shadowRenderDistance = 24;
        shadowMinLight = 4;
        nameplateRenderDistance = 32;
        particleOptimization = true;
        particleCullDistance = 32;
        maxParticlesPerTick = 200;
        blockEntityRenderDistance = 64;
        secondaryBlockEntityRenderDistance = 48;
        signTextRenderDistance = 24;
        enchantmentGlintDistance = 24;
        fastWeather = false;
        fastWeatherRadius = 3;
        lodEnabled = true;
        lodRenderer = true;
        lodStartChunkDistance = 5;
        lodMaxChunkDistance = 24;
        lodNearCellSize = 2;
        lodAdaptiveDetail = true;
        lodLevelWidthChunks = 4;
        lodMaxCellSize = 16;
        lodVerticalWalls = true;
        lodBlockTextures = true;
        lodFogBlend = true;
        lodLoadWorldCache = true;
        lodWorkerThreads = 0;
        lodRefreshSeconds = 8;
        lodMaxBuildsPerFrame = 4;
        lodMaxMeshBuildsPerTick = 2;
        lodOtherDimensions = false;
        fpsStabilizer = true;
        fpsStabilizerTarget = 55;
        fpsStabilizerMinScale = 50;
        fpsStabilizerRecoveryMs = 2500;
        fpsStabilizerAdjustLod = true;
    }

    private static void applyAggressive() {
        applyBalanced();
        lodStartChunkDistance = 4;
        lodMaxChunkDistance = 16;
        lodNearCellSize = 4;
        lodLevelWidthChunks = 3;
        lodBlockTextures = true;
        lodMaxBuildsPerFrame = 3;
        lodMaxMeshBuildsPerTick = 2;
        lodRefreshSeconds = 10;
        fpsStabilizerTarget = 50;
        fpsStabilizerMinScale = 45;
        fpsStabilizerRecoveryMs = 2500;
        itemEntityRenderDistance = 32;
        experienceOrbRenderDistance = 24;
        decorationEntityRenderDistance = 48;
        mobEntityRenderDistance = 64;
        shadowRenderDistance = 16;
        shadowMinLight = 6;
        nameplateRenderDistance = 24;
        particleCullDistance = 24;
        maxParticlesPerTick = 150;
        blockEntityRenderDistance = 48;
        secondaryBlockEntityRenderDistance = 32;
        signTextRenderDistance = 16;
        enchantmentGlintDistance = 24;
        fastWeather = true;
        fastWeatherRadius = 2;
        idleEntityThrottleInterval = 5;
    }

    private static void applyUltra() {
        applyAggressive();
        itemEntityRenderDistance = 24;
        experienceOrbRenderDistance = 16;
        decorationEntityRenderDistance = 32;
        mobEntityRenderDistance = 48;
        shadowRenderDistance = 12;
        shadowMinLight = 8;
        nameplateRenderDistance = 16;
        particleCullDistance = 16;
        maxParticlesPerTick = 120;
        blockEntityRenderDistance = 32;
        secondaryBlockEntityRenderDistance = 24;
        signTextRenderDistance = 12;
        enchantmentGlintDistance = 16;
        fastWeatherRadius = 1;
        idleEntityThrottleInterval = 5;
        lodStartChunkDistance = 3;
        lodMaxChunkDistance = 12;
        lodNearCellSize = 4;
        lodLevelWidthChunks = 3;
        lodMaxCellSize = 16;
        lodBlockTextures = true;
        lodMaxBuildsPerFrame = 2;
        lodMaxMeshBuildsPerTick = 1;
        lodRefreshSeconds = 12;
        fpsStabilizerTarget = 45;
        fpsStabilizerMinScale = 30;
        fpsStabilizerRecoveryMs = 2000;
    }

    public static String statusText() {
        return "enabled=" + enabled
            + ", f3Overlay=" + f3Overlay
            + ", idleBlockEntityFastPaths=" + idleBlockEntityFastPaths
            + ", hopperAllocationOptimizations=" + hopperAllocationOptimizations
            + ", furnaceIdleFastPaths=" + furnaceIdleFastPaths
            + ", brewingStandIdleFastPaths=" + brewingStandIdleFastPaths
            + ", idleEntityThrottle=" + idleEntityThrottle
            + ", idleEntityThrottleInterval=" + idleEntityThrottleInterval
            + ", dropEmptyBlockEntityPackets=" + dropEmptyBlockEntityPackets
            + ", deduplicateBlockEntityPackets=" + deduplicateBlockEntityPackets
            + ", entityCulling=" + entityCulling
            + ", itemEntityRenderDistance=" + itemEntityRenderDistance
            + ", experienceOrbRenderDistance=" + experienceOrbRenderDistance
            + ", decorationEntityRenderDistance=" + decorationEntityRenderDistance
            + ", mobEntityRenderDistance=" + mobEntityRenderDistance
            + ", shadowRenderDistance=" + shadowRenderDistance
            + ", shadowMinLight=" + shadowMinLight
            + ", nameplateRenderDistance=" + nameplateRenderDistance
            + ", particleOptimization=" + particleOptimization
            + ", particleCullDistance=" + particleCullDistance
            + ", maxParticlesPerTick=" + maxParticlesPerTick
            + ", blockEntityRenderDistance=" + blockEntityRenderDistance
            + ", secondaryBlockEntityRenderDistance=" + secondaryBlockEntityRenderDistance
            + ", signTextRenderDistance=" + signTextRenderDistance
            + ", enchantmentGlintDistance=" + enchantmentGlintDistance
            + ", fastWeather=" + fastWeather
            + ", fastWeatherRadius=" + fastWeatherRadius
            + ", lodEnabled=" + lodEnabled
            + ", lodStartChunkDistance=" + lodStartChunkDistance
            + ", lodMaxChunkDistance=" + lodMaxChunkDistance
            + ", lodNearCellSize=" + lodNearCellSize
            + ", lodAdaptiveDetail=" + lodAdaptiveDetail
            + ", lodLevelWidthChunks=" + lodLevelWidthChunks
            + ", lodMaxCellSize=" + lodMaxCellSize
            + ", lodVerticalWalls=" + lodVerticalWalls
            + ", lodBlockTextures=" + lodBlockTextures
            + ", lodFogBlend=" + lodFogBlend
            + ", lodLoadWorldCache=" + lodLoadWorldCache
            + ", lodWorkerThreads=" + lodWorkerThreads
            + ", lodRefreshSeconds=" + lodRefreshSeconds
            + ", lodMaxBuildsPerFrame=" + lodMaxBuildsPerFrame
            + ", lodMaxMeshBuildsPerTick=" + lodMaxMeshBuildsPerTick
            + ", lodOtherDimensions=" + lodOtherDimensions
            + ", fpsStabilizer=" + fpsStabilizer
            + ", fpsStabilizerTarget=" + fpsStabilizerTarget
            + ", fpsStabilizerMinScale=" + fpsStabilizerMinScale
            + ", fpsStabilizerRecoveryMs=" + fpsStabilizerRecoveryMs
            + ", fpsStabilizerAdjustLod=" + fpsStabilizerAdjustLod;
    }

    public static String[] keys() {
        return new String[] {
            "enabled",
            "f3Overlay",
            "idleBlockEntityFastPaths",
            "hopperAllocationOptimizations",
            "furnaceIdleFastPaths",
            "brewingStandIdleFastPaths",
            "idleEntityThrottle",
            "idleEntityThrottleInterval",
            "dropEmptyBlockEntityPackets",
            "deduplicateBlockEntityPackets",
            "entityCulling",
            "itemEntityRenderDistance",
            "experienceOrbRenderDistance",
            "decorationEntityRenderDistance",
            "mobEntityRenderDistance",
            "shadowRenderDistance",
            "shadowMinLight",
            "nameplateRenderDistance",
            "particleOptimization",
            "particleCullDistance",
            "maxParticlesPerTick",
            "blockEntityRenderDistance",
            "secondaryBlockEntityRenderDistance",
            "signTextRenderDistance",
            "enchantmentGlintDistance",
            "fastWeather",
            "fastWeatherRadius",
            "lodEnabled",
            "lodStartChunkDistance",
            "lodMaxChunkDistance",
            "lodNearCellSize",
            "lodAdaptiveDetail",
            "lodLevelWidthChunks",
            "lodMaxCellSize",
            "lodVerticalWalls",
            "lodBlockTextures",
            "lodFogBlend",
            "lodLoadWorldCache",
            "lodWorkerThreads",
            "lodRefreshSeconds",
            "lodMaxBuildsPerFrame",
            "lodMaxMeshBuildsPerTick",
            "lodOtherDimensions",
            "fpsStabilizer",
            "fpsStabilizerTarget",
            "fpsStabilizerMinScale",
            "fpsStabilizerRecoveryMs",
            "fpsStabilizerAdjustLod"
        };
    }

    /**
     * Đổi một khoá cấu hình từ chuỗi. Trả về true nếu khoá hợp lệ và giá trị đã được áp dụng.
     */
    public static boolean set(String key, String rawValue) {
        String value = rawValue.trim();
        boolean recognized = true;
        try {
            switch (key) {
                case "enabled" -> enabled = parseBoolean(value);
                case "f3Overlay" -> f3Overlay = parseBoolean(value);
                case "idleBlockEntityFastPaths" -> idleBlockEntityFastPaths = parseBoolean(value);
                case "hopperAllocationOptimizations" -> hopperAllocationOptimizations = parseBoolean(value);
                case "furnaceIdleFastPaths" -> furnaceIdleFastPaths = parseBoolean(value);
                case "brewingStandIdleFastPaths" -> brewingStandIdleFastPaths = parseBoolean(value);
                case "idleEntityThrottle" -> idleEntityThrottle = parseBoolean(value);
                case "idleEntityThrottleInterval" -> idleEntityThrottleInterval = clamp(Integer.parseInt(value), 2, 20);
                case "dropEmptyBlockEntityPackets" -> dropEmptyBlockEntityPackets = parseBoolean(value);
                case "deduplicateBlockEntityPackets" -> deduplicateBlockEntityPackets = parseBoolean(value);
                case "entityCulling" -> entityCulling = parseBoolean(value);
                case "itemEntityRenderDistance" -> itemEntityRenderDistance = clamp(Integer.parseInt(value), 0, 512);
                case "experienceOrbRenderDistance" -> experienceOrbRenderDistance = clamp(Integer.parseInt(value), 0, 512);
                case "decorationEntityRenderDistance" -> decorationEntityRenderDistance = clamp(Integer.parseInt(value), 0, 512);
                case "mobEntityRenderDistance" -> mobEntityRenderDistance = clamp(Integer.parseInt(value), 0, 512);
                case "shadowRenderDistance" -> shadowRenderDistance = clamp(Integer.parseInt(value), 0, 512);
                case "shadowMinLight" -> shadowMinLight = clamp(Integer.parseInt(value), 0, 15);
                case "nameplateRenderDistance" -> nameplateRenderDistance = clamp(Integer.parseInt(value), 0, 512);
                case "particleOptimization" -> particleOptimization = parseBoolean(value);
                case "particleCullDistance" -> particleCullDistance = clamp(Integer.parseInt(value), 0, 512);
                case "maxParticlesPerTick" -> maxParticlesPerTick = clamp(Integer.parseInt(value), 0, 5000);
                case "blockEntityRenderDistance" -> blockEntityRenderDistance = clamp(Integer.parseInt(value), 0, 512);
                case "secondaryBlockEntityRenderDistance" -> secondaryBlockEntityRenderDistance = clamp(Integer.parseInt(value), 0, 512);
                case "signTextRenderDistance" -> signTextRenderDistance = clamp(Integer.parseInt(value), 0, 512);
                case "enchantmentGlintDistance" -> enchantmentGlintDistance = clamp(Integer.parseInt(value), 0, 512);
                case "fastWeather" -> fastWeather = parseBoolean(value);
                case "fastWeatherRadius" -> fastWeatherRadius = clamp(Integer.parseInt(value), 1, 10);
                case "lodEnabled", "lodRenderer" -> {
                    boolean flag = parseBoolean(value);
                    lodEnabled = flag;
                    lodRenderer = flag;
                }
                case "lodStartChunkDistance" -> lodStartChunkDistance = clamp(Integer.parseInt(value), 2, 32);
                case "lodMaxChunkDistance" -> lodMaxChunkDistance = Integer.parseInt(value) <= 0
                    ? 24
                    : clamp(Integer.parseInt(value), 2, 128);
                case "lodNearCellSize" -> lodNearCellSize = sanitizeNearCellSize(Integer.parseInt(value));
                case "lodAdaptiveDetail" -> lodAdaptiveDetail = parseBoolean(value);
                case "lodLevelWidthChunks" -> lodLevelWidthChunks = clamp(Integer.parseInt(value), 2, 16);
                case "lodMaxCellSize" -> lodMaxCellSize = sanitizeMaxCellSize(Integer.parseInt(value));
                case "lodVerticalWalls" -> lodVerticalWalls = parseBoolean(value);
                case "lodBlockTextures" -> lodBlockTextures = parseBoolean(value);
                case "lodFogBlend" -> lodFogBlend = parseBoolean(value);
                case "lodLoadWorldCache" -> lodLoadWorldCache = parseBoolean(value);
                case "lodWorkerThreads" -> lodWorkerThreads = clamp(Integer.parseInt(value), 0, 8);
                case "lodRefreshSeconds" -> lodRefreshSeconds = clamp(Integer.parseInt(value), 0, 60);
                case "lodMaxBuildsPerFrame" -> lodMaxBuildsPerFrame = clamp(Integer.parseInt(value), 1, 16);
                case "lodMaxMeshBuildsPerTick" -> lodMaxMeshBuildsPerTick = clamp(Integer.parseInt(value), 1, 8);
                case "lodOtherDimensions" -> lodOtherDimensions = parseBoolean(value);
                case "fpsStabilizer" -> fpsStabilizer = parseBoolean(value);
                case "fpsStabilizerTarget" -> fpsStabilizerTarget = clamp(Integer.parseInt(value), 20, 240);
                case "fpsStabilizerMinScale" -> fpsStabilizerMinScale = clamp(Integer.parseInt(value), 20, 100);
                case "fpsStabilizerRecoveryMs" -> fpsStabilizerRecoveryMs = clamp(Integer.parseInt(value), 500, 10000);
                case "fpsStabilizerAdjustLod" -> fpsStabilizerAdjustLod = parseBoolean(value);
                default -> recognized = false;
            }
        } catch (IllegalArgumentException exception) {
            recognized = false;
        }
        if (recognized) {
            save();
        }
        return recognized;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    public static int sanitizeNearCellSize(int value) {
        if (value <= 1) {
            return 1;
        }
        return value <= 2 ? 2 : 4;
    }

    public static int sanitizeMaxCellSize(int value) {
        if (value <= 4) {
            return 4;
        }
        return value <= 8 ? 8 : 16;
    }

    private static boolean parseBoolean(String value) {
        String normalized = value.toLowerCase(Locale.ROOT);
        if (normalized.equals("true") || normalized.equals("on") || normalized.equals("1") || normalized.equals("yes")) {
            return true;
        }
        if (normalized.equals("false") || normalized.equals("off") || normalized.equals("0") || normalized.equals("no")) {
            return false;
        }
        throw new IllegalArgumentException("Giá trị boolean không hợp lệ: " + value);
    }

    private static void apply(Data data) {
        enabled = data.enabled;
        f3Overlay = data.f3Overlay;
        idleBlockEntityFastPaths = data.idleBlockEntityFastPaths;
        hopperAllocationOptimizations = data.hopperAllocationOptimizations;
        furnaceIdleFastPaths = data.furnaceIdleFastPaths;
        brewingStandIdleFastPaths = data.brewingStandIdleFastPaths;
        idleEntityThrottle = data.idleEntityThrottle;
        idleEntityThrottleInterval = clamp(data.idleEntityThrottleInterval, 2, 20);
        dropEmptyBlockEntityPackets = data.dropEmptyBlockEntityPackets;
        deduplicateBlockEntityPackets = data.deduplicateBlockEntityPackets;
        entityCulling = data.entityCulling;
        itemEntityRenderDistance = clamp(data.itemEntityRenderDistance, 0, 512);
        experienceOrbRenderDistance = clamp(data.experienceOrbRenderDistance, 0, 512);
        decorationEntityRenderDistance = clamp(data.decorationEntityRenderDistance, 0, 512);
        mobEntityRenderDistance = clamp(data.mobEntityRenderDistance, 0, 512);
        shadowRenderDistance = clamp(data.shadowRenderDistance, 0, 512);
        shadowMinLight = clamp(data.shadowMinLight, 0, 15);
        nameplateRenderDistance = clamp(data.nameplateRenderDistance, 0, 512);
        particleOptimization = data.particleOptimization;
        particleCullDistance = clamp(data.particleCullDistance, 0, 512);
        maxParticlesPerTick = clamp(data.maxParticlesPerTick, 0, 5000);
        blockEntityRenderDistance = clamp(data.blockEntityRenderDistance, 0, 512);
        secondaryBlockEntityRenderDistance = clamp(data.secondaryBlockEntityRenderDistance, 0, 512);
        signTextRenderDistance = clamp(data.signTextRenderDistance, 0, 512);
        enchantmentGlintDistance = clamp(data.enchantmentGlintDistance, 0, 512);
        fastWeather = data.fastWeather;
        fastWeatherRadius = clamp(data.fastWeatherRadius, 1, 10);
        lodEnabled = data.lodEnabled != null ? data.lodEnabled : data.lodRenderer;
        lodRenderer = lodEnabled;
        lodStartChunkDistance = clamp(data.lodStartChunkDistance, 2, 32);
        lodMaxChunkDistance = data.lodMaxChunkDistance <= 0
            ? 24
            : clamp(data.lodMaxChunkDistance, 2, 128);
        lodNearCellSize = sanitizeNearCellSize(data.lodNearCellSize);
        lodAdaptiveDetail = data.lodAdaptiveDetail;
        lodLevelWidthChunks = clamp(data.lodLevelWidthChunks, 2, 16);
        lodMaxCellSize = sanitizeMaxCellSize(data.lodMaxCellSize);
        lodVerticalWalls = data.lodVerticalWalls;
        lodBlockTextures = data.lodBlockTextures;
        lodFogBlend = data.lodFogBlend;
        lodLoadWorldCache = data.lodLoadWorldCache;
        lodWorkerThreads = clamp(data.lodWorkerThreads, 0, 8);
        lodRefreshSeconds = clamp(data.lodRefreshSeconds, 0, 60);
        lodMaxBuildsPerFrame = clamp(data.lodMaxBuildsPerFrame, 1, 16);
        lodMaxMeshBuildsPerTick = clamp(data.lodMaxMeshBuildsPerTick, 1, 8);
        lodOtherDimensions = data.lodOtherDimensions;
        fpsStabilizer = data.fpsStabilizer;
        fpsStabilizerTarget = clamp(data.fpsStabilizerTarget, 20, 240);
        fpsStabilizerMinScale = clamp(data.fpsStabilizerMinScale, 20, 100);
        fpsStabilizerRecoveryMs = clamp(data.fpsStabilizerRecoveryMs, 500, 10000);
        fpsStabilizerAdjustLod = data.fpsStabilizerAdjustLod;
    }

    private static final class Data {
        private boolean enabled = true;
        private boolean f3Overlay = true;
        private boolean idleBlockEntityFastPaths = true;
        private boolean hopperAllocationOptimizations = true;
        private boolean furnaceIdleFastPaths = true;
        private boolean brewingStandIdleFastPaths = true;
        private boolean idleEntityThrottle = true;
        private int idleEntityThrottleInterval = 4;
        private boolean dropEmptyBlockEntityPackets = true;
        private boolean deduplicateBlockEntityPackets = true;
        private boolean entityCulling = true;
        private int itemEntityRenderDistance = 48;
        private int experienceOrbRenderDistance = 32;
        private int decorationEntityRenderDistance = 48;
        private int mobEntityRenderDistance = 80;
        private int shadowRenderDistance = 24;
        private int shadowMinLight = 4;
        private int nameplateRenderDistance = 32;
        private boolean particleOptimization = true;
        private int particleCullDistance = 32;
        private int maxParticlesPerTick = 200;
        private int blockEntityRenderDistance = 64;
        private int secondaryBlockEntityRenderDistance = 48;
        private int signTextRenderDistance = 24;
        private int enchantmentGlintDistance = 24;
        private boolean fastWeather = false;
        private int fastWeatherRadius = 3;
        private Boolean lodEnabled;
        private boolean lodRenderer = true;
        private int lodStartChunkDistance = 5;
        private int lodMaxChunkDistance = 24;
        private int lodNearCellSize = 2;
        private boolean lodAdaptiveDetail = true;
        private int lodLevelWidthChunks = 4;
        private int lodMaxCellSize = 16;
        private boolean lodVerticalWalls = true;
        private boolean lodBlockTextures = true;
        private boolean lodFogBlend = true;
        private boolean lodLoadWorldCache = true;
        private int lodWorkerThreads = 0;
        private int lodRefreshSeconds = 8;
        private int lodMaxBuildsPerFrame = 4;
        private int lodMaxMeshBuildsPerTick = 2;
        private boolean lodOtherDimensions = false;
        private boolean fpsStabilizer = true;
        private int fpsStabilizerTarget = 55;
        private int fpsStabilizerMinScale = 50;
        private int fpsStabilizerRecoveryMs = 2500;
        private boolean fpsStabilizerAdjustLod = true;
    }
}
