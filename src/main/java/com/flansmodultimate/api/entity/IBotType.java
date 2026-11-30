/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.entity;

import com.flansmodultimate.api.FlansModApi;
import com.flansmodultimate.api.teams.IPlayerClass;
import org.jetbrains.annotations.ApiStatus;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * A soldier a content pack defines in its {@code bots} folder. Its item places an armed soldier that fights for the player
 * who placed it, or, for a hostile type, against everyone.
 * <p>
 * A bot type describes a look and a loadout the way a player class does, so it can be read as one: its armour, its skin
 * and {@link #createStartingItems()}. It belongs to no team, is never offered in the Teams game modes and is not listed
 * by {@link FlansModApi#getPlayerClasses()}; look bot types up through {@link FlansModApi#getBotTypes()}. Read-only
 * content data, readable on either side after content loading; the skin is only resolved on the client.
 */
@ApiStatus.Experimental
@ApiStatus.NonExtendable
public interface IBotType extends IPlayerClass
{
    /**
     * A bot type names its whole armour itself; a slot it leaves open stays empty.
     *
     * @param slot
     *            one of the four armour slots
     * @return false
     */
    @Override
    default boolean usesTeamArmour(EquipmentSlot slot)
    {
        return false;
    }

    /**
     * The common weapon, with a magazine loaded, followed by spare ammunition for it. A soldier the type's item places
     * may instead roll one of the type's rarer weapons, which this list leaves out.
     *
     * @return new stacks the caller owns; empty when the type names no weapon that is loaded
     */
    @Override
    List<ItemStack> createStartingItems();

    /**
     * @return whether soldiers of this type attack everyone, players who place them included, except soldiers of other
     *         hostile types; such soldiers have no owner
     */
    boolean isHostile();

    /**
     * @return the soldier's maximum health, in health points (two per heart)
     */
    double getMaxHealth();

    /**
     * @return the value of the soldier's movement speed attribute, in the attribute's own units
     */
    double getMovementSpeed();

    /**
     * @return the soldier's knockback resistance, from 0 for none to 1 for complete
     */
    double getKnockbackResistance();

    /**
     * The soldier's own protection, besides the armour pieces it wears. A covered round with less penetration than
     * the rating deals reduced damage, or none at all.
     *
     * @return the protection rating, compared with a round's penetration in millimetres
     */
    float getArmorRating();

    /**
     * @return the chance, from 0 to 1, that a round striking the soldier meets its {@link #getArmorRating()}
     */
    float getArmorCoverage();

    /**
     * How well the soldier shoots, from 1 to 300: a higher value aims more accurately and hesitates less before the first
     * shot at a new target.
     *
     * @return the authored intelligence level
     */
    float getIntelligence();
}
