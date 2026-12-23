package dev.luonarix.universaloptimize;

import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;

/**
 * Interface trợ giúp không nằm trong package mixin để lấy RenderChunk từ RenderChunkInfo
 * (lớp package-private của LevelRenderer) mà không cần truy cập trực tiếp.
 */
public interface LodRenderChunkInfoAccess {
    ChunkRenderDispatcher.RenderChunk uo$getChunk();
}
