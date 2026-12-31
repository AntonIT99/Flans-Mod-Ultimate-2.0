/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.client.species;

import com.flansmodultimate.client.gui.centre.SpeciesLookScreen;
import com.flansmodultimate.client.model.SpeciesModels;
import com.flansmodultimate.common.species.SpeciesChoice;
import org.jetbrains.annotations.ApiStatus;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

import java.util.Optional;
import java.util.function.Consumer;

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
        return getSkin(entity, false);
    }

    /**
     * The skin the player model of an entity is drawn with, for either kind of arms. Render thread only.
     *
     * @param entity
     *            the entity being drawn
     * @param slimArms
     *            whether it is drawn with the model that has arms three pixels wide
     * @return a texture in the layout of that model; empty for a human with a skin of their own and for a species with a body of another
     *         shape
     */
    public static Optional<ResourceLocation> getSkin(LivingEntity entity, boolean slimArms)
    {
        return Optional.ofNullable(SpeciesModels.getSkin(entity, slimArms));
    }

    /**
     * Whether an entity should be drawn with the player model that has arms three pixels wide, as female bodies of some species are.
     *
     * @param entity
     *            the entity being drawn
     * @return false for every species without such a body
     */
    public static boolean hasSlimArms(LivingEntity entity)
    {
        return SpeciesModels.hasSlimArms(entity);
    }

    /**
     * Whether there is more to choose for a species than one of its looks: a male or a female body, the size, hair, clothes and the like.
     *
     * @param species
     *            a species, with or without a look
     * @return true when {@link #createLookScreen} has something to offer
     */
    public static boolean hasLookOptions(String species)
    {
        return SpeciesLookScreen.isOffered(SpeciesChoice.parse(species).findType());
    }

    /**
     * The screen that makes the look of someone within their species.
     *
     * @param parent
     *            the screen it goes back to
     * @param species
     *            the species with the look shown at first
     * @param onDone
     *            takes the species with the look that was made; not called when the player goes back without one
     * @return a new screen, to be opened by the caller
     */
    public static Screen createLookScreen(Screen parent, String species, Consumer<String> onDone)
    {
        return new SpeciesLookScreen(parent, SpeciesChoice.parse(species), null, made -> onDone.accept(made.text()));
    }
}
