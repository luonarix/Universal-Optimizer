package dev.luonarix.universaloptimize.client;

import dev.luonarix.universaloptimize.OptimizeConfig;
import dev.luonarix.universaloptimize.OptimizeStats;
import net.minecraft.client.Minecraft;

/**
 * Bộ ổn định FPS phản ứng nhanh.
 *
 * <p>Đo thời gian giữa các frame ở render thread, làm mượt theo EMA và quyết định mỗi 200 ms.
 * Khi FPS tụt dưới mục tiêu, culling entity/particle/BER bị siết theo hệ số
 * {@link OptimizeConfig#runtimeDistanceScale} và LoD được đẩy vào gần hơn qua
 * {@link OptimizeConfig#runtimeLodStartOffset}. Khi FPS dư ổn định, các giá trị được nới lại từ từ.
 * Cách này không đổi render distance của game nên không gây reload chunk hay khựng màn hình.</p>
 */
public final class FpsStabilizer {
    private static final long DECISION_INTERVAL_NS = 200_000_000L;
    private static final double MAX_FRAME_GAP_MS = 400.0;
    private static final float SCALE_STEP_DOWN = 0.08F;
    private static final float SCALE_STEP_UP = 0.05F;

    private static long lastFrameNanos;
    private static long lastDecisionNanos;
    private static long highSinceNanos;
    private static double emaFrameMs = 16.7;
    private static int lowStreak;
    private static boolean active;
    public static volatile double smoothedFps;

    private FpsStabilizer() {
    }

    public static void onFrame(Minecraft minecraft) {
        boolean shouldRun = minecraft != null
            && OptimizeConfig.enabled
            && OptimizeConfig.fpsStabilizer
            && minecraft.level != null
            && minecraft.options != null
            && !minecraft.isPaused();
        if (!shouldRun) {
            if (active) {
                resetRuntime();
            }
            active = false;
            lastFrameNanos = 0L;
            lastDecisionNanos = 0L;
            highSinceNanos = 0L;
            lowStreak = 0;
            smoothedFps = 0.0;
            return;
        }

        boolean lodActive = OptimizeConfig.enabled && OptimizeConfig.lodEnabled;
        int renderDistance = Math.max(2, minecraft.options.getEffectiveRenderDistance());
        int configuredStart = Math.max(2, Math.min(32, OptimizeConfig.lodStartChunkDistance));
        int maxLodOffset = lodActive && OptimizeConfig.fpsStabilizerAdjustLod
            ? Math.max(0, configuredStart - renderDistance)
            : 0;
        if (!lodActive || !OptimizeConfig.fpsStabilizerAdjustLod) {
            if (OptimizeConfig.runtimeLodStartOffset != 0) {
                OptimizeConfig.runtimeLodStartOffset = 0;
            }
        } else if (OptimizeConfig.runtimeLodStartOffset > maxLodOffset) {
            OptimizeConfig.runtimeLodStartOffset = maxLodOffset;
        }

        long now = System.nanoTime();
        if (!active) {
            active = true;
            lastFrameNanos = now;
            lastDecisionNanos = now;
            highSinceNanos = 0L;
            emaFrameMs = 16.7;
            lowStreak = 0;
            return;
        }

        long deltaNs = now - lastFrameNanos;
        lastFrameNanos = now;
        if (deltaNs <= 0L || deltaNs > (long) (MAX_FRAME_GAP_MS * 1_000_000.0)) {
            // Bỏ qua frame bị treo/alt-tab để không kích hoạt hạ chất lượng giả.
            lastDecisionNanos = now;
            lowStreak = 0;
            return;
        }

        double deltaMs = deltaNs / 1_000_000.0;
        emaFrameMs = emaFrameMs * 0.8 + deltaMs * 0.2;
        if (emaFrameMs < 0.1) {
            emaFrameMs = 0.1;
        }
        smoothedFps = 1000.0 / emaFrameMs;

        if (now - lastDecisionNanos < DECISION_INTERVAL_NS) {
            return;
        }
        lastDecisionNanos = now;

        double targetFps = Math.max(20, Math.min(240, OptimizeConfig.fpsStabilizerTarget));
        double targetFrameMs = 1000.0 / targetFps;
        float minScale = Math.max(20, Math.min(100, OptimizeConfig.fpsStabilizerMinScale)) / 100.0F;
        float scale = OptimizeConfig.runtimeDistanceScale;
        int offset = lodActive ? Math.min(OptimizeConfig.runtimeLodStartOffset, maxLodOffset) : 0;
        int maxOffset = maxLodOffset;
        if (offset != OptimizeConfig.runtimeLodStartOffset) {
            OptimizeConfig.runtimeLodStartOffset = offset;
        }

        if (emaFrameMs > targetFrameMs * 1.06) {
            highSinceNanos = 0L;
            lowStreak++;
            if (lowStreak >= 2) {
                lowStreak = 0;
                boolean changed = false;
                if (scale > minScale) {
                    scale = Math.max(minScale, scale - SCALE_STEP_DOWN);
                    changed = true;
                }
                if (offset < maxOffset) {
                    offset++;
                    changed = true;
                }
                if (changed) {
                    OptimizeConfig.runtimeDistanceScale = scale;
                    OptimizeConfig.runtimeLodStartOffset = offset;
                    OptimizeStats.fpsStabilizerReductions.increment();
                }
            }
            return;
        }

        lowStreak = 0;
        double recoverThresholdMs = targetFrameMs * 0.85;
        if (emaFrameMs < recoverThresholdMs) {
            if (highSinceNanos == 0L) {
                highSinceNanos = now;
            }
            long recoveryDelayNs = (long) Math.max(500, Math.min(10000, OptimizeConfig.fpsStabilizerRecoveryMs)) * 1_000_000L;
            if (now - highSinceNanos >= recoveryDelayNs) {
                boolean changed = false;
                if (scale < 1.0F) {
                    scale = Math.min(1.0F, scale + SCALE_STEP_UP);
                    changed = true;
                }
                if (offset > 0 && scale >= 0.999F) {
                    offset--;
                    changed = true;
                }
                if (changed) {
                    OptimizeConfig.runtimeDistanceScale = scale;
                    OptimizeConfig.runtimeLodStartOffset = offset;
                }
                highSinceNanos = now;
            }
        } else {
            highSinceNanos = 0L;
        }
    }

    private static void resetRuntime() {
        OptimizeConfig.runtimeDistanceScale = 1.0F;
        OptimizeConfig.runtimeLodStartOffset = 0;
    }
}
