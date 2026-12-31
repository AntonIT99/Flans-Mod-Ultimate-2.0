/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.factions;

import org.jetbrains.annotations.ApiStatus;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.Set;

/**
 * A faction of a data pack as it stands now, with the changes operators made in this world. An unchangeable snapshot,
 * safe on any thread; ask {@link FlansFactions} again to see later changes.
 */
@ApiStatus.Experimental
@ApiStatus.NonExtendable
public interface IFlansFaction
{
    /** @return the id, from the name of its data file */
    ResourceLocation getId();

    /** @return the English name of its data file, the same in every language */
    String getName();

    /** @return the name to show to players, translated where the pack has a translation */
    Component getNameComponent();

    /** @return the colour as 0xRRGGBB */
    int getColour();

    /** @return the minutes before a player who left may swear allegiance again; 0 for none */
    int getRejoinMinutes();

    /** @return the ids of the known factions it is at war with */
    Set<ResourceLocation> getEnemies();

    /** @return the ids of the known factions it is allied with */
    Set<ResourceLocation> getAllies();

    /**
     * @param other
     *            the id of another faction
     * @return how the two stand toward each other; neutral for an unknown faction and for itself
     */
    default FactionRelation getRelation(ResourceLocation other)
    {
        if (getEnemies().contains(other))
            return FactionRelation.ENEMY;
        return getAllies().contains(other) ? FactionRelation.ALLIED : FactionRelation.NEUTRAL;
    }
}
