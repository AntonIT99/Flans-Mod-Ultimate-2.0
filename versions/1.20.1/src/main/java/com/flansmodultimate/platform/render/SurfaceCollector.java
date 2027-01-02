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
    private float u;
    private float v;

    /** Called once per emitted vertex, in emission order. */
    public abstract void surfaceVertex(float x, float y, float z, float u, float v);

    /** Called once per emitted vertex with the way it faces, in emission order, before or after {@link #surfaceVertex}. */
    public void surfaceNormal(float x, float y, float z)
    {
        // Few readers of a surface need to know
    }

    @Override
    public final VertexConsumer vertex(double x, double y, double z)
    {
        this.x = (float) x;
        this.y = (float) y;
        this.z = (float) z;
        return this;
    }

    @Override
    public final VertexConsumer color(int red, int green, int blue, int alpha)
    {
        return this;
    }

    @Override
    public final VertexConsumer uv(float u, float v)
    {
        this.u = u;
        this.v = v;
        return this;
    }

    @Override
    public final VertexConsumer overlayCoords(int u, int v)
    {
        return this;
    }

    @Override
    public final VertexConsumer uv2(int u, int v)
    {
        return this;
    }

    @Override
    public final VertexConsumer normal(float x, float y, float z)
    {
        surfaceNormal(x, y, z);
        return this;
    }

    @Override
    public final void endVertex()
    {
        surfaceVertex(x, y, z, u, v);
    }

    @Override
    public final void defaultColor(int red, int green, int blue, int alpha)
    {
        // Colours are not collected.
    }

    @Override
    public final void unsetDefaultColor()
    {
        // Colours are not collected.
    }
}
