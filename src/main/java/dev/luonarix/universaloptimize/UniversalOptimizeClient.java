package dev.luonarix.universaloptimize;

import dev.luonarix.universaloptimize.client.F3StatusOverlay;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;

/**
 * Điểm khởi động phía client: đăng ký overlay trạng thái hiển thị khi mở F3.
 */
public final class UniversalOptimizeClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        HudRenderCallback.EVENT.register(F3StatusOverlay::render);
    }
}
