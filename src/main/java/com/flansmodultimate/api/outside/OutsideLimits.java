/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.outside;

import org.jetbrains.annotations.ApiStatus;

/**
 * How much of the world around a ship the people in its rooms are sent. Ranges are in blocks and count from the hulls of large ships;
 * 0 shows nothing of that kind.
 *
 * @param driveableRange
 *            how far away vehicles, planes and ships still show
 * @param driveables
 *            how many of those at most, the nearest first
 * @param otherRange
 *            how far away players, NPCs and animals on foot still show
 * @param others
 *            how many of those at most, the nearest first
 * @param shotRange
 *            how far away shots and lightning still show
 * @param effects
 *            whether explosions, particles and sounds outside are passed on
 */
@ApiStatus.Experimental
public record OutsideLimits(int driveableRange, int driveables, int otherRange, int others, int shotRange, boolean effects)
{}
