/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.driveables;

import org.jetbrains.annotations.ApiStatus;

/** What an aircraft that can hover begins to do on its way between the ground, its hover and free flight. */
@ApiStatus.Experimental
public enum HoverManoeuvre
{
    /** It rises from the ground, flown by a pilot or by its autopilot. */
    TAKEOFF,
    /** It leaves its hover and gathers speed. */
    FLY_AWAY,
    /** It brakes from flight until it hovers. */
    APPROACH,
    /** It hovers and sinks to the ground, which is no further away than its definition says. */
    LANDING
}
