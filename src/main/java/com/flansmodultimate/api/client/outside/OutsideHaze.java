/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.client.outside;

import org.jetbrains.annotations.ApiStatus;

import net.minecraft.world.phys.Vec3;

/**
 * How far things outside are to be seen.
 *
 * @param start
 *            distance from which on they fade, in blocks
 * @param end
 *            distance at which they are gone, in blocks
 * @param color
 *            what they fade to, as red, green and blue from 0 to 1
 */
@ApiStatus.Experimental
public record OutsideHaze(float start, float end, Vec3 color)
{
    /** Nothing fades, as in space. */
    public static final OutsideHaze NONE = new OutsideHaze(1.0E6F, 2.0E6F, Vec3.ZERO);
}
