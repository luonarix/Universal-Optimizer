package dev.luonarix.universaloptimize.mixin;

import dev.luonarix.universaloptimize.OptimizeConfig;
import dev.luonarix.universaloptimize.client.LodTerrainRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Khi LoD bật, lọc bỏ các RenderSection nằm ngoài bán kính render đầy đủ khỏi danh sách
 * vẽ của Sodium 0.4.x. Dùng reflection để không tạo phụ thuộc cứng vào Sodium và không
 * ghi đè pipeline chunk của Sodium; nếu cấu trúc Sodium khác thì tự bỏ qua an toàn.
 */
@Mixin(targets = "me.jellysquid.mods.sodium.client.render.chunk.RenderSectionManager", remap = false)
public abstract class SodiumRenderSectionManagerMixin {
    @Unique
    private static Field uo$chunkRenderListField;
    @Unique
    private static Field uo$entriesField;
    @Unique
    private static Method uo$getOriginX;
    @Unique
    private static Method uo$getOriginZ;

    @Inject(
        method = "renderLayer(Lme/jellysquid/mods/sodium/client/render/chunk/ChunkRenderMatrices;Lme/jellysquid/mods/sodium/client/render/chunk/passes/BlockRenderPass;DDD)V",
        at = @At("HEAD"),
        require = 0
    )
    @SuppressWarnings({"unchecked", "rawtypes"})
    private void uo$filterDistantSections(CallbackInfo ci) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!LodTerrainRenderer.isActive(minecraft.level) || minecraft.level == null) {
            return;
        }
        try {
            if (!uo$initReflection(this)) {
                return;
            }
            if (minecraft.gameRenderer == null || minecraft.gameRenderer.getMainCamera() == null) {
                return;
            }
            Vec3 cameraPos = minecraft.gameRenderer.getMainCamera().getPosition();
            int cameraChunkX = Mth.floor(cameraPos.x) >> 4;
            int cameraChunkZ = Mth.floor(cameraPos.z) >> 4;
            Object renderList = uo$chunkRenderListField.get(this);
            if (renderList == null) {
                return;
            }
            Object rawEntries = uo$entriesField.get(renderList);
            if (!(rawEntries instanceof Map entries)) {
                return;
            }
            int hidden = 0;
            for (Object rawEntry : new ArrayList<>(entries.entrySet())) {
                Map.Entry entry = (Map.Entry) rawEntry;
                Object value = entry.getValue();
                if (!(value instanceof List sections)) {
                    continue;
                }
                List<Object> filtered = new ArrayList<>(sections.size());
                for (Object section : sections) {
                    int originX = (Integer) uo$getOriginX.invoke(section);
                    int originZ = (Integer) uo$getOriginZ.invoke(section);
                    if (LodTerrainRenderer.shouldHideChunkColumn(originX >> 4, originZ >> 4, cameraChunkX, cameraChunkZ)) {
                        hidden++;
                    } else {
                        filtered.add(section);
                    }
                }
                if (filtered.size() != sections.size()) {
                    entries.put(entry.getKey(), filtered);
                }
            }
            LodTerrainRenderer.recordHiddenSections(hidden);
        } catch (Throwable throwable) {
            // Không khóa vĩnh viễn: cấu trúc Sodium có thể chưa sẵn sàng hoặc thay đổi tạm thời,
            // lần renderLayer sau sẽ thử lại thay vì tắt lọc LoD cho cả phiên chơi.
        }
    }

    @Unique
    private static boolean uo$initReflection(Object manager) {
        if (uo$chunkRenderListField != null) {
            return true;
        }
        try {
            HashMap<String, Field> fields = new HashMap<>();
            for (Field field : manager.getClass().getDeclaredFields()) {
                fields.put(field.getName(), field);
            }
            Field renderListField = fields.get("chunkRenderList");
            if (renderListField == null) {
                return false;
            }
            renderListField.setAccessible(true);
            Object renderList = renderListField.get(manager);
            if (renderList == null) {
                return false;
            }
            Field entriesField = null;
            for (Field field : renderList.getClass().getDeclaredFields()) {
                if (field.getName().equals("entries")) {
                    entriesField = field;
                    break;
                }
            }
            if (entriesField == null) {
                return false;
            }
            entriesField.setAccessible(true);
            Method getOriginX = null;
            Method getOriginZ = null;
            for (Method method : Class.forName("me.jellysquid.mods.sodium.client.render.chunk.RenderSection").getMethods()) {
                if (method.getName().equals("getOriginX") && method.getParameterCount() == 0) {
                    getOriginX = method;
                } else if (method.getName().equals("getOriginZ") && method.getParameterCount() == 0) {
                    getOriginZ = method;
                }
            }
            if (getOriginX == null || getOriginZ == null) {
                return false;
            }
            uo$chunkRenderListField = renderListField;
            uo$entriesField = entriesField;
            uo$getOriginX = getOriginX;
            uo$getOriginZ = getOriginZ;
            return true;
        } catch (Throwable throwable) {
            return false;
        }
    }
}
