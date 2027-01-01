/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.teams;

import com.flansmodultimate.api.content.IContentType;
import com.flansmodultimate.api.species.FlansSpecies;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * A class of a {@link ITeam}: the loadout a player spawns with in the Teams game modes, and
 * optionally the skin worn while playing it. Read-only content data, reached through
 * {@link ITeam#getClasses()}. Readable on either side after content loading unless a method
 * says otherwise.
 */
@ApiStatus.Experimental
@ApiStatus.NonExtendable
public interface IPlayerClass extends IContentType
{
    /**
     * The armour piece the class names for a slot. A slot the class leaves open is filled by
     * {@link ITeam#getArmour(EquipmentSlot)}.
     *
     * @param slot
     *            one of the four armour slots
     * @return a new stack, empty when the class names nothing for the slot
     */
    ItemStack getArmour(EquipmentSlot slot);

    /**
     * Whether an empty class armour slot inherits the team's piece. Readable on either side.
     * Editor definitions may explicitly leave a slot empty instead.
     *
     * @param slot
     *            one of the four armour slots
     * @return true for normal legacy inheritance
     */
    default boolean usesTeamArmour(EquipmentSlot slot)
    {
        return true;
    }

    /**
     * The uniforms the class can be worn in, its usual one first. {@link #getArmour(EquipmentSlot)} is the usual one.
     * Readable on either side after content loading.
     *
     * @return the variants, unmodifiable; empty for a class with a single uniform
     */
    default List<ArmourVariant> getArmourVariants()
    {
        return List.of();
    }

    /**
     * The armour piece the class names for a slot in one of its uniforms.
     *
     * @param slot
     *            one of the four armour slots
     * @param variant
     *            the {@link ArmourVariant#name()} of a variant or what {@link #chooseUniform} returned; any other name gives the pieces
     *            common to all of them
     * @return a new stack, empty when the class names nothing for the slot
     */
    default ItemStack getArmour(EquipmentSlot slot, String variant)
    {
        return getArmour(slot);
    }

    /**
     * Whether an empty slot of one of the class's uniforms inherits the team's piece.
     *
     * @param slot
     *            one of the four armour slots
     * @param variant
     *            the {@link ArmourVariant#name()} of a variant or what {@link #chooseUniform} returned
     * @return false when the uniform leaves the slot empty on purpose
     */
    default boolean usesTeamArmour(EquipmentSlot slot, String variant)
    {
        return usesTeamArmour(slot);
    }

    /**
     * The uniform someone of the class puts on: the one they wish for, else one of the set their team is issued, else
     * any. For an entity that era restrictions apply to, use {@code IEraContext.chooseUniform} instead.
     *
     * <p>
     * A class can offer other pieces for a slot of a uniform. Those a wish names are kept if they fit. A wish without any,
     * together with a {@code random}, draws them, within what the definition lets soldiers combine. The species of the class work
     * the same way: one a wish names is kept, else a {@code random} draws one.
     * </p>
     *
     * @param wish
     *            the name of a variant or a set, without regard to case, a uniform this method returned, or an empty string
     * @param issued
     *            the {@link ITeam#getUniform()} of the team, or an empty string
     * @param random
     *            picks among the variants that are equally right, and pieces; null for the first variant with its own pieces
     * @return the {@link ArmourVariant#name()} of a variant, followed by the pieces that replace its own and the species; hand it on
     *         whole and use {@link ArmourVariant#nameOf} for the name. Empty for a class with a single uniform in its own pieces and no
     *         species
     */
    default String chooseUniform(String wish, String issued, @Nullable RandomSource random)
    {
        return "";
    }

    /**
     * Everything whoever takes the class can be, in the notation of {@link FlansSpecies}. One of them is drawn by
     * {@link #chooseUniform} and named in the uniform it returns. Readable on either side after content loading.
     *
     * @return the species with their looks in the order of the definition, unmodifiable; empty for a class that says nothing of
     *         species, whose wearers are human
     */
    default List<String> getSpeciesChoices()
    {
        return List.of();
    }

    /**
     * Builds the items the class hands out, in the order the definition lists them. Guns come
     * with the attachments the definition names and loaded with their default ammunition. Items
     * that are not loaded are left out.
     *
     * @return new stacks the caller owns
     */
    List<ItemStack> createStartingItems();

    /**
     * How many members of a team may use the class at once, by the limits its definition sets: a fixed number, a share of
     * the team rounded up, or the smaller of both. Readable on either side. This is the definition alone; for the round
     * being played, use {@link FlansTeams#getFreeClassSlots(ITeam, IPlayerClass, int)}.
     *
     * @param teamSize
     *            members of the team, which a share is measured against
     * @return the slots, or empty for a class without a limit
     */
    default OptionalInt getClassSlots(int teamSize)
    {
        return OptionalInt.empty();
    }

    /**
     * The horse a mounted class rides. Players of the class take the field on it once a round is live. Readable on either
     * side after content loading; items are resolved on each call, so call it after registration.
     *
     * @return the horse, or empty for a class on foot
     */
    default Optional<ClassHorse> getHorse()
    {
        return Optional.empty();
    }

    /**
     * The vehicle or aircraft a class brings along. Players of the class take the field at its controls once a round is live,
     * where there is room for it. Readable on either side after content loading.
     *
     * @return the short name of the vehicle, or empty for a class without one
     */
    default Optional<String> getMount()
    {
        return Optional.empty();
    }

    /**
     * The abilities the class grants, in the order of the slots they go into. In a round players of the class have these in
     * place of their own. Readable on either side after content loading.
     *
     * @return the abilities with the level each starts at, unmodifiable; empty for a class without any
     */
    default List<ClassAbility> getAbilities()
    {
        return List.of();
    }

    /**
     * Pack texture locations are resolved while client assets are read; editor-created classes
     * can also expose their explicit texture location on a dedicated server. The texture is not checked: it may be missing, and it may use either
     * the square player skin layout or the old 2:1 one.
     *
     * @return the first skin texture the class declares, or null when it declares none
     */
    @Nullable
    ResourceLocation getSkinOverrideTexture();

    /**
     * The available skins in definition order. Readable on either side after content loading;
     * pack texture locations are resolved on the client; editor-authored explicit references can also
     * be available on the server. Locations are not validated. The returned
     * list is unmodifiable. Players receive a random variant on each class application.
     *
     * @return all declared skins, or an empty list when none are declared
     */
    default List<SkinOverrideVariant> getSkinOverrideVariants()
    {
        ResourceLocation texture = getSkinOverrideTexture();
        return texture == null ? List.of() : List.of(new SkinOverrideVariant(texture.toString(), texture));
    }
}
