/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.factions;

import org.jetbrains.annotations.ApiStatus;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.Optional;

/**
 * Hears of changes to factions and may refuse players an allegiance. Register one with
 * {@link FlansFactions#addListener}. Every method is called on the server thread; a listener that throws is logged and
 * skipped.
 */
@ApiStatus.Experimental
public interface IFactionsListener
{
    /**
     * The factions were loaded, once the server has started and after every reload of the data packs, or an operator
     * changed a relation, a colour or a waiting time. Not called for memberships.
     *
     * @param server
     *            the running server
     */
    default void factionsChanged(MinecraftServer server)
    {}

    /**
     * Asked before a player swears allegiance by their own choice, after the factions' own rules have been met.
     *
     * @param player
     *            the player
     * @param faction
     *            the faction they want to join
     * @return the reason to tell the player when the listener refuses, or empty when it does not mind
     */
    default Optional<Component> refuse(ServerPlayer player, IFlansFaction faction)
    {
        return Optional.empty();
    }

    /**
     * A player left a faction by their own choice, not through an operator.
     *
     * @param player
     *            the player
     * @param faction
     *            the faction they left
     */
    default void left(ServerPlayer player, IFlansFaction faction)
    {}
}
