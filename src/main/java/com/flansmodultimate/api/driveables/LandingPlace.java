/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.driveables;

import org.jetbrains.annotations.ApiStatus;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * A place an aircraft can land on.
 *
 * @param dimension
 *            the dimension it is in
 * @param position
 *            the middle of the aircraft's stand, at the height its legs touch the ground, in blocks
 * @param heading
 *            Minecraft's yaw the nose points to when it stands there, in degrees
 * @param size
 *            diameter of the room it takes, in blocks
 */
@ApiStatus.Experimental
public record LandingPlace(ResourceKey<Level> dimension, Vec3 position, float heading, double size)
{}
