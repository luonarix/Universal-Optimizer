package dev.luonarix.universaloptimize.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.luonarix.universaloptimize.OptimizeConfig;
import dev.luonarix.universaloptimize.OptimizeStats;
import dev.luonarix.universaloptimize.UniversalOptimize;
import dev.luonarix.universaloptimize.client.FpsStabilizer;
import dev.luonarix.universaloptimize.client.LodTerrainRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiComponent;

import java.util.ArrayList;
import java.util.List;

/**
 * Overlay trạng thái Universal Optimize ở góc dưới bên trái khi màn hình F3 đang mở.
 *
 * <p>Overlay được vẽ trực tiếp qua HudRenderCallback nên không phụ thuộc hoặc sửa
 * DebugScreenOverlay của vanilla/BetterF3; chỉ cần F3 đang bật là overlay xuất hiện.</p>
 */
public final class F3StatusOverlay {
    private static final int COLOR_HEADER = 0x55FFFF;
    private static final int COLOR_TEXT = 0xE0E0E0;
    private static final int COLOR_DIM = 0xAAAAAA;
    private static final int COLOR_BACKGROUND = 0x90000000;

    private F3StatusOverlay() {
    }

    public static void render(PoseStack poseStack, float tickDelta) {
        if (!OptimizeConfig.f3Overlay) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.options == null || !minecraft.options.renderDebug || minecraft.player == null || minecraft.level == null) {
            return;
        }
        Font font = minecraft.font;
        if (font == null) {
            return;
        }

        String[] rawLines = new String[] {
            "[Universal Optimize " + UniversalOptimize.VERSION + "] " + onOff(OptimizeConfig.enabled),
            "Culling=" + onOff(OptimizeConfig.entityCulling)
                + " Particles=" + onOff(OptimizeConfig.particleOptimization)
                + " Weather=" + onOff(OptimizeConfig.fastWeather),
            "Server: idleBE=" + onOff(OptimizeConfig.idleBlockEntityFastPaths)
                + " idleEntity=" + onOff(OptimizeConfig.idleEntityThrottle) + "/" + OptimizeConfig.idleEntityThrottleInterval + "t"
                + " packets=" + onOff(OptimizeConfig.dropEmptyBlockEntityPackets) + "/" + onOff(OptimizeConfig.deduplicateBlockEntityPackets),
            "Dist: item=" + OptimizeConfig.itemEntityRenderDistance
                + " xp=" + OptimizeConfig.experienceOrbRenderDistance
                + " deco=" + OptimizeConfig.decorationEntityRenderDistance
                + " mob=" + OptimizeConfig.mobEntityRenderDistance,
            "BER=" + OptimizeConfig.blockEntityRenderDistance + "/" + OptimizeConfig.secondaryBlockEntityRenderDistance
                + " shadow=" + OptimizeConfig.shadowRenderDistance + "(light " + OptimizeConfig.shadowMinLight + ")"
                + " name=" + OptimizeConfig.nameplateRenderDistance,
            "sign=" + OptimizeConfig.signTextRenderDistance
                + " glint=" + OptimizeConfig.enchantmentGlintDistance
                + " particle=" + OptimizeConfig.particleCullDistance
                + " cap=" + OptimizeConfig.maxParticlesPerTick + "t",
            "LoD=" + onOff(OptimizeConfig.lodRenderer)
                + " start=" + OptimizeConfig.effectiveLodStartChunks() + "/" + OptimizeConfig.lodStartChunkDistance
                + " far=" + (OptimizeConfig.lodMaxChunkDistance == 0 ? "RD" : OptimizeConfig.lodMaxChunkDistance)
                + (OptimizeConfig.lodMaxChunkDistance == 0 ? "" : " (drawn " + LodTerrainRenderer.activeRadiusChunks + ")")
                + " cells=" + OptimizeConfig.lodNearCellSize + "-" + OptimizeConfig.lodMaxCellSize
                + " walls=" + onOff(OptimizeConfig.lodVerticalWalls)
                + " tex=" + onOff(OptimizeConfig.lodBlockTextures)
                + " fog=" + onOff(OptimizeConfig.lodFogBlend),
            "LoD mesh: regions=" + LodTerrainRenderer.lastRenderedRegions
                + " quads=" + LodTerrainRenderer.lastRenderedQuads
                + " data=" + LodTerrainRenderer.cachedChunkCount() + "c"
                + " built=" + OptimizeStats.lodRegionsBuilt.sum()
                + " disk=" + onOff(OptimizeConfig.lodLoadWorldCache)
                + " fileChunks=" + OptimizeStats.lodChunksFromDisk.sum()
                + " queue=" + LodTerrainRenderer.pendingDiskRequests,
            "FPS stab=" + onOff(OptimizeConfig.fpsStabilizer)
                + " target=" + OptimizeConfig.fpsStabilizerTarget
                + " scale=" + Math.round(OptimizeConfig.runtimeDistanceScale * 100.0F) + "%"
                + " lod-" + OptimizeConfig.runtimeLodStartOffset
                + " now=" + Math.round(FpsStabilizer.smoothedFps) + "fps",
            "Skipped: idleBE=" + OptimizeStats.idleTicksSkipped.sum()
                + " idleEntity=" + OptimizeStats.idleEntityTicksSkipped.sum()
                + " entity=" + OptimizeStats.entityRendersSkipped.sum()
                + " particle=" + OptimizeStats.particlesCulled.sum(),
            "Skipped: BER=" + OptimizeStats.blockEntityRendersSkipped.sum()
                + " shadow=" + OptimizeStats.shadowsSkipped.sum()
                + " name=" + OptimizeStats.nameplatesSkipped.sum()
                + " lod=" + OptimizeStats.lodSectionsHidden.sum(),
            "Skipped packets: empty=" + OptimizeStats.emptyPacketsDropped.sum()
                + " duplicate=" + OptimizeStats.duplicatePacketsDropped.sum()
                + " fpsSteps=" + OptimizeStats.fpsStabilizerReductions.sum()
        };

