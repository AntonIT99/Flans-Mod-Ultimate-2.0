package com.flansmodultimate.platform.render;

import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * A {@link VertexConsumer} that only reads where each vertex lies and which part of the texture it shows. Subclasses
 * implement {@link #surfaceVertex}, which receives each vertex once in emission order, so they stay independent of
 * the version-specific vertex element methods.
 */
public abstract class SurfaceCollector implements VertexConsumer
{
    private float x;
    private float y;
    private float z;

    /** Called once per emitted vertex, in emission order. */
    public abstract void surfaceVertex(float x, float y, float z, float u, float v);

    /** Called once per emitted vertex with the way it faces, in emission order, before or after {@link #surfaceVertex}. */
    public void surfaceNormal(float x, float y, float z)
    {
        // Few readers of a surface need to know
    }

    @Override
    public final VertexConsumer addVertex(float x, float y, float z)
    {
        this.x = x;
        this.y = y;
        this.z = z;
        return this;
    }

    @Override
    public final VertexConsumer setColor(int red, int green, int blue, int alpha)
    {
        return this;
    }

    /** 1.21 vertices have no end call; the texture coordinate, set once after each position, completes what is read. */
    @Override
    public final VertexConsumer setUv(float u, float v)
    {
        surfaceVertex(x, y, z, u, v);
        return this;
    }

    @Override
    public final VertexConsumer setUv1(int u, int v)
    {
        return this;
    }

    @Override
    public final VertexConsumer setUv2(int u, int v)
    {
        return this;
    }

    @Override
    public final VertexConsumer setNormal(float x, float y, float z)
    {
        surfaceNormal(x, y, z);
        return this;
    }
}
