/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.client.species;

import com.flansmodultimate.client.model.SpeciesModels;
import org.jetbrains.annotations.ApiStatus;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

import java.util.Optional;

/**
 * What a species changes about the way an entity is drawn. Flan's Mod adds the parts, proportions and bodies of species to every
 * entity drawn with the player model; only the texture of that model is up to its renderer. Client side.
 */
@ApiStatus.Experimental
public final class FlansSpeciesRender
{
    private FlansSpeciesRender()
    {}

    /**
     * The skin the player model of an entity is drawn with. Render thread only.
     *
     * @param entity
     *            the entity being drawn
     * @return a texture in the square player skin layout; empty for a human and for a species with a body of another shape
     */
    public static Optional<ResourceLocation> getSkin(LivingEntity entity)
    {
        return Optional.ofNullable(SpeciesModels.getSkin(entity));
    }
}
