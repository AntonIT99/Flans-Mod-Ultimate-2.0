package com.flansmodultimate.common.teams;

import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Mirrors the sides of the running round onto vanilla scoreboard teams, which is where other mods look for
 * friend and foe. Allied teams share one scoreboard team, as the scoreboard knows no alliances. Scoreboard
 * teams of its own are recognised by their name, so nothing is left behind after a crash or a restart.
 */
final class ScoreboardTeamBridge
{
    static final String PREFIX = "flans_";

    /** The scoreboard team each member was taken out of, to put them back when their side is gone. */
    private final Map<String, String> displaced = new HashMap<>();

    /** A side of the round as the scoreboard shows it. */
    record Side(String name, Component displayName, boolean friendlyFire)
    {
        static Side of(String leaderShortName, Component displayName, boolean friendlyFire)
        {
            return new Side(PREFIX + leaderShortName, displayName, friendlyFire);
        }
    }

    /**
     * Brings the scoreboard in line with the round.
     *
     * @param members
     *            every online player by scoreboard name, with the side they fight for or null for none
     */
    void sync(Scoreboard scoreboard, Map<String, Side> members)
    {
        Set<String> active = new HashSet<>();
        for (Map.Entry<String, Side> entry : members.entrySet())
        {
            Side side = entry.getValue();
            if (side == null)
                release(scoreboard, entry.getKey());
            else
            {
                active.add(side.name());
                join(scoreboard, entry.getKey(), side);
            }
        }
        for (PlayerTeam team : List.copyOf(scoreboard.getPlayerTeams()))
            if (isOwn(team) && !active.contains(team.getName()))
                dissolve(scoreboard, team);
    }

    private void join(Scoreboard scoreboard, String member, Side side)
    {
        PlayerTeam team = scoreboard.getPlayerTeam(side.name());
        if (team == null)
            team = scoreboard.addPlayerTeam(side.name());
        // The setters broadcast to every client, so they are only called for a change.
        if (!team.getDisplayName().equals(side.displayName()))
            team.setDisplayName(side.displayName());
        if (team.isAllowFriendlyFire() != side.friendlyFire())
            team.setAllowFriendlyFire(side.friendlyFire());

        PlayerTeam current = scoreboard.getPlayersTeam(member);
        if (current == team)
            return;
        if (current != null && !isOwn(current))
            displaced.put(member, current.getName());
        scoreboard.addPlayerToTeam(member, team);
    }

    /** Takes a member out of a mirrored team; a team somebody else put them in is theirs to keep. */
    private void release(Scoreboard scoreboard, String member)
    {
        PlayerTeam current = scoreboard.getPlayersTeam(member);
        String previous = displaced.remove(member);
        if (current == null || !isOwn(current))
            return;
        PlayerTeam restored = previous == null ? null : scoreboard.getPlayerTeam(previous);
        if (restored != null)
            scoreboard.addPlayerToTeam(member, restored);
        else
            scoreboard.removePlayerFromTeam(member, current);
    }

    /** Removes a team no side uses any more, together with the absent players and other mods' entities still in it. */
    private void dissolve(Scoreboard scoreboard, PlayerTeam team)
    {
        for (String member : List.copyOf(team.getPlayers()))
            release(scoreboard, member);
        scoreboard.removePlayerTeam(team);
    }

    void clear()
    {
        displaced.clear();
    }

    private static boolean isOwn(PlayerTeam team)
    {
        return team.getName().startsWith(PREFIX);
    }
}
