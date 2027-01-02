/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.client;

import com.flansmodultimate.client.render.effects.GlowOverSky;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.ApiStatus;
import org.joml.Matrix4f;

import net.minecraft.client.Camera;

/**
 * Helps an addon that draws a sky of its own over the finished picture of a shader pack. Light such as the halo of a blaster
 * bolt or a hologram leaves no depth, so that sky covers it. Render thread.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
@ApiStatus.Experimental
public final class SkyGlow
{
    /**
     * Draws the light of entities and blocks that leaves no depth once more, without the shaders of the pack. Call it right after the
     * sky, with the state the sky was drawn with: the projection set, and a depth test that only lets places pass where there is
     * nothing but sky.
     *
     * @param view
     *            turns directions of the world into those of the camera
     * @param projection
     *            that of the world
     * @param camera
     *            the one the picture is seen from
     * @param partialTick
     *            how much of the present tick has passed, from 0 to 1
     */
    public static void drawAgain(Matrix4f view, Matrix4f projection, Camera camera, float partialTick)
    {
        GlowOverSky.draw(view, projection, camera, partialTick);
    }
}
