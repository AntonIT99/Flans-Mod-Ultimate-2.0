/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.driveables;

import org.jetbrains.annotations.ApiStatus;

/** What a player wants of a driveable, asked of every {@link DriveableUseRule}. */
@ApiStatus.Experimental
public enum DriveableUse
{
    /** Take a seat other than the driver's, or repair it. */
    RIDE,
    /** Take the driver's seat, fly it from afar, or secure it to the ground. */
    DRIVE,
    /** Open its inventory, with cargo, ammunition and fuel. */
    CARGO,
    /** Pick it up as an item. */
    PICK_UP
}
