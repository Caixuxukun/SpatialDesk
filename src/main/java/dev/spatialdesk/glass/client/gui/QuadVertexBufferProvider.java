package dev.spatialdesk.glass.client.gui;

import com.mojang.renderpearl.api.buffers.GpuBuffer;

public interface QuadVertexBufferProvider {
    GpuBuffer getQuadVertexBuffer();
}