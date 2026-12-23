package dev.luonarix.universaloptimize.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Material;
import net.minecraft.world.level.material.MaterialColor;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Random;

/**
 * Bộ nhớ đệm texture/màu cho các block dùng trong LoD.
 *
 * <p>Mỗi BlockState được ánh xạ tới một chỉ số visual nhỏ (short) để dữ liệu LoD không phải
 * lưu UV float cho từng cột. Mặt trên và mặt vách dùng sprite riêng (ví dụ grass block lấy
 * sprite mặt trên cho top và sprite mặt bên cho vách). Các block không phù hợp atlas (nước,
 * lá, kính, thực vật...) dùng visual phẳng dựa trên sprite trắng để vẫn hoà được sương mờ.</p>
 */
public final class LodBlockVisuals {
    public static final short FLAT = 0;

    private static final List<Visual> VISUALS = new ArrayList<>();
    private static final IdentityHashMap<BlockState, Short> TOP_IDS = new IdentityHashMap<>();
    private static final IdentityHashMap<BlockState, Short> SIDE_IDS = new IdentityHashMap<>();
    private static final Random MODEL_RANDOM = new Random(42L);
    private static volatile Visual flatVisual = new Visual(0.0F, 0.0F, 1.0F, 1.0F, false);

    private LodBlockVisuals() {
    }

    static {
        VISUALS.add(new Visual(0.0F, 0.0F, 1.0F, 1.0F, false));
    }

    public static synchronized void clear() {
        VISUALS.clear();
        TOP_IDS.clear();
        SIDE_IDS.clear();
        VISUALS.add(new Visual(0.0F, 0.0F, 1.0F, 1.0F, false));
        flatVisual = new Visual(0.0F, 0.0F, 1.0F, 1.0F, false);
    }

    public static Visual visual(short id) {
        if (id <= FLAT) {
            return flatVisual();
        }
        synchronized (LodBlockVisuals.class) {
            if (id < 0 || id >= VISUALS.size()) {
                return flatVisual();
            }
            return VISUALS.get(id);
        }
    }

    /** Visual trắng trung tính dùng cho nước, lá, block tô màu phẳng hoặc khi tắt texture. */
    public static Visual flatVisual() {
        Visual current = flatVisual;
        if (current.textured) {
            return current;
        }
        synchronized (LodBlockVisuals.class) {
            if (flatVisual.textured) {
                return flatVisual;
            }
            Visual resolved = resolveFlatVisual();
            if (resolved != null) {
                flatVisual = resolved;
            }
            return flatVisual;
        }
    }

