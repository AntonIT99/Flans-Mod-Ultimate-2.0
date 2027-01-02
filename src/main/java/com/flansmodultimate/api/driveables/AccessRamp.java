/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.driveables;

import org.jetbrains.annotations.ApiStatus;

import net.minecraft.world.phys.Vec3;

/**
 * Where one walks into an aircraft, as its definition states with {@code AccessPoint}.
 *
 * @param foot
 *            where the ramp or ladder meets the ground, in world blocks
 * @param top
 *            where it meets the hull, in world blocks
 */
@ApiStatus.Experimental
public record AccessRamp(Vec3 foot, Vec3 top)
{}
