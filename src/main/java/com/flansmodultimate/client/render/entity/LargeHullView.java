package com.flansmodultimate.client.render.entity;

import com.flansmodultimate.client.distant.DistantContactsClient;
import com.flansmodultimate.client.distant.DistantHorizonsClient;
import com.flansmodultimate.client.outside.OutsideScene;
import com.flansmodultimate.common.driveables.collision.DriveableSearch;
import com.flansmodultimate.common.entity.Driveable;
import com.mojang.blaze3d.systems.RenderSystem;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;

/**
 * Shows hulls that begin close to the player and end far beyond the last chunk. Without this the far clip plane would cut them
 * off, and the fog at the end of the chunks would hide all of them that lies behind it. Render thread.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class LargeHullView
{
    /** Room behind the farthest point of a hull, in blocks. */
    private static final float FAR_MARGIN = 32F;

    /** The distance of the far clip plane that shows every large hull whole, at least the given one. */
    public static float farPlane(float far)
    {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null)
            return far;
        Vec3 camera = minecraft.gameRenderer.getMainCamera().getPosition();
        float farthest = far;
        float model = DistantContactsClient.farthestModel(camera);
        if (model > 0F)
            farthest = Math.max(farthest, model + FAR_MARGIN);
        for (Driveable driveable : DriveableSearch.largeHulls(level))
            farthest = Math.max(farthest, (float) driveable.position().distanceTo(camera) + driveable.getConfigType().getHullReach() + FAR_MARGIN);
        return farthest;
    }

    /**
     * Draws a large hull under a haze that begins at the camera and thickens slowly up to the distance at which aircraft stop
     * being shown, in place of the fog that ends with the chunks. Fog that is closer than that, as under water, is left alone.
     */
    static void renderInHaze(MultiBufferSource buffer, Runnable render)
    {
        if (!isHazeClearer())
        {
            render.run();
            return;
        }
        // Shader mods, also with their shaders off, and glowing entities hand over a wrapper, behind which is the game's own buffer
        MultiBufferSource.BufferSource buffers = buffer instanceof MultiBufferSource.BufferSource own ? own : Minecraft.getInstance().renderBuffers().bufferSource();
        // What was drawn before keeps its own fog, which the buffered geometry only takes when it is flushed
        buffers.endBatch();
        inHaze(() -> {
            render.run();
            buffers.endBatch();
        });
    }

    /** Runs a draw call in the haze of {@link #renderInHaze}, which leaves closer fog alone as that does. */
    public static void inHaze(Runnable draw)
    {
        if (!isHazeClearer())
        {
            draw.run();
            return;
        }
        float start = RenderSystem.getShaderFogStart();
        float end = RenderSystem.getShaderFogEnd();
        try
        {
            RenderSystem.setShaderFogStart(0F);
            RenderSystem.setShaderFogEnd((float) DistantHorizonsClient.aircraftRange());
            draw.run();
        }
        finally
        {
            RenderSystem.setShaderFogStart(start);
            RenderSystem.setShaderFogEnd(end);
        }
    }

    private static boolean isHazeClearer()
    {
        // What is seen through the windows of a ship has the haze of where the ship is, at a scale of its own.
        if (OutsideScene.isActive())
            return false;
        float end = RenderSystem.getShaderFogEnd();
        return end >= DistantHorizonsClient.handoffDistance() && DistantHorizonsClient.aircraftRange() > end;
    }

    /** @return whether the place is at a large hull, so that fire and smoke there must be seen as far as the hull is */
    public static boolean isAtLargeHull(ClientLevel level, double x, double y, double z)
    {
        for (Driveable driveable : DriveableSearch.largeHulls(level))
        {
            double reach = driveable.getConfigType().getHullReach() + FAR_MARGIN;
            if (driveable.distanceToSqr(x, y, z) < reach * reach)
                return true;
        }
        return false;
    }
}