    private static Visual resolveFlatVisual() {
        try {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft == null || minecraft.getBlockRenderer() == null) {
                return null;
            }
            BlockState white = Blocks.WHITE_CONCRETE.defaultBlockState();
            TextureAtlasSprite sprite = spriteFor(minecraft.getBlockRenderer(), white, Direction.UP);
            if (sprite == null) {
                return null;
            }
            float u0 = sprite.getU0();
            float v0 = sprite.getV0();
            float u1 = sprite.getU1();
            float v1 = sprite.getV1();
            if (!(u1 > u0) || !(v1 > v0)) {
                return null;
            }
            return new Visual(u0, v0, u1, v1, true);
        } catch (Throwable throwable) {
            return null;
        }
    }

    public static synchronized short idFor(BlockState state) {
        if (state == null) {
            return FLAT;
        }
        Short existing = TOP_IDS.get(state);
        if (existing != null) {
            return existing;
        }
        short id = createVisual(state, Direction.UP);
        TOP_IDS.put(state, id);
        return id;
    }

    public static synchronized short sideIdFor(BlockState state) {
        if (state == null) {
            return FLAT;
        }
        Short existing = SIDE_IDS.get(state);
        if (existing != null) {
            return existing;
        }
        short id = createVisual(state, Direction.NORTH);
        SIDE_IDS.put(state, id);
        return id;
    }

    private static short createVisual(BlockState state, Direction face) {
        if (!canUseTexture(state)) {
            return FLAT;
        }
        try {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft == null || minecraft.getBlockRenderer() == null) {
                return FLAT;
            }
            TextureAtlasSprite sprite = spriteFor(minecraft.getBlockRenderer(), state, face);
            if (sprite == null && face != Direction.UP) {
                sprite = spriteFor(minecraft.getBlockRenderer(), state, Direction.UP);
            }
            if (sprite == null) {
                return FLAT;
            }
            float u0 = sprite.getU0();
            float v0 = sprite.getV0();
            float u1 = sprite.getU1();
            float v1 = sprite.getV1();
            if (!(u1 > u0) || !(v1 > v0)) {
                return FLAT;
            }
            if (VISUALS.size() >= Short.MAX_VALUE) {
                return FLAT;
            }
            VISUALS.add(new Visual(u0, v0, u1, v1, true));
            return (short) (VISUALS.size() - 1);
        } catch (Throwable throwable) {
            return FLAT;
        }
    }

    private static TextureAtlasSprite spriteFor(BlockRenderDispatcher dispatcher, BlockState state, Direction face) {
        try {
            BakedModel model = dispatcher.getBlockModel(state);
            if (model == null) {
                return null;
            }
            List<BakedQuad> quads = model.getQuads(state, face, MODEL_RANDOM);
            if (quads != null && !quads.isEmpty()) {
                for (BakedQuad quad : quads) {
                    if (quad != null && quad.getSprite() != null) {
                        return quad.getSprite();
                    }
                }
            }
            if (face == Direction.UP) {
                return model.getParticleIcon();
            }
        } catch (Throwable throwable) {
            // ignore broken model
        }
        return null;
    }

    private static boolean canUseTexture(BlockState state) {
        try {
            Material material = state.getMaterial();
            if (material == null || material.isLiquid()) {
                return false;
            }
            if (!material.isSolid()) {
                return false;
            }
            return material != Material.LEAVES
                && material != Material.GLASS
                && material != Material.BUILDABLE_GLASS
                && material != Material.ICE
                && material != Material.POWDER_SNOW
                && material != Material.PLANT
                && material != Material.REPLACEABLE_PLANT
                && material != Material.REPLACEABLE_FIREPROOF_PLANT
                && material != Material.REPLACEABLE_WATER_PLANT
                && material != Material.WATER_PLANT
                && material != Material.FIRE
                && material != Material.PORTAL
                && material != Material.BARRIER
                && material != Material.STRUCTURAL_AIR
                && material != Material.AIR
                && material != Material.WEB
                && material != Material.BUBBLE_COLUMN;
        } catch (Throwable throwable) {
            return false;
        }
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

    /** Màu thực của block khi có đủ client level + vị trí (đã gồm biome tint). */
    public static int colorFor(Minecraft minecraft, BlockState state, net.minecraft.world.level.Level level, BlockPos pos) {
        int tint = tintFor(minecraft, state, level, pos);
        return tint != -1 ? tint : mapColor(state);
    }

    /** Màu tint gần đúng khi không có level (chunk đọc từ file vùng), hoặc -1 nếu không tint. */
    public static int offlineTint(BlockState state) {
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
            // ignore
        }
        return -1;
    }

    /** Màu gần đúng không cần level (dùng cho chunk đọc từ file vùng của thế giới đơn). */
    public static int offlineColor(BlockState state) {
        try {
            Material material = state.getMaterial();
            if (material == Material.WATER) {
                return 0x3F76E4;
            }
            if (material == Material.LAVA) {
                return 0xD45A12;
            }
            if (material == Material.GRASS || material == Material.LEAVES) {
                return material == Material.GRASS ? 0x91BD59 : 0x5E9F3A;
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
            if (state != null) {
                if (state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.SNOW) || state.is(Blocks.PODZOL) || state.is(Blocks.MYCELIUM)) {
                    if (below != null && !below.isAir()) {
                        return mapColor(below);
                    }
                    return 0x866043;
                }
            }
        } catch (Throwable throwable) {
            // ignore
        }
        return fallback;
    }

    public static int darken(int rgb, float factor) {
        int r = Math.max(0, Math.min(255, Math.round(((rgb >> 16) & 0xFF) * factor)));
        int g = Math.max(0, Math.min(255, Math.round(((rgb >> 8) & 0xFF) * factor)));
        int b = Math.max(0, Math.min(255, Math.round((rgb & 0xFF) * factor)));
        return (r << 16) | (g << 8) | b;
    }

    public static final class Visual {
        public final float u0;
        public final float v0;
        public final float u1;
        public final float v1;
        public final boolean textured;

        Visual(float u0, float v0, float u1, float v1, boolean textured) {
            this.u0 = u0;
            this.v0 = v0;
            this.u1 = u1;
            this.v1 = v1;
            this.textured = textured;
        }
    }
}
