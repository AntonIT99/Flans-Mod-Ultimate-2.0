/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.client.outside;

import org.jetbrains.annotations.ApiStatus;
import org.joml.Quaternionf;

import net.minecraft.world.phys.Vec3;

/**
 * Where a ship is, how it lies and what weather it is in, as seen from its rooms.
 *
 * @param ship
 *            position of the ship in the world outside, in blocks
 * @param attitude
 *            turns directions outside into those of the rooms; not changed by anyone who reads it
 * @param middle
 *            the place in the rooms that belongs to the position of the ship
 * @param dayTime
 *            time of day outside, in ticks
 * @param rain
 *            strength of the rain outside, from 0 to 1
 * @param thunder
 *            strength of the thunderstorm outside, from 0 to 1
 */
@ApiStatus.Experimental
public record OutsideOutlook(Vec3 ship, Quaternionf attitude, Vec3 middle, long dayTime, float rain, float thunder)
{
    /** @return the place outside that somebody at a place in the rooms is at */
    public Vec3 toOutside(Vec3 place)
    {
        return ship.add(new Vec3(new Quaternionf(attitude).conjugate().transform(place.subtract(middle).toVector3f())));
    }

    /** @return the direction within the rooms in which a direction outside points */
    public Vec3 toRooms(Vec3 direction)
    {
        return new Vec3(attitude.transform(direction.toVector3f()));
    }
}
