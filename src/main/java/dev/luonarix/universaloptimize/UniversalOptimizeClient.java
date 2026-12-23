package dev.luonarix.universaloptimize;

import dev.luonarix.universaloptimize.client.F3StatusOverlay;
import dev.luonarix.universaloptimize.client.LodTerrainRenderer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Điểm khởi động phía client: đăng ký overlay trạng thái F3 và lắng nghe reload resource
 * để xoá cache texture/mesh LoD khi resource pack thay đổi.
 */
public final class UniversalOptimizeClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        HudRenderCallback.EVENT.register(F3StatusOverlay::render);
        ClientTickEvents.END_CLIENT_TICK.register(LodTerrainRenderer::tick);
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override
            public ResourceLocation getFabricId() {
                return new ResourceLocation("universaloptimize", "lod_cache");
            }

            @Override
            public void onResourceManagerReload(ResourceManager resourceManager) {
                LodTerrainRenderer.reloadResources();
            }
        });
    }
}
