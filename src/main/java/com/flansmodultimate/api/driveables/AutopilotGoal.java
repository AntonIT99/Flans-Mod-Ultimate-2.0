/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.driveables;

import org.jetbrains.annotations.ApiStatus;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Where an autopilot flies an aircraft. Coordinates are in blocks. */
@ApiStatus.Experimental
public sealed interface AutopilotGoal
{
    /**
     * What the pilot reads on the display.
     *
     * @return the name of the goal
     */
    Component name();

    /**
     * Climb steeply until something takes the aircraft out of its dimension.
     *
     * @param name
     *            what the pilot reads on the display
     */
    @ApiStatus.Experimental
    record Climb(Component name) implements AutopilotGoal
    {}

    /**
     * Land as close to a point as there is room.
     *
     * @param x
     *            the point in the aircraft's dimension
     * @param z
     *            the point in the aircraft's dimension
     * @param name
     *            what the pilot reads on the display
     */
    @ApiStatus.Experimental
    record Land(double x, double z, Component name) implements AutopilotGoal
    {}

    /**
     * Land on the ground below, where the aircraft comes to a stop.
     *
     * @param name
     *            what the pilot reads on the display
     */
    @ApiStatus.Experimental
    record LandBelow(Component name) implements AutopilotGoal
    {}

    /**
     * Look for a landing place in the dimension below this one and dive towards it, until something takes the aircraft
     * there. The place stays reserved for the aircraft, so that {@link Land} leads to it afterwards.
     *
     * @param ground
     *            the dimension below
     * @param x
     *            the point to land at in that dimension
     * @param z
     *            the point to land at in that dimension
     * @param scale
     *            how many blocks of that dimension lie below one of this
     * @param border
     *            the height the aircraft leaves this dimension at
     * @param name
     *            what the pilot reads on the display
     */
    @ApiStatus.Experimental
    record Descend(ResourceKey<Level> ground, double x, double z, double scale, double border, Component name) implements AutopilotGoal
    {}

    /**
     * Turn the nose to a direction and keep it there until the autopilot is stopped. An aircraft in flight flies on.
     *
     * @param direction
     *            the direction, of any length but zero
     * @param name
     *            what the pilot reads on the display
     */
    @ApiStatus.Experimental
    record Turn(Vec3 direction, Component name) implements AutopilotGoal
    {}
}
