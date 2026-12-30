/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.species;

import org.jetbrains.annotations.ApiStatus;

import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * A species a content pack defines.
 *
 * @param name
 *            its unique short name
 * @param displayName
 *            its name for players, translated where the content pack has a translation
 * @param worn
 *            whether the body of the species is a worn piece of armour, as that of a droid is
 * @param choices
 *            everything an entity of the species can be, in the notation of {@link FlansSpecies}: one for each skin, or one for
 *            each armour that is a body of it. Unmodifiable; empty for a worn species whose armour is not installed
 */
@ApiStatus.Experimental
public record PlayableSpecies(String name, Component displayName, boolean worn, List<String> choices)
{
    /** Keeps an unmodifiable copy of the choices. */
    public PlayableSpecies
    {
        choices = List.copyOf(choices);
    }
}
