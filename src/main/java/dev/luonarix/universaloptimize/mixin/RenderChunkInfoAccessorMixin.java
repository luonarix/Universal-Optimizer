package dev.luonarix.universaloptimize.mixin;

import dev.luonarix.universaloptimize.LodRenderChunkInfoAccess;
import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * Truy cập RenderChunk bên trong LevelRenderer.RenderChunkInfo (lớp package-private)
 * để lọc các section xa khi LoD bật.
 */
@Mixin(targets = "net.minecraft.client.renderer.LevelRenderer$RenderChunkInfo")
public abstract class RenderChunkInfoAccessorMixin implements LodRenderChunkInfoAccess {
    @Shadow
    @Final
    private ChunkRenderDispatcher.RenderChunk chunk;

    @Override
    public ChunkRenderDispatcher.RenderChunk uo$getChunk() {
        return this.chunk;
    }
}