        int guiWidth = minecraft.getWindow().getGuiScaledWidth();
        int guiHeight = minecraft.getWindow().getGuiScaledHeight();
        int maxTextWidth = Math.max(120, guiWidth - 12);
        List<String> lines = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        for (int i = 0; i < rawLines.length; i++) {
            int color;
            if (i == 0) {
                color = COLOR_HEADER;
            } else if (i < 8) {
                color = COLOR_DIM;
            } else {
                color = COLOR_TEXT;
            }
            wrapLine(font, rawLines[i], maxTextWidth, color, lines, colors);
        }

        int lineHeight = font.lineHeight + 1;
        int padding = 4;
        int x = padding;
        int y = guiHeight - padding - lines.size() * lineHeight;
        if (y < padding) {
            y = padding;
        }
        int maxWidth = 0;
        for (String line : lines) {
            maxWidth = Math.max(maxWidth, font.width(line));
        }
        GuiComponent.fill(poseStack, x - 2, y - 2, x + maxWidth + 2, y + lines.size() * lineHeight + 1, COLOR_BACKGROUND);
        for (int i = 0; i < lines.size(); i++) {
            font.drawShadow(poseStack, lines.get(i), (float) x, (float) (y + i * lineHeight), colors.get(i));
        }
    }

    private static void wrapLine(Font font, String text, int maxWidth, int color, List<String> lines, List<Integer> colors) {
        if (font.width(text) <= maxWidth) {
            lines.add(text);
            colors.add(color);
            return;
        }
        String[] words = text.split(" ");
        StringBuilder current = new StringBuilder();
        for (String word : words) {
            String candidate = current.length() == 0 ? word : current + " " + word;
            if (current.length() > 0 && font.width(candidate) > maxWidth) {
                lines.add(current.toString());
                colors.add(color);
                current.setLength(0);
                current.append(word);
            } else {
                current.setLength(0);
                current.append(candidate);
            }
        }
        if (current.length() > 0) {
            lines.add(current.toString());
            colors.add(color);
        }
    }

    private static String onOff(boolean value) {
        return value ? "ON" : "OFF";
    }
}
