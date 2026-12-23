package dev.luonarix.universaloptimize.mixin;

import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * Kiểm tra tương thích ở thời điểm load mixin.
 *
 * <p>Universal Optimize chỉ dùng mixin trên các lớp vanilla ít bị module tối ưu khác chạm tới.
 * Khi Lithium hiện diện, phần tối ưu Hopper/Campfire/Furnace/BrewingStand được nhường lại
 * cho Lithium để tránh hai lớp cùng sửa một luồng tick. Sodium, Starlight và FerriteCore không trùng mục tiêu mixin nên
 * vẫn chạy song song bình thường.</p>
 */
public final class UniversalOptimizeMixinPlugin implements IMixinConfigPlugin {
    private static final Logger LOGGER = LoggerFactory.getLogger("UniversalOptimize");

    private static final boolean LITHIUM = isModLoaded("lithium");
    private static final boolean SODIUM = isModLoaded("sodium");
    private static final boolean STARLIGHT = isModLoaded("starlight");
    private static final boolean FERRITECORE = isModLoaded("ferritecore");

    private static boolean isModLoaded(String modId) {
        try {
            return FabricLoader.getInstance().isModLoaded(modId);
        } catch (Throwable throwable) {
            return false;
        }
    }

    @Override
    public void onLoad(String mixinPackage) {
        LOGGER.info("Tương thích mixin: lithium={}, sodium={}, starlight={}, ferritecore={}",
            LITHIUM, SODIUM, STARLIGHT, FERRITECORE);
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (!SODIUM && mixinClassName.endsWith(".SodiumRenderSectionManagerMixin")) {
            return false;
        }
        if (LITHIUM) {
            if (mixinClassName.endsWith(".HopperBlockEntityMixin")) {
                LOGGER.info("Bỏ qua HopperBlockEntityMixin vì đã có Lithium xử lý đường tick Hopper.");
                return false;
            }
            if (mixinClassName.endsWith(".CampfireBlockEntityMixin")) {
                LOGGER.info("Bỏ qua CampfireBlockEntityMixin vì đã có Lithium xử lý đường tick Campfire.");
                return false;
            }
            if (mixinClassName.endsWith(".AbstractFurnaceBlockEntityMixin")) {
                LOGGER.info("Bỏ qua AbstractFurnaceBlockEntityMixin vì đã có Lithium xử lý đường tick Furnace.");
                return false;
            }
            if (mixinClassName.endsWith(".BrewingStandBlockEntityMixin")) {
                LOGGER.info("Bỏ qua BrewingStandBlockEntityMixin vì đã có Lithium xử lý đường tick BrewingStand.");
                return false;
            }
        }
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, org.objectweb.asm.tree.ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, org.objectweb.asm.tree.ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
