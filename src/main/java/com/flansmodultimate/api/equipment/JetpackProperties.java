/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.equipment;

import org.jetbrains.annotations.ApiStatus;

/**
 * What the jetpack of an armor piece can do.
 *
 * @param climbSpeed
 *            fastest climb in blocks per second
 * @param flightSpeed
 *            fastest level flight in blocks per second
 * @param thrust
 *            lift as a multiple of gravity; above 1 the wearer climbs
 * @param fuelSeconds
 *            seconds of thrust in a full tank
 * @param rechargeSeconds
 *            seconds on the ground that fill an empty tank
 */
@ApiStatus.Experimental
public record JetpackProperties(double climbSpeed, double flightSpeed, double thrust, double fuelSeconds, double rechargeSeconds)
{}
