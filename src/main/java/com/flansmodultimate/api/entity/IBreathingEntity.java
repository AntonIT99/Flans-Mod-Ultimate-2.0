/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.entity;

import com.flansmodultimate.api.species.FlansSpecies;
import org.jetbrains.annotations.ApiStatus;

/** Implemented by living entities of an addon that decide themselves whether they need air, such as NPCs with a setting for it. */
@ApiStatus.Experimental
public interface IBreathingEntity
{
    /**
     * Whether the entity runs out of air under water and in space. The answer stands above its species and entity type, see
     * {@link FlansSpecies#needsAir(net.minecraft.world.entity.LivingEntity)}. Asked on both sides, up to several times a tick, and
     * both have to answer the same.
     *
     * @return false for one that needs no air
     */
    boolean flansmodultimateNeedsAir();
}
