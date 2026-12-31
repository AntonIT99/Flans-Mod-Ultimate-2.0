/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.world;

import com.flansmodultimate.content.WorldAdditionRegistry;
import org.jetbrains.annotations.ApiStatus;

/**
 * Lets players choose for each world whether it gets the dimensions of a mod. A world with them cannot be opened without the mod,
 * so nobody should get them unasked. The command {@code /flansmodultimate dimensions} adds them later or removes them again.
 */
@ApiStatus.Experimental
public final class WorldAdditions
{
    private WorldAdditions()
    {}

    /**
     * Adds a switch to the screen shown before a world is created, and once before an older world without these dimensions is
     * opened. Call it in the constructor of a mod, on both sides; whether that mod loads before or after Flan's Mod Ultimate
     * makes no difference.
     *
     * @throws IllegalArgumentException
     *             if something is registered with this id already
     */
    public static void register(WorldAddition addition)
    {
        WorldAdditionRegistry.register(addition);
    }
}
