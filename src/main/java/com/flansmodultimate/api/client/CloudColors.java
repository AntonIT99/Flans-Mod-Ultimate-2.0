/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.client;

import com.flansmodultimate.client.render.CloudTints;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.ApiStatus;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;

import java.util.function.BiFunction;

/** Lets an addon colour Minecraft's clouds in its dimensions. Render mods that draw clouds of their own may ignore it. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
@ApiStatus.Experimental
public final class CloudColors
{
    /**
     * Register it once while the client loads.
     *
     * @param tint
     *            gets the world and the colour of its clouds for the time and weather, red, green and blue from 0 to 1, and returns
     *            the colour to draw them in: the same one where the addon has no say. Called every frame on the render thread
     */
    public static void addTint(BiFunction<ClientLevel, Vec3, Vec3> tint)
    {
        CloudTints.register(tint);
    }
}
