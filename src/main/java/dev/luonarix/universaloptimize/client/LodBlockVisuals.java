package dev.luonarix.universaloptimize.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Material;
import net.minecraft.world.level.material.MaterialColor;

/**
 * Màu chủ đạo cho các block dùng trong LoD.
 *
 * <p>LoD không lấy texture gốc của block để vẽ lên chunk xa; mỗi block được quy về một màu
 * chủ đạo (ví dụ block cỏ dùng chung màu xanh, mặt vách dùng màu đất) và tô bằng vertex color.
 * Toàn bộ LoD chỉ dùng chung một texture trắng 1x1 tự tạo để shader solid vẫn áp dụng được
 * sương mờ, không phải lấy mẫu atlas texture block hay lặp tile theo từng loại block.</p>
 */
public final class LodBlockVisuals {
    public static final ResourceLocation FLAT_TEXTURE = new ResourceLocation("universaloptimize", "lod_flat_white");
    private static final Visual FLAT_VISUAL = new Visual(0.0F, 0.0F, 1.0F, 1.0F);

    private LodBlockVisuals() {
    }

    public static synchronized void clear() {
        // Texture trắng dùng chung vẫn giữ nguyên qua lần reload resource pack.
    }

    /** Visual duy nhất dùng cho mọi mặt LoD, phủ kín texture trắng 1x1. */
    public static Visual flatVisual() {
        return FLAT_VISUAL;
    }

    /** Gắn texture trắng 1x1 dùng chung thay vì atlas texture block. */
    public static void bindFlatTexture() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null) {
            return;
        }
        ensureFlatTexture(minecraft);
        RenderSystem.setShaderTexture(0, FLAT_TEXTURE);
    }

    private static synchronized void ensureFlatTexture(Minecraft minecraft) {
        TextureManager textureManager = minecraft.getTextureManager();
        if (textureManager == null) {
            return;
        }
        AbstractTexture existing = textureManager.getTexture(FLAT_TEXTURE, null);
        if (existing != null) {
            return;
        }
        NativeImage image = new NativeImage(1, 1, true);
        image.setPixelRGBA(0, 0, 0xFFFFFFFF);
        DynamicTexture texture = new DynamicTexture(image);
        texture.setFilter(false, false);
        textureManager.register(FLAT_TEXTURE, texture);
    }

    /** Màu tint biome của block, hoặc -1 nếu block không nhận tint. */
    public static int tintFor(Minecraft minecraft, BlockState state, net.minecraft.world.level.Level level, BlockPos pos) {
        try {
            if (minecraft != null && minecraft.getBlockColors() != null) {
                int tint = minecraft.getBlockColors().getColor(state, level, pos);
                if (tint != -1) {
                    return tint & 0xFFFFFF;
                }
            }
        } catch (Throwable throwable) {
            // ignore
        }
        return -1;
    }

    /** Màu chủ đạo gần đúng không cần level (dùng cho chunk đọc từ file vùng của thế giới đơn). */
    public static int offlineColor(BlockState state) {
        try {
            Material material = state.getMaterial();
            if (material == Material.WATER) {
                return 0x3F76E4;
            }
            if (material == Material.LAVA) {
                return 0xD45A12;
            }
            if (material == Material.GRASS) {
                return 0x91BD59;
            }
            if (material == Material.LEAVES) {
                return 0x5E9F3A;
            }
            if (state.is(Blocks.GRASS) || state.is(Blocks.TALL_GRASS) || state.is(Blocks.FERN) || state.is(Blocks.LARGE_FERN)) {
                return 0x91BD59;
            }
            if (state.is(Blocks.VINE)) {
                return 0x5E9F3A;
            }
            if (state.is(Blocks.SUGAR_CANE)) {
                return 0x94C11C;
            }
        } catch (Throwable throwable) {
            // fall through to map color
        }
        return mapColor(state);
    }

    public static int mapColor(BlockState state) {
        try {
            MaterialColor mapColor = state.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            if (mapColor != null) {
                return mapColor.col & 0xFFFFFF;
            }
        } catch (Throwable throwable) {
            // ignore
        }
        return 0x7F7F7F;
    }

    /** Màu vách gần đúng: grass/snow/podzol dùng màu đất bên dưới thay vì màu xanh mặt trên. */
    public static int sideColorFor(BlockState state, BlockState below, int fallback) {
        try {
            if (state == null) {
                return fallback;
            }
            if (state.is(Blocks.GRASS_BLOCK)
                || state.is(Blocks.SNOW)
                || state.is(Blocks.PODZOL)
                || state.is(Blocks.MYCELIUM)
                || state.is(Blocks.DIRT_PATH)) {
                return below != null && !below.isAir() ? mapColor(below) : 0x866043;
            }
            Material material = state.getMaterial();
            if (material == Material.GRASS) {
                return 0x866043;
            }
            return mapColor(state);
        } catch (Throwable throwable) {
            return fallback;
        }
    }

    public static int darken(int color, float factor) {
        int red = Math.round(((color >> 16) & 0xFF) * factor);
        int green = Math.round(((color >> 8) & 0xFF) * factor);
        int blue = Math.round((color & 0xFF) * factor);
        red = Math.max(0, Math.min(255, red));
        green = Math.max(0, Math.min(255, green));
        blue = Math.max(0, Math.min(255, blue));
        return (red << 16) | (green << 8) | blue;
    }

    public static final class Visual {
        public final float u0;
        public final float v0;
        public final float u1;
        public final float v1;

        Visual(float u0, float v0, float u1, float v1) {
            this.u0 = u0;
            this.v0 = v0;
            this.u1 = u1;
            this.v1 = v1;
        }
    }
}
