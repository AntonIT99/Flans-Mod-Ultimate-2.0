package com.wolffsmod.npcs.teams;

import com.flansmodultimate.api.teams.IPlayerClass;
import com.flansmodultimate.api.teams.ITeam;

import java.util.Optional;
import java.util.OptionalInt;

/**
 * The limits a team's classes set themselves, which bots obey as players do. Every soldier of the team counts, whichever
 * way it was fielded, and so do those waiting to respawn; in a Teams round, players using a class take its slots first.
 * Vehicle crews are not counted. The caps an operator sets for automatically assigned infantry come on top. Server thread.
 *
 * @param size
 *            soldiers the team fields, which limits by a share of the team are measured against
 */
record BotClassLimits(BotBattle battle, ITeam team, int size)
{
    /** The limits for soldiers about to join those the team already fields. */
    static BotClassLimits joining(BotBattle battle, ITeam team, int soldiers)
    {
        return new BotClassLimits(battle, team, (int) battle.getSlots().values().stream().filter(slot -> counts(slot, team)).count() + soldiers);
    }

    /** The limits for a team whose loose infantry is being brought to a target, beside its other soldiers. */
    static BotClassLimits ofInfantry(BotBattle battle, ITeam team, int target)
    {
        return new BotClassLimits(battle, team, (int) battle.getSlots().values().stream().filter(slot -> counts(slot, team) && slot.getSource() != BotSlot.Source.INFANTRY).count() + target);
    }

    /** Whether one more soldier may take a class. */
    boolean hasSlot(String playerClass)
    {
        OptionalInt slots = slots(playerClass);
        return slots.isEmpty() || fielded(playerClass) < slots.getAsInt();
    }

    /** Whether more soldiers have a class than its limit leaves them, as after a player took it. */
    boolean isExceeded(String playerClass)
    {
        OptionalInt slots = slots(playerClass);
        return slots.isPresent() && fielded(playerClass) > slots.getAsInt();
    }

    /** Whether a class limits itself at all in this battle. */
    boolean isLimited(String playerClass)
    {
        return slots(playerClass).isPresent();
    }

    private OptionalInt slots(String playerClass)
    {
        Optional<IPlayerClass> found = team.getClasses().stream().filter(candidate -> candidate.getShortName().equals(playerClass)).findFirst().map(IPlayerClass.class::cast);
        return found.isEmpty() ? OptionalInt.empty() : battle.getGround().classSlots(team, found.get(), size);
    }

    private long fielded(String playerClass)
    {
        return battle.getSlots().values().stream().filter(slot -> counts(slot, team) && slot.getRole().equals(playerClass)).count();
    }

    private static boolean counts(BotSlot slot, ITeam team)
    {
        return !slot.isRetired() && !slot.isVehicle() && slot.getTeam().equals(team.getShortName());
    }
}
