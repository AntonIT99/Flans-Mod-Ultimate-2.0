/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.teams;

import org.jetbrains.annotations.ApiStatus;

/**
 * An ability an {@link IPlayerClass} grants. Readable on either side.
 *
 * @param ability
 *            the short name of the ability
 * @param level
 *            the level it starts a life at, 1 or more
 */
@ApiStatus.Experimental
public record ClassAbility(String ability, int level)
{}
