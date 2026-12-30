/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.species;

import org.jetbrains.annotations.ApiStatus;

/**
 * Implemented by living entities of an addon that can be of a playable species. Size, hit boxes, body and traits such as
 * bleeding then follow the species, as they do for a player. Its health and speed are left to an entity that also has an
 * equipment policy, see {@link FlansSpecies#getHealthFactor}; every other mob gets them too.
 */
@ApiStatus.Experimental
public interface ISpeciesEntity
{
    /**
     * The species the entity has of its own, which counts while it wears no armour that is the body of another one. Called
     * several times a tick and a frame on both sides, also while the entity is being constructed; both sides have to answer
     * the same, so the entity has to save and synchronize it.
     *
     * @return a species as {@link FlansSpecies} writes it, such as {@code twilek/blue}; empty for a human
     */
    String flansmodultimateSpecies();
}
