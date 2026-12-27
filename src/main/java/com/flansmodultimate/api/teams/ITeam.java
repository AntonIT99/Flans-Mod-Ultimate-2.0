/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.teams;

import com.flansmodultimate.api.FlansModApi;
import com.flansmodultimate.api.content.IContentType;
import org.jetbrains.annotations.ApiStatus;

import net.minecraft.ChatFormatting;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Optional;

/**
 * A team a content pack defines for the Teams game modes: its colours, the armour every member
 * wears and the classes its players choose from. Read-only content data; who plays for a team
 * and its score belong to the running round and are not exposed here. Look teams up through
 * {@link FlansModApi#getTeams()}. Readable on either side after content loading.
 */
@ApiStatus.Experimental
@ApiStatus.NonExtendable
public interface ITeam extends IContentType
{
    /**
     * @return the team's colour as {@code 0xRRGGBB}
     */
    int getTeamColour();

    /**
     * @return the chat colour the team's name is written in
     */
    ChatFormatting getTextColour();

    /**
     * @return the team's classes in the order the definition lists them, immutable; a class that
     *         is not loaded is left out
     */
    @SuppressWarnings("java:S1452") // The implementation returns its own class type through this covariant list.
    List<? extends IPlayerClass> getClasses();

    /**
     * The armour the team issues for a slot, which a member wears unless the chosen class names
     * its own piece there.
     *
     * @param slot
     *            one of the four armour slots
     * @return a new stack, empty when the team issues nothing for the slot
     */
    ItemStack getArmour(EquipmentSlot slot);

    /**
     * The armour the team issues for a slot in one of its uniform sets.
     *
     * @param slot
     *            one of the four armour slots
     * @param set
     *            a set of {@link #getUniforms()}; any other name gives the team's usual armour
     * @return a new stack, empty when the team issues nothing for the slot
     */
    ItemStack getArmour(EquipmentSlot slot, String set);

    /**
     * The uniform sets the team can be issued: every {@link ArmourVariant#set()} of the team and its classes, the usual
     * one first. Readable on either side after content loading.
     *
     * @return the names of the sets, unmodifiable; empty for a team with a single uniform
     */
    List<String> getUniforms();

    /**
     * @return the uniform set this team is issued, or an empty string for the team itself, whose classes each wear
     *         their usual uniform
     */
    String getUniform();

    /**
     * @return the team behind a team issued a uniform set, or this team
     */
    ITeam getBase();

    /**
     * The team issued one of its uniform sets. Its short name is a reference such as {@code heer#camouflage}, which
     * {@link FlansModApi#getTeam(String)} resolves, and its classes are those that can be worn in the set. A round
     * tells it apart from the team in another uniform.
     *
     * @param set
     *            a set of {@link #getUniforms()}, without regard to case, or an empty string for the team itself
     * @return the dressed team, or empty for a set the team does not have
     */
    Optional<ITeam> withUniform(String set);
}
