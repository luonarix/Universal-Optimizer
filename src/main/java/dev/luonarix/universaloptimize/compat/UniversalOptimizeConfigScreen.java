package dev.luonarix.universaloptimize.compat;

import dev.luonarix.universaloptimize.OptimizeConfig;
import dev.luonarix.universaloptimize.OptimizeStats;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.network.chat.TranslatableComponent;

public final class UniversalOptimizeConfigScreen {
    private UniversalOptimizeConfigScreen() {
    }

    public static Screen create(Screen parent) {
        ConfigBuilder builder = ConfigBuilder.create()
            .setParentScreen(parent)
            .setTitle(new TranslatableComponent("universaloptimize.config.title"))
            .setSavingRunnable(OptimizeConfig::save);

        ConfigEntryBuilder entries = builder.entryBuilder();

        ConfigCategory server = builder.getOrCreateCategory(new TranslatableComponent("universaloptimize.config.category.server"));

        server.addEntry(entries.startBooleanToggle(
                new TranslatableComponent("universaloptimize.config.enabled"),
                OptimizeConfig.enabled
            )
            .setDefaultValue(true)
            .setTooltip(new TranslatableComponent("universaloptimize.config.enabled.tooltip"))
            .setSaveConsumer(value -> OptimizeConfig.enabled = value)
            .build());

        server.addEntry(entries.startBooleanToggle(
                new TranslatableComponent("universaloptimize.config.idleBlockEntityFastPaths"),
                OptimizeConfig.idleBlockEntityFastPaths
            )
            .setDefaultValue(true)
            .setTooltip(new TranslatableComponent("universaloptimize.config.idleBlockEntityFastPaths.tooltip"))
            .setSaveConsumer(value -> OptimizeConfig.idleBlockEntityFastPaths = value)
            .build());

        server.addEntry(entries.startBooleanToggle(
                new TranslatableComponent("universaloptimize.config.hopperAllocationOptimizations"),
                OptimizeConfig.hopperAllocationOptimizations
            )
            .setDefaultValue(true)
            .setTooltip(new TranslatableComponent("universaloptimize.config.hopperAllocationOptimizations.tooltip"))
            .setSaveConsumer(value -> OptimizeConfig.hopperAllocationOptimizations = value)
            .build());

        server.addEntry(entries.startBooleanToggle(
                new TranslatableComponent("universaloptimize.config.furnaceIdleFastPaths"),
                OptimizeConfig.furnaceIdleFastPaths
            )
            .setDefaultValue(true)
            .setTooltip(new TranslatableComponent("universaloptimize.config.furnaceIdleFastPaths.tooltip"))
            .setSaveConsumer(value -> OptimizeConfig.furnaceIdleFastPaths = value)
            .build());

        server.addEntry(entries.startBooleanToggle(
                new TranslatableComponent("universaloptimize.config.brewingStandIdleFastPaths"),
                OptimizeConfig.brewingStandIdleFastPaths
            )
            .setDefaultValue(true)
            .setTooltip(new TranslatableComponent("universaloptimize.config.brewingStandIdleFastPaths.tooltip"))
            .setSaveConsumer(value -> OptimizeConfig.brewingStandIdleFastPaths = value)
            .build());

        server.addEntry(entries.startBooleanToggle(
                new TranslatableComponent("universaloptimize.config.idleEntityThrottle"),
                OptimizeConfig.idleEntityThrottle
            )
            .setDefaultValue(true)
            .setTooltip(new TranslatableComponent("universaloptimize.config.idleEntityThrottle.tooltip"))
            .setSaveConsumer(value -> OptimizeConfig.idleEntityThrottle = value)
            .build());

        server.addEntry(entries.startIntSlider(
                new TranslatableComponent("universaloptimize.config.idleEntityThrottleInterval"),
                OptimizeConfig.idleEntityThrottleInterval,
                2,
                20
            )
            .setDefaultValue(4)
            .setTooltip(new TranslatableComponent("universaloptimize.config.idleEntityThrottleInterval.tooltip"))
            .setTextGetter(value -> new TextComponent(value + " tick"))
            .setSaveConsumer(value -> OptimizeConfig.idleEntityThrottleInterval = value)
            .build());

        server.addEntry(entries.startBooleanToggle(
                new TranslatableComponent("universaloptimize.config.dropEmptyBlockEntityPackets"),
                OptimizeConfig.dropEmptyBlockEntityPackets
            )
            .setDefaultValue(true)
            .setTooltip(new TranslatableComponent("universaloptimize.config.dropEmptyBlockEntityPackets.tooltip"))
            .setSaveConsumer(value -> OptimizeConfig.dropEmptyBlockEntityPackets = value)
            .build());

        server.addEntry(entries.startBooleanToggle(
                new TranslatableComponent("universaloptimize.config.deduplicateBlockEntityPackets"),
                OptimizeConfig.deduplicateBlockEntityPackets
            )
            .setDefaultValue(true)
            .setTooltip(new TranslatableComponent("universaloptimize.config.deduplicateBlockEntityPackets.tooltip"))
            .setSaveConsumer(value -> OptimizeConfig.deduplicateBlockEntityPackets = value)
            .build());

        ConfigCategory rendering = builder.getOrCreateCategory(new TranslatableComponent("universaloptimize.config.category.rendering"));

        rendering.addEntry(entries.startBooleanToggle(
                new TranslatableComponent("universaloptimize.config.f3Overlay"),
                OptimizeConfig.f3Overlay
            )
            .setDefaultValue(true)
            .setTooltip(new TranslatableComponent("universaloptimize.config.f3Overlay.tooltip"))
            .setSaveConsumer(value -> OptimizeConfig.f3Overlay = value)
            .build());

        rendering.addEntry(entries.startBooleanToggle(
                new TranslatableComponent("universaloptimize.config.entityCulling"),
                OptimizeConfig.entityCulling
            )
            .setDefaultValue(true)
            .setTooltip(new TranslatableComponent("universaloptimize.config.entityCulling.tooltip"))
            .setSaveConsumer(value -> OptimizeConfig.entityCulling = value)
            .build());

        rendering.addEntry(entries.startIntSlider(
                new TranslatableComponent("universaloptimize.config.itemEntityRenderDistance"),
                OptimizeConfig.itemEntityRenderDistance,
                0,
                512
            )
            .setDefaultValue(48)
            .setTooltip(new TranslatableComponent("universaloptimize.config.itemEntityRenderDistance.tooltip"))
            .setTextGetter(value -> value == 0
                ? new TranslatableComponent("universaloptimize.config.blockEntityRenderDistance.disabled")
                : new TextComponent(value + " block"))
            .setSaveConsumer(value -> OptimizeConfig.itemEntityRenderDistance = value)
            .build());

        rendering.addEntry(entries.startIntSlider(
                new TranslatableComponent("universaloptimize.config.experienceOrbRenderDistance"),
                OptimizeConfig.experienceOrbRenderDistance,
                0,
                512
            )
            .setDefaultValue(32)
            .setTooltip(new TranslatableComponent("universaloptimize.config.experienceOrbRenderDistance.tooltip"))
            .setTextGetter(value -> value == 0
                ? new TranslatableComponent("universaloptimize.config.blockEntityRenderDistance.disabled")
                : new TextComponent(value + " block"))
            .setSaveConsumer(value -> OptimizeConfig.experienceOrbRenderDistance = value)
            .build());

        rendering.addEntry(entries.startIntSlider(
                new TranslatableComponent("universaloptimize.config.decorationEntityRenderDistance"),
                OptimizeConfig.decorationEntityRenderDistance,
                0,
                512
            )
            .setDefaultValue(48)
            .setTooltip(new TranslatableComponent("universaloptimize.config.decorationEntityRenderDistance.tooltip"))
            .setTextGetter(value -> value == 0
                ? new TranslatableComponent("universaloptimize.config.blockEntityRenderDistance.disabled")
                : new TextComponent(value + " block"))
            .setSaveConsumer(value -> OptimizeConfig.decorationEntityRenderDistance = value)
            .build());

        rendering.addEntry(entries.startIntSlider(
                new TranslatableComponent("universaloptimize.config.mobEntityRenderDistance"),
                OptimizeConfig.mobEntityRenderDistance,
                0,
                512
            )
            .setDefaultValue(80)
            .setTooltip(new TranslatableComponent("universaloptimize.config.mobEntityRenderDistance.tooltip"))
            .setTextGetter(value -> value == 0
                ? new TranslatableComponent("universaloptimize.config.blockEntityRenderDistance.disabled")
                : new TextComponent(value + " block"))
            .setSaveConsumer(value -> OptimizeConfig.mobEntityRenderDistance = value)
            .build());

        rendering.addEntry(entries.startIntSlider(
                new TranslatableComponent("universaloptimize.config.shadowRenderDistance"),
                OptimizeConfig.shadowRenderDistance,
                0,
                512
            )
            .setDefaultValue(24)
            .setTooltip(new TranslatableComponent("universaloptimize.config.shadowRenderDistance.tooltip"))
            .setTextGetter(value -> value == 0
                ? new TranslatableComponent("universaloptimize.config.blockEntityRenderDistance.disabled")
                : new TextComponent(value + " block"))
            .setSaveConsumer(value -> OptimizeConfig.shadowRenderDistance = value)
            .build());

        rendering.addEntry(entries.startIntSlider(
                new TranslatableComponent("universaloptimize.config.shadowMinLight"),
                OptimizeConfig.shadowMinLight,
                0,
                15
            )
            .setDefaultValue(4)
            .setTooltip(new TranslatableComponent("universaloptimize.config.shadowMinLight.tooltip"))
            .setTextGetter(value -> value == 0
                ? new TranslatableComponent("universaloptimize.config.blockEntityRenderDistance.disabled")
                : new TextComponent(value + " / 15"))
            .setSaveConsumer(value -> OptimizeConfig.shadowMinLight = value)
            .build());

        rendering.addEntry(entries.startIntSlider(
                new TranslatableComponent("universaloptimize.config.nameplateRenderDistance"),
                OptimizeConfig.nameplateRenderDistance,
                0,
                512
            )
            .setDefaultValue(32)
            .setTooltip(new TranslatableComponent("universaloptimize.config.nameplateRenderDistance.tooltip"))
            .setTextGetter(value -> value == 0
                ? new TranslatableComponent("universaloptimize.config.blockEntityRenderDistance.disabled")
                : new TextComponent(value + " block"))
            .setSaveConsumer(value -> OptimizeConfig.nameplateRenderDistance = value)
            .build());

        rendering.addEntry(entries.startBooleanToggle(
                new TranslatableComponent("universaloptimize.config.particleOptimization"),
                OptimizeConfig.particleOptimization
            )
            .setDefaultValue(true)
            .setTooltip(new TranslatableComponent("universaloptimize.config.particleOptimization.tooltip"))
            .setSaveConsumer(value -> OptimizeConfig.particleOptimization = value)
            .build());

        rendering.addEntry(entries.startIntSlider(
                new TranslatableComponent("universaloptimize.config.particleCullDistance"),
                OptimizeConfig.particleCullDistance,
                0,
                512
            )
            .setDefaultValue(32)
            .setTooltip(new TranslatableComponent("universaloptimize.config.particleCullDistance.tooltip"))
            .setTextGetter(value -> value == 0
                ? new TranslatableComponent("universaloptimize.config.blockEntityRenderDistance.disabled")
                : new TextComponent(value + " block"))
            .setSaveConsumer(value -> OptimizeConfig.particleCullDistance = value)
            .build());

        rendering.addEntry(entries.startIntSlider(
                new TranslatableComponent("universaloptimize.config.maxParticlesPerTick"),
                OptimizeConfig.maxParticlesPerTick,
                0,
                1000
            )
            .setDefaultValue(200)
            .setTooltip(new TranslatableComponent("universaloptimize.config.maxParticlesPerTick.tooltip"))
            .setTextGetter(value -> value == 0
                ? new TranslatableComponent("universaloptimize.config.blockEntityRenderDistance.disabled")
                : new TextComponent(Integer.toString(value)))
            .setSaveConsumer(value -> OptimizeConfig.maxParticlesPerTick = value)
            .build());

        rendering.addEntry(entries.startIntSlider(
                new TranslatableComponent("universaloptimize.config.blockEntityRenderDistance"),
                OptimizeConfig.blockEntityRenderDistance,
                0,
                512
            )
            .setDefaultValue(64)
            .setTooltip(new TranslatableComponent("universaloptimize.config.blockEntityRenderDistance.tooltip"))
            .setTextGetter(value -> value == 0
                ? new TranslatableComponent("universaloptimize.config.blockEntityRenderDistance.disabled")
                : new TextComponent(value + " block"))
            .setSaveConsumer(value -> OptimizeConfig.blockEntityRenderDistance = value)
            .build());

        rendering.addEntry(entries.startIntSlider(
                new TranslatableComponent("universaloptimize.config.secondaryBlockEntityRenderDistance"),
                OptimizeConfig.secondaryBlockEntityRenderDistance,
                0,
                512
            )
            .setDefaultValue(48)
            .setTooltip(new TranslatableComponent("universaloptimize.config.secondaryBlockEntityRenderDistance.tooltip"))
            .setTextGetter(value -> value == 0
                ? new TranslatableComponent("universaloptimize.config.blockEntityRenderDistance.disabled")
                : new TextComponent(value + " block"))
            .setSaveConsumer(value -> OptimizeConfig.secondaryBlockEntityRenderDistance = value)
            .build());

        rendering.addEntry(entries.startIntSlider(
                new TranslatableComponent("universaloptimize.config.signTextRenderDistance"),
                OptimizeConfig.signTextRenderDistance,
                0,
                512
            )
            .setDefaultValue(24)
            .setTooltip(new TranslatableComponent("universaloptimize.config.signTextRenderDistance.tooltip"))
            .setTextGetter(value -> value == 0
                ? new TranslatableComponent("universaloptimize.config.blockEntityRenderDistance.disabled")
                : new TextComponent(value + " block"))
            .setSaveConsumer(value -> OptimizeConfig.signTextRenderDistance = value)
            .build());

        rendering.addEntry(entries.startIntSlider(
                new TranslatableComponent("universaloptimize.config.enchantmentGlintDistance"),
                OptimizeConfig.enchantmentGlintDistance,
                0,
                512
            )
            .setDefaultValue(24)
            .setTooltip(new TranslatableComponent("universaloptimize.config.enchantmentGlintDistance.tooltip"))
            .setTextGetter(value -> value == 0
                ? new TranslatableComponent("universaloptimize.config.blockEntityRenderDistance.disabled")
                : new TextComponent(value + " block"))
            .setSaveConsumer(value -> OptimizeConfig.enchantmentGlintDistance = value)
            .build());

        rendering.addEntry(entries.startBooleanToggle(
                new TranslatableComponent("universaloptimize.config.fastWeather"),
                OptimizeConfig.fastWeather
            )
            .setDefaultValue(false)
            .setTooltip(new TranslatableComponent("universaloptimize.config.fastWeather.tooltip"))
            .setSaveConsumer(value -> OptimizeConfig.fastWeather = value)
            .build());

        rendering.addEntry(entries.startIntSlider(
                new TranslatableComponent("universaloptimize.config.fastWeatherRadius"),
                OptimizeConfig.fastWeatherRadius,
                1,
                10
            )
            .setDefaultValue(3)
            .setTooltip(new TranslatableComponent("universaloptimize.config.fastWeatherRadius.tooltip"))
            .setTextGetter(value -> new TextComponent(value + " block"))
            .setSaveConsumer(value -> OptimizeConfig.fastWeatherRadius = value)
            .build());

        ConfigCategory lod = builder.getOrCreateCategory(new TranslatableComponent("universaloptimize.config.category.lod"));

        lod.addEntry(entries.startBooleanToggle(
                new TranslatableComponent("universaloptimize.config.lodEnabled"),
                OptimizeConfig.lodEnabled
            )
            .setDefaultValue(true)
            .setTooltip(new TranslatableComponent("universaloptimize.config.lodEnabled.tooltip"))
            .setSaveConsumer(value -> {
                OptimizeConfig.lodEnabled = value;
                OptimizeConfig.lodRenderer = value;
            })
            .build());

        lod.addEntry(entries.startIntSlider(
                new TranslatableComponent("universaloptimize.config.lodStartChunkDistance"),
                OptimizeConfig.lodStartChunkDistance,
                2,
                32
            )
            .setDefaultValue(5)
            .setTooltip(new TranslatableComponent("universaloptimize.config.lodStartChunkDistance.tooltip"))
            .setTextGetter(value -> new TextComponent(value + " chunk"))
            .setSaveConsumer(value -> OptimizeConfig.lodStartChunkDistance = value)
            .build());

        lod.addEntry(entries.startIntSlider(
                new TranslatableComponent("universaloptimize.config.lodMaxChunkDistance"),
                OptimizeConfig.lodMaxChunkDistance,
                0,
                128
            )
            .setDefaultValue(24)
            .setTooltip(new TranslatableComponent("universaloptimize.config.lodMaxChunkDistance.tooltip"))
            .setTextGetter(value -> value == 0
                ? new TranslatableComponent("universaloptimize.config.lodMaxChunkDistance.follow")
                : new TextComponent(value + " chunk"))
            .setSaveConsumer(value -> OptimizeConfig.lodMaxChunkDistance = value)
            .build());

        lod.addEntry(entries.startIntSlider(
                new TranslatableComponent("universaloptimize.config.lodNearCellSize"),
                OptimizeConfig.lodNearCellSize,
                1,
                4
            )
            .setDefaultValue(2)
            .setTooltip(new TranslatableComponent("universaloptimize.config.lodNearCellSize.tooltip"))
            .setTextGetter(value -> new TextComponent(OptimizeConfig.sanitizeNearCellSize(value) + " block"))
            .setSaveConsumer(value -> OptimizeConfig.lodNearCellSize = OptimizeConfig.sanitizeNearCellSize(value))
            .build());

        lod.addEntry(entries.startBooleanToggle(
                new TranslatableComponent("universaloptimize.config.lodAdaptiveDetail"),
                OptimizeConfig.lodAdaptiveDetail
            )
            .setDefaultValue(true)
            .setTooltip(new TranslatableComponent("universaloptimize.config.lodAdaptiveDetail.tooltip"))
            .setSaveConsumer(value -> OptimizeConfig.lodAdaptiveDetail = value)
            .build());

        lod.addEntry(entries.startIntSlider(
                new TranslatableComponent("universaloptimize.config.lodLevelWidthChunks"),
                OptimizeConfig.lodLevelWidthChunks,
                2,
                16
            )
            .setDefaultValue(4)
            .setTooltip(new TranslatableComponent("universaloptimize.config.lodLevelWidthChunks.tooltip"))
            .setTextGetter(value -> new TextComponent(value + " chunk"))
            .setSaveConsumer(value -> OptimizeConfig.lodLevelWidthChunks = value)
            .build());

        lod.addEntry(entries.startIntSlider(
                new TranslatableComponent("universaloptimize.config.lodMaxCellSize"),
                OptimizeConfig.lodMaxCellSize,
                4,
                16
            )
            .setDefaultValue(16)
            .setTooltip(new TranslatableComponent("universaloptimize.config.lodMaxCellSize.tooltip"))
            .setTextGetter(value -> new TextComponent(OptimizeConfig.sanitizeMaxCellSize(value) + " block"))
            .setSaveConsumer(value -> OptimizeConfig.lodMaxCellSize = OptimizeConfig.sanitizeMaxCellSize(value))
            .build());

        lod.addEntry(entries.startBooleanToggle(
                new TranslatableComponent("universaloptimize.config.lodVerticalWalls"),
                OptimizeConfig.lodVerticalWalls
            )
            .setDefaultValue(true)
            .setTooltip(new TranslatableComponent("universaloptimize.config.lodVerticalWalls.tooltip"))
            .setSaveConsumer(value -> OptimizeConfig.lodVerticalWalls = value)
            .build());

        lod.addEntry(entries.startBooleanToggle(
                new TranslatableComponent("universaloptimize.config.lodBlockTextures"),
                OptimizeConfig.lodBlockTextures
            )
            .setDefaultValue(true)
            .setTooltip(new TranslatableComponent("universaloptimize.config.lodBlockTextures.tooltip"))
            .setSaveConsumer(value -> OptimizeConfig.lodBlockTextures = value)
            .build());

        lod.addEntry(entries.startBooleanToggle(
                new TranslatableComponent("universaloptimize.config.lodFogBlend"),
                OptimizeConfig.lodFogBlend
            )
            .setDefaultValue(true)
            .setTooltip(new TranslatableComponent("universaloptimize.config.lodFogBlend.tooltip"))
            .setSaveConsumer(value -> OptimizeConfig.lodFogBlend = value)
            .build());

        lod.addEntry(entries.startBooleanToggle(
                new TranslatableComponent("universaloptimize.config.lodLoadWorldCache"),
                OptimizeConfig.lodLoadWorldCache
            )
            .setDefaultValue(true)
            .setTooltip(new TranslatableComponent("universaloptimize.config.lodLoadWorldCache.tooltip"))
            .setSaveConsumer(value -> OptimizeConfig.lodLoadWorldCache = value)
            .build());

        lod.addEntry(entries.startIntSlider(
                new TranslatableComponent("universaloptimize.config.lodRefreshSeconds"),
                OptimizeConfig.lodRefreshSeconds,
                0,
                60
            )
            .setDefaultValue(8)
            .setTooltip(new TranslatableComponent("universaloptimize.config.lodRefreshSeconds.tooltip"))
            .setTextGetter(value -> value == 0
                ? new TranslatableComponent("universaloptimize.config.lodRefreshSeconds.once")
                : new TextComponent(value + " s"))
            .setSaveConsumer(value -> OptimizeConfig.lodRefreshSeconds = value)
            .build());

        lod.addEntry(entries.startIntSlider(
                new TranslatableComponent("universaloptimize.config.lodMaxBuildsPerFrame"),
                OptimizeConfig.lodMaxBuildsPerFrame,
                1,
                16
            )
            .setDefaultValue(4)
            .setTooltip(new TranslatableComponent("universaloptimize.config.lodMaxBuildsPerFrame.tooltip"))
            .setTextGetter(value -> new TextComponent(value + " / tick"))
            .setSaveConsumer(value -> OptimizeConfig.lodMaxBuildsPerFrame = value)
            .build());

        lod.addEntry(entries.startIntSlider(
                new TranslatableComponent("universaloptimize.config.lodMaxMeshBuildsPerTick"),
                OptimizeConfig.lodMaxMeshBuildsPerTick,
                1,
                8
            )
            .setDefaultValue(2)
            .setTooltip(new TranslatableComponent("universaloptimize.config.lodMaxMeshBuildsPerTick.tooltip"))
            .setTextGetter(value -> new TextComponent(value + " / tick"))
            .setSaveConsumer(value -> OptimizeConfig.lodMaxMeshBuildsPerTick = value)
            .build());

        lod.addEntry(entries.startBooleanToggle(
                new TranslatableComponent("universaloptimize.config.lodOtherDimensions"),
                OptimizeConfig.lodOtherDimensions
            )
            .setDefaultValue(false)
            .setTooltip(new TranslatableComponent("universaloptimize.config.lodOtherDimensions.tooltip"))
            .setSaveConsumer(value -> OptimizeConfig.lodOtherDimensions = value)
            .build());

        lod.addEntry(entries.startBooleanToggle(
                new TranslatableComponent("universaloptimize.config.fpsStabilizer"),
                OptimizeConfig.fpsStabilizer
            )
            .setDefaultValue(true)
            .setTooltip(new TranslatableComponent("universaloptimize.config.fpsStabilizer.tooltip"))
            .setSaveConsumer(value -> OptimizeConfig.fpsStabilizer = value)
            .build());

        lod.addEntry(entries.startIntSlider(
                new TranslatableComponent("universaloptimize.config.fpsStabilizerTarget"),
                OptimizeConfig.fpsStabilizerTarget,
                20,
                120
            )
            .setDefaultValue(55)
            .setTooltip(new TranslatableComponent("universaloptimize.config.fpsStabilizerTarget.tooltip"))
            .setTextGetter(value -> new TextComponent(value + " FPS"))
            .setSaveConsumer(value -> OptimizeConfig.fpsStabilizerTarget = value)
            .build());

        lod.addEntry(entries.startIntSlider(
                new TranslatableComponent("universaloptimize.config.fpsStabilizerMinScale"),
                OptimizeConfig.fpsStabilizerMinScale,
                20,
                100
            )
            .setDefaultValue(50)
            .setTooltip(new TranslatableComponent("universaloptimize.config.fpsStabilizerMinScale.tooltip"))
            .setTextGetter(value -> new TextComponent(value + "%"))
            .setSaveConsumer(value -> OptimizeConfig.fpsStabilizerMinScale = value)
            .build());

        lod.addEntry(entries.startIntSlider(
                new TranslatableComponent("universaloptimize.config.fpsStabilizerRecoveryMs"),
                OptimizeConfig.fpsStabilizerRecoveryMs,
                500,
                10000
            )
            .setDefaultValue(2500)
            .setTooltip(new TranslatableComponent("universaloptimize.config.fpsStabilizerRecoveryMs.tooltip"))
            .setTextGetter(value -> new TextComponent(value + " ms"))
            .setSaveConsumer(value -> OptimizeConfig.fpsStabilizerRecoveryMs = value)
            .build());

        lod.addEntry(entries.startBooleanToggle(
                new TranslatableComponent("universaloptimize.config.fpsStabilizerAdjustLod"),
                OptimizeConfig.fpsStabilizerAdjustLod
            )
            .setDefaultValue(true)
            .setTooltip(new TranslatableComponent("universaloptimize.config.fpsStabilizerAdjustLod.tooltip"))
            .setSaveConsumer(value -> OptimizeConfig.fpsStabilizerAdjustLod = value)
            .build());

        ConfigCategory actions = builder.getOrCreateCategory(new TranslatableComponent("universaloptimize.config.category.actions"));

        actions.addEntry(new ActionButtonEntry(
            new TranslatableComponent("universaloptimize.config.preset.balanced"),
            new TranslatableComponent("universaloptimize.config.action.apply"),
            () -> applyPresetAndReopen(parent, "balanced"),
            new TranslatableComponent("universaloptimize.config.preset.balanced.tooltip")
        ));
        actions.addEntry(new ActionButtonEntry(
            new TranslatableComponent("universaloptimize.config.preset.aggressive"),
            new TranslatableComponent("universaloptimize.config.action.apply"),
            () -> applyPresetAndReopen(parent, "aggressive"),
            new TranslatableComponent("universaloptimize.config.preset.aggressive.tooltip")
        ));
        actions.addEntry(new ActionButtonEntry(
            new TranslatableComponent("universaloptimize.config.preset.ultra"),
            new TranslatableComponent("universaloptimize.config.action.apply"),
            () -> applyPresetAndReopen(parent, "ultra"),
            new TranslatableComponent("universaloptimize.config.preset.ultra.tooltip")
        ));
        actions.addEntry(new ActionButtonEntry(
            new TranslatableComponent("universaloptimize.config.action.resetDefaults"),
            new TranslatableComponent("universaloptimize.config.action.reset"),
            () -> {
                OptimizeConfig.resetDefaults();
                reopen(parent);
            },
            new TranslatableComponent("universaloptimize.config.action.resetDefaults.tooltip")
        ));
        actions.addEntry(new ActionButtonEntry(
            new TranslatableComponent("universaloptimize.config.action.resetStats"),
            new TranslatableComponent("universaloptimize.config.action.reset"),
            () -> {
                OptimizeStats.reset();
                reopen(parent);
            },
            new TranslatableComponent("universaloptimize.config.action.resetStats.tooltip")
        ));
        actions.addEntry(new ActionButtonEntry(
            new TranslatableComponent("universaloptimize.config.action.reload"),
            new TranslatableComponent("universaloptimize.config.action.reload.button"),
            () -> {
                OptimizeConfig.load();
                reopen(parent);
            },
            new TranslatableComponent("universaloptimize.config.action.reload.tooltip")
        ));
        actions.addEntry(entries.startTextDescription(
                new TranslatableComponent("universaloptimize.config.stats")
                    .append(new TextComponent(" " + OptimizeStats.summary()))
            )
            .build());

        return builder.build();
    }

    private static void applyPresetAndReopen(Screen parent, String preset) {
        OptimizeConfig.applyPreset(preset);
        reopen(parent);
    }

    private static void reopen(Screen parent) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.execute(() -> minecraft.setScreen(create(parent)));
    }
}
