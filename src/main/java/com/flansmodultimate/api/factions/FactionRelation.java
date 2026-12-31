/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.factions;

import org.jetbrains.annotations.ApiStatus;

/** How two factions stand toward each other. It always holds both ways. */
@ApiStatus.Experimental
public enum FactionRelation
{
    /** They fight on the same side: members of one are friends of the other. */
    ALLIED,
    /** They leave each other alone. */
    NEUTRAL,
    /** They are at war: nobody can swear allegiance to both. */
    ENEMY
}
