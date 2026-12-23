package dev.luonarix.universaloptimize;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class UniversalOptimize implements ModInitializer {
    public static final String MOD_ID = "universaloptimize";
    public static final String VERSION = "1.3.0";
    public static final Logger LOGGER = LoggerFactory.getLogger("UniversalOptimize");

    @Override
    public void onInitialize() {
        OptimizeConfig.load();
        LOGGER.info("Universal Optimize khởi động: {}", OptimizeConfig.statusText());
    }
}
