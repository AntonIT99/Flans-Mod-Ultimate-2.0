/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.driveables;

import org.jetbrains.annotations.ApiStatus;

import net.minecraft.world.phys.Vec3;

/**
 * How a driveable moves at a moment, so that an addon can stop it and let it go on somewhere else.
 *
 * @param velocity
 *            velocity in blocks per tick, not limited to what the game saves for an entity
 * @param yaw
 *            heading in degrees, as the driveable counts it
 * @param pitch
 *            pitch in degrees, as the driveable counts it: negative with the nose up
 * @param roll
 *            roll in degrees, 0 when level
 * @param throttle
 *            throttle lever, from -1 to 1
 * @param hovering
 *            whether it is an aircraft that hovers
 */
@ApiStatus.Experimental
public record DriveableMotion(Vec3 velocity, float yaw, float pitch, float roll, float throttle, boolean hovering)
{}
