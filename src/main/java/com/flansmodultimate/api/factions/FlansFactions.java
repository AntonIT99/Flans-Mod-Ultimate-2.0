/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.factions;

import com.flansmodultimate.common.factions.FactionAllegiance;
import com.flansmodultimate.common.factions.Factions;
import org.jetbrains.annotations.ApiStatus;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;

/**
 * Entry point to the factions players swear allegiance to. Data packs and mods bring them as files in
 * {@code data/<namespace>/flan_factions}. A player may belong to several, as long as no two of them are at war with each
 * other; who belongs to none is neutral.
 *
 * <p>
 * The factions themselves are known on the server only, from its start on, and may be read on any thread. Everything that
 * takes a server or a player is for the server thread.
 * </p>
 */
@ApiStatus.Experimental
public final class FlansFactions
{
    private FlansFactions()
    {}

    /** @return every faction, by id; empty while no server runs */
    public static List<IFlansFaction> getFactions()
    {
        return Factions.all();
    }

    /**
     * @param id
     *            the id of a faction
     * @return the faction, or empty when no data pack has it
     */
    public static Optional<IFlansFaction> getFaction(ResourceLocation id)
    {
        return Factions.find(id);
    }

    /**
     * Changes how two factions stand toward each other, for this world. Members of both who can no longer serve both are
     * told to choose.
     *
     * @param server
     *            the running server
     * @param faction
     *            the id of a known faction
     * @param other
     *            the id of another known faction
     * @param relation
     *            the new relation
     */
    public static void setRelation(MinecraftServer server, ResourceLocation faction, ResourceLocation other, FactionRelation relation)
    {
        Factions.setRelation(server, faction, other, relation);
    }

    /**
     * Changes the colour of a faction, for this world.
     *
     * @param server
     *            the running server
     * @param faction
     *            the id of a known faction
     * @param colour
     *            the colour as 0xRRGGBB
     */
    public static void setColour(MinecraftServer server, ResourceLocation faction, int colour)
    {
        Factions.setColour(server, faction, colour);
    }

    /**
     * Changes how long a player who left a faction has to wait to join it again, for this world.
     *
     * @param server
     *            the running server
     * @param faction
     *            the id of a known faction
     * @param minutes
     *            the minutes; 0 for none
     */
    public static void setRejoinMinutes(MinecraftServer server, ResourceLocation faction, int minutes)
    {
        Factions.setRejoinMinutes(server, faction, minutes);
    }

    /**
     * @param server
     *            the running server
     * @param player
     *            the id of a player, online or not
     * @return the ids of the known factions the player belongs to
     */
    public static Set<ResourceLocation> getMemberships(MinecraftServer server, UUID player)
    {
        return FactionAllegiance.of(server, player);
    }

    /**
     * @param server
     *            the running server
     * @param faction
     *            the id of a faction
     * @return how many players belong to it, online or not
     */
    public static int countMembers(MinecraftServer server, ResourceLocation faction)
    {
        return FactionAllegiance.count(server, faction);
    }

    /**
     * @param server
     *            the running server
     * @param player
     *            the id of a player
     * @param faction
     *            the id of a faction
     * @return the game ticks since the player last left it, or empty if they never did
     */
    public static OptionalLong ticksSinceLeft(MinecraftServer server, UUID player, ResourceLocation faction)
    {
        return FactionAllegiance.ticksSinceLeft(server, player, faction);
    }

    /**
     * Swears a player to a faction by their own choice, as its rules allow: not twice, not while they belong to an enemy of
     * it, not too soon after leaving it, and not while an {@link IFactionsListener} refuses.
     *
     * @param player
     *            the player
     * @param faction
     *            the id of a known faction
     * @return why it cannot be done, or empty when the player belongs to it now
     */
    public static Optional<Component> join(ServerPlayer player, ResourceLocation faction)
    {
        return FactionAllegiance.join(player, faction);
    }

    /**
     * Takes a player out of a faction by their own choice, which starts the waiting time before they may join it again.
     *
     * @param player
     *            the player
     * @param faction
     *            the id of a faction
     * @return whether they belonged to it
     */
    public static boolean leave(ServerPlayer player, ResourceLocation faction)
    {
        return FactionAllegiance.leave(player, faction);
    }

    /**
     * Makes a player a member of a faction or not, whatever its rules and without consequences, as an operator does.
     *
     * @param server
     *            the running server
     * @param player
     *            the id of a player, online or not
     * @param faction
     *            the id of a known faction
     * @param member
     *            whether the player shall belong to it
     */
    public static void setMember(MinecraftServer server, UUID player, ResourceLocation faction, boolean member)
    {
        FactionAllegiance.set(server, player, faction, member);
    }

    /**
     * Notes that a faction threw a player out, which starts the waiting time as leaving does.
     *
     * @param server
     *            the running server
     * @param player
     *            the id of a player, online or not
     * @param faction
     *            the id of a faction
     */
    public static void expel(MinecraftServer server, UUID player, ResourceLocation faction)
    {
        FactionAllegiance.expel(server, player, faction);
    }

    /**
     * How a faction treats a player because of their allegiances. One of its own is a friend, unless they also belong to an
     * enemy of it, which makes them neutral until they choose. Otherwise a member of an enemy is an enemy, a member of an
     * ally is a friend, and anybody else is neutral.
     *
     * @param server
     *            the running server
     * @param player
     *            the id of a player, online or not
     * @param faction
     *            the id of a faction
     * @return the standing; neutral with an unknown faction
     */
    public static FactionStanding getStanding(MinecraftServer server, UUID player, ResourceLocation faction)
    {
        return FactionAllegiance.standing(server, player, faction);
    }

    /**
     * Adds a listener. Register once, during mod setup.
     *
     * @param listener
     *            the listener
     */
    public static void addListener(IFactionsListener listener)
    {
        Factions.addListener(listener);
    }
}
