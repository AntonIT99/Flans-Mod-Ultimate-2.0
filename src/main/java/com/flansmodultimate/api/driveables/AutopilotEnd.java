/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.driveables;

import org.jetbrains.annotations.ApiStatus;

/** Why an autopilot stopped flying an aircraft. Unless it landed, the aircraft then hovers where it is. */
@ApiStatus.Experimental
public enum AutopilotEnd
{
    /** It reached its goal. */
    ARRIVED,
    /** A pilot used the controls. */
    TAKEN_OVER,
    /** A key, a button or another mod ended it. */
    STOPPED,
    /** Nobody is aboard any more. */
    ABANDONED,
    NO_FUEL,
    NO_ENGINE,
    /** The aircraft is so damaged that it falls, or something else holds it. */
    CANNOT_FLY,
    /** Something is in the way, or it came no closer for a while. */
    BLOCKED,
    /** The area ahead was not loaded in time. */
    NOT_LOADED,
    /** There is no room to land around the goal. */
    NO_PLACE
}
