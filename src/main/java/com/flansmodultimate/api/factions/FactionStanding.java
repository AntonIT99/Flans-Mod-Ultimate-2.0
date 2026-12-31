/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.factions;

import org.jetbrains.annotations.ApiStatus;

/** How a faction treats a player because of the factions the player belongs to. */
@ApiStatus.Experimental
public enum FactionStanding
{
    /** The player is one of its own or belongs to an ally. */
    FRIENDLY,
    /** The player is left alone. */
    NEUTRAL,
    /** The player belongs to an enemy. */
    HOSTILE
}
