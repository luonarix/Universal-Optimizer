package dev.luonarix.universaloptimize;

import java.util.concurrent.atomic.LongAdder;

/**
 * Bộ đếm nhẹ để theo dõi hiệu quả tối ưu qua lệnh /universaloptimize stats.
 */
public final class OptimizeStats {
    public static final LongAdder idleTicksSkipped = new LongAdder();
    public static final LongAdder idleEntityTicksSkipped = new LongAdder();
    public static final LongAdder entityRendersSkipped = new LongAdder();
    public static final LongAdder particlesCulled = new LongAdder();
    public static final LongAdder blockEntityRendersSkipped = new LongAdder();
    public static final LongAdder shadowsSkipped = new LongAdder();
    public static final LongAdder nameplatesSkipped = new LongAdder();
    public static final LongAdder emptyPacketsDropped = new LongAdder();
    public static final LongAdder duplicatePacketsDropped = new LongAdder();
    public static final LongAdder lodSectionsHidden = new LongAdder();
    public static final LongAdder lodRegionsBuilt = new LongAdder();
    public static final LongAdder lodChunksFromDisk = new LongAdder();
    public static final LongAdder fpsStabilizerReductions = new LongAdder();

    private OptimizeStats() {
    }

    public static void reset() {
        idleTicksSkipped.reset();
        idleEntityTicksSkipped.reset();
        entityRendersSkipped.reset();
        particlesCulled.reset();
        blockEntityRendersSkipped.reset();
        shadowsSkipped.reset();
        nameplatesSkipped.reset();
        emptyPacketsDropped.reset();
        duplicatePacketsDropped.reset();
        lodSectionsHidden.reset();
        lodRegionsBuilt.reset();
        lodChunksFromDisk.reset();
        fpsStabilizerReductions.reset();
    }

    public static String summary() {
        return "idleTicksSkipped=" + idleTicksSkipped.sum()
            + ", idleEntityTicksSkipped=" + idleEntityTicksSkipped.sum()
            + ", entityRendersSkipped=" + entityRendersSkipped.sum()
            + ", particlesCulled=" + particlesCulled.sum()
            + ", blockEntityRendersSkipped=" + blockEntityRendersSkipped.sum()
            + ", shadowsSkipped=" + shadowsSkipped.sum()
            + ", nameplatesSkipped=" + nameplatesSkipped.sum()
            + ", emptyPacketsDropped=" + emptyPacketsDropped.sum()
            + ", duplicatePacketsDropped=" + duplicatePacketsDropped.sum()
            + ", lodSectionsHidden=" + lodSectionsHidden.sum()
            + ", lodRegionsBuilt=" + lodRegionsBuilt.sum()
            + ", lodChunksFromDisk=" + lodChunksFromDisk.sum()
            + ", fpsStabilizerReductions=" + fpsStabilizerReductions.sum();
    }
}
