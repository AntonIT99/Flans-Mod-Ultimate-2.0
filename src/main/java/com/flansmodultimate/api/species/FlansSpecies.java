/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.species;

import com.flansmodultimate.api.entity.IBreathingEntity;
import com.flansmodultimate.api.teams.ArmourVariant;
import com.flansmodultimate.api.teams.IPlayerClass;
import com.flansmodultimate.common.species.BodyState;
import com.flansmodultimate.common.species.Breathing;
import com.flansmodultimate.common.species.Species;
import com.flansmodultimate.common.species.SpeciesApiSupport;
import com.flansmodultimate.common.species.SpeciesChoice;
import com.flansmodultimate.common.types.ArmourVariants;
import com.flansmodultimate.common.types.SpeciesType;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * The playable species of the installed content packs, and which one a living entity is.
 * <p>
 * A species is written as its short name, followed by a slash and its look where it has several: a skin, as in
 * {@code twilek/blue}, or the short name of the armour for a species whose body is worn, as in {@code droid/b1}. A name whose
 * content pack is missing counts as {@value #HUMAN}. Readable on either side after content loading.
 * </p>
 */
@ApiStatus.Experimental
public final class FlansSpecies
{
    /** The species of everyone who has no other. */
    public static final String HUMAN = SpeciesType.HUMAN;

    private FlansSpecies()
    {}

    /**
     * Every installed species. Humans are among them only while a content pack has skins for them, which are then their looks; one who
     * keeps their own skin is {@value #HUMAN}.
     *
     * @return the species by their short names, unmodifiable
     */
    public static List<PlayableSpecies> getAll()
    {
        return SpeciesApiSupport.all();
    }

    /**
     * What a living entity is now: the species of the armour it wears, else its own. Readable on either side.
     *
     * @param entity
     *            any living entity
     * @return the species with its look, or {@value #HUMAN}
     */
    public static String get(LivingEntity entity)
    {
        return SpeciesApiSupport.text(Species.of(entity));
    }

    /**
     * Whether two species are the same apart from their look.
     *
     * @param species
     *            a species, with or without a look
     * @param other
     *            another one
     * @return true for {@code twilek/blue} and {@code twilek/red}, for example
     */
    public static boolean isSameSpecies(String species, String other)
    {
        return SpeciesChoice.parse(species).species().equalsIgnoreCase(SpeciesChoice.parse(other).species());
    }

    /**
     * Draws what a species leaves open about the look within it: a male or a female body, hair, clothes and whatever else its content
     * pack offers. The size stays the usual one.
     *
     * @param species
     *            a species, with or without a look
     * @param female
     *            whether the body is female where the species has both, or null to draw that as well
     * @param random
     *            the source of the draw
     * @return the species with everything drawn; unchanged when it says how it looks, and for a species with nothing to choose
     */
    public static String withRandomLook(String species, @Nullable Boolean female, RandomSource random)
    {
        return SpeciesApiSupport.withRandomLook(SpeciesChoice.parse(species), female, random).text();
    }

    /**
     * Whether a species stands for a human with their own skin, as an empty one does.
     *
     * @param species
     *            a species, or an empty string
     * @return false for a human with one of the skins of {@link #getAll}, whose skin is not their own
     */
    public static boolean isHuman(String species)
    {
        return SpeciesChoice.parse(species).isHuman();
    }

    /**
     * The name of a species with that of its look, for players.
     *
     * @param species
     *            a species, with or without a look
     * @return the translated name; the short name when its content pack is missing
     */
    public static Component getDisplayName(String species)
    {
        return SpeciesChoice.parse(species).displayName();
    }

    /**
     * The name of the look alone, for lists of the looks of one species.
     *
     * @param species
     *            a species with a look
     * @return the name of the skin or the armour; that of the species when it names no look
     */
    public static Component getLookName(String species)
    {
        return SpeciesApiSupport.lookName(SpeciesChoice.parse(species));
    }

    /**
     * The armour an entity has to wear to be a species whose body is worn.
     *
     * @param species
     *            a species with its look, such as {@code droid/b1}
     * @return a new stack the caller owns; empty for every other species and when the armour is not installed
     */
    public static ItemStack createBody(String species)
    {
        return SpeciesApiSupport.createBody(SpeciesChoice.parse(species));
    }

    /**
     * Whether an item is the body of a species, so that whoever wears it becomes one.
     *
     * @param stack
     *            any stack
     * @return true for the armour of a droid, for example
     */
    public static boolean isBody(ItemStack stack)
    {
        return SpeciesApiSupport.isBody(stack);
    }

    /**
     * The species whoever wears an item becomes.
     *
     * @param stack
     *            any stack
     * @return the species with its look, such as {@code droid/b1}; empty for an item that is not the {@linkplain #isBody body} of one
     */
    public static String ofBody(ItemStack stack)
    {
        return SpeciesApiSupport.ofBody(stack);
    }

    /**
     * Whether a species runs out of air under water and in space.
     *
     * @param species
     *            a species, with or without its look
     * @return false for a droid, for example
     */
    public static boolean needsAir(String species)
    {
        return SpeciesApiSupport.needsAir(SpeciesChoice.parse(species));
    }

    /**
     * Whether a living entity runs out of air under water and in space: everyone does, except for those of a species that needs
     * none, the undead, the entity types of the tag {@code flansmodultimate:needs_no_air} and an {@link IBreathingEntity} that says
     * otherwise. Helmets, effects and closed vehicles are not considered. Readable on either side.
     *
     * @param entity
     *            any living entity
     * @return false for one that needs no air
     */
    public static boolean needsAir(LivingEntity entity)
    {
        return Breathing.needsAir(entity);
    }

    /**
     * How much more health the species of an entity has than a human. Flan's Mod gives it to players and mobs itself, but not to
     * an entity with an equipment policy, which decides its own statistics.
     *
     * @param entity
     *            any living entity
     * @return a factor, 1 for a human
     */
    public static float getHealthFactor(LivingEntity entity)
    {
        BodyState state = Species.of(entity);
        return state.species() == null ? 1F : state.species().getHealthModifier();
    }

    /**
     * How much faster the species of an entity walks than a human, for the same entities as {@link #getHealthFactor}.
     *
     * @param entity
     *            any living entity
     * @return a factor, 1 for a human
     */
    public static float getSpeedFactor(LivingEntity entity)
    {
        BodyState state = Species.of(entity);
        return state.species() == null ? 1F : state.species().getMoveSpeedModifier();
    }

    /**
     * How much taller the species of an entity is than a human.
     *
     * @param entity
     *            any living entity
     * @return a factor, 1 for a human
     */
    public static float getSizeFactor(LivingEntity entity)
    {
        return Species.of(entity).body().bodyScale();
    }

    /**
     * The species a uniform of a class names.
     *
     * @param uniform
     *            what {@link IPlayerClass#chooseUniform} returned
     * @return the species; empty when the uniform leaves it open
     */
    public static String ofUniform(String uniform)
    {
        SpeciesChoice named = ArmourVariants.speciesOf(uniform);
        return named == null ? "" : named.text();
    }

    /**
     * A uniform worn by another species. Whether the class has that species is not checked here; {@link IPlayerClass#chooseUniform}
     * drops one it does not have.
     *
     * @param uniform
     *            the {@link ArmourVariant#name()} of a variant, what {@link IPlayerClass#chooseUniform} returned, or an empty string
     * @param species
     *            one of {@link IPlayerClass#getSpeciesChoices}, or an empty string to leave it open
     * @return the uniform naming the species
     */
    public static String withSpecies(String uniform, String species)
    {
        return ArmourVariants.withSpecies(uniform, species.isBlank() ? null : SpeciesChoice.parse(species));
    }
}
