/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.client.outside;

import com.flansmodultimate.client.outside.OutsideScene;
import org.jetbrains.annotations.ApiStatus;
import org.joml.Matrix4f;

import net.minecraft.world.entity.Entity;

import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Draws what {@code FlansOutsideViews} sends the player in the rooms of a ship, with the models, effects and sounds it has for players
 * outside. Client only, on the render thread.
 */
@ApiStatus.Experimental
public final class FlansOutsideScenes
{
    /** Things outside are drawn smaller and nearer by this, which looks the same. Whatever they stand on or behind has to be as well. */
    public static final float SCALE = OutsideScene.SCALE;

    private FlansOutsideScenes()
    {}

    /**
     * Sets what tells where the ship is. There is one for the whole game, so a later call replaces it. Call it while the client starts.
     *
     * @param outlook
     *            asked several times per frame; gives null while the player is in no such rooms or there is nothing outside
     */
    public static void setOutlook(Supplier<OutsideOutlook> outlook)
    {
        OutsideScene.setOutlook(outlook);
    }

    /** @return whether there is an entity of that kind outside to draw */
    public static boolean shows(Predicate<Entity> which)
    {
        return OutsideScene.shows(which);
    }

    /**
     * Draws the entities outside while the sky of the rooms is drawn, behind whatever the depth buffer already holds. Afterwards the depth
     * buffer holds them too, and blending, culling and the depth test are as the last thing drawn left them.
     *
     * @param view
     *            turns directions of the rooms into those of the screen
     * @param which
     *            picks the entities
     * @param effects
     *            whether to draw particles, trails and the like too, which takes one call per frame
     */
    public static void draw(Matrix4f view, OutsideHaze haze, Predicate<Entity> which, boolean effects)
    {
        OutsideScene.draw(view, haze, which, effects);
    }

    /** Lights up the sky outside for some ticks, as lightning does. */
    public static void flash(int ticks)
    {
        OutsideScene.flash(ticks);
    }

    /** @return the ticks for which lightning still lights up the sky outside, or 0 for players who turned such flashes off */
    public static float skyFlash()
    {
        return OutsideScene.skyFlash();
    }
}
