/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.outside;

import com.flansmodultimate.common.outside.OutsideViews;
import org.jetbrains.annotations.ApiStatus;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.util.Collection;

/**
 * Sends people in the rooms of a ship what goes on around it: driveables with their crews, shots, explosions, lightning and whoever else is
 * about. The rooms are in another dimension than the ship. {@code FlansOutsideScenes} of the client API draws it. Server thread only.
 */
@ApiStatus.Experimental
public final class FlansOutsideViews
{
    private FlansOutsideViews()
    {}

    /**
     * Shows the crew what is around the ship. Call it again at least every second for as long as they are in the rooms, since the view ends
     * two seconds after the last call. It follows the ship into another dimension by itself.
     *
     * @param ship
     *            what the rooms belong to; it is not shown itself
     * @param crew
     *            everybody in the rooms; whoever is missing is sent nothing more, and nobody ends the view at once
     * @param limits
     *            what is shown at most
     */
    public static void show(Entity ship, Collection<ServerPlayer> crew, OutsideLimits limits)
    {
        OutsideViews.show(ship, crew, limits);
    }
}
