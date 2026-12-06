package com.flansmodultimate.common.teams;

import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ScoreboardTeamBridgeTest
{
    private static final ScoreboardTeamBridge.Side ALLIES = ScoreboardTeamBridge.Side.of("allies", Component.literal("Allies"), false);
    private static final ScoreboardTeamBridge.Side AXIS = ScoreboardTeamBridge.Side.of("axis", Component.literal("Axis"), false);

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void playersJoinTheTeamOfTheirSideAndLeaveItAfterTheRound()
    {
        Scoreboard scoreboard = new Scoreboard();
        ScoreboardTeamBridge bridge = new ScoreboardTeamBridge();

        bridge.sync(scoreboard, members("Ann", ALLIES, "Bob", AXIS, "Cid", null));
        assertEquals("flans_allies", teamOf(scoreboard, "Ann"));
        assertEquals("flans_axis", teamOf(scoreboard, "Bob"));
        assertNull(teamOf(scoreboard, "Cid"));
        PlayerTeam allies = scoreboard.getPlayerTeam("flans_allies");
        assertNotNull(allies);
        assertEquals("Allies", allies.getDisplayName().getString());
        assertFalse(allies.isAllowFriendlyFire());

        bridge.sync(scoreboard, members("Ann", AXIS, "Bob", AXIS, "Cid", null));
        assertEquals("flans_axis", teamOf(scoreboard, "Ann"));
        assertNull(scoreboard.getPlayerTeam("flans_allies"));

        bridge.sync(scoreboard, members("Ann", null, "Bob", null, "Cid", null));
        assertNull(teamOf(scoreboard, "Ann"));
        assertTrue(scoreboard.getPlayerTeams().isEmpty());
    }

    @Test
    void friendlyFireFollowsTheRound()
    {
        Scoreboard scoreboard = new Scoreboard();
        ScoreboardTeamBridge bridge = new ScoreboardTeamBridge();
        bridge.sync(scoreboard, members("Ann", ALLIES));
        bridge.sync(scoreboard, members("Ann", ScoreboardTeamBridge.Side.of("allies", Component.literal("Allies"), true)));
        PlayerTeam allies = scoreboard.getPlayerTeam("flans_allies");
        assertNotNull(allies);
        assertTrue(allies.isAllowFriendlyFire());
    }

    @Test
    void anotherScoreboardTeamIsRestoredAndNeverRemoved()
    {
        Scoreboard scoreboard = new Scoreboard();
        ScoreboardTeamBridge bridge = new ScoreboardTeamBridge();
        PlayerTeam builders = scoreboard.addPlayerTeam("builders");
        scoreboard.addPlayerToTeam("Ann", builders);
        scoreboard.addPlayerToTeam("Cid", builders);

        bridge.sync(scoreboard, members("Ann", ALLIES, "Cid", null));
        assertEquals("flans_allies", teamOf(scoreboard, "Ann"));
        assertEquals("builders", teamOf(scoreboard, "Cid"));

        bridge.sync(scoreboard, members("Ann", null, "Cid", null));
        assertEquals("builders", teamOf(scoreboard, "Ann"));
        assertNull(scoreboard.getPlayerTeam("flans_allies"));
    }

    /** A player who logged off mid-round and another mod's turret are not in the member list any more. */
    @Test
    void absentMembersStayWhileTheirSideFightsAndGoWithIt()
    {
        Scoreboard scoreboard = new Scoreboard();
        ScoreboardTeamBridge bridge = new ScoreboardTeamBridge();
        scoreboard.addPlayerToTeam("Ann", scoreboard.addPlayerTeam("builders"));
        bridge.sync(scoreboard, members("Ann", ALLIES, "Bob", ALLIES));
        PlayerTeam allies = scoreboard.getPlayerTeam("flans_allies");
        assertNotNull(allies);
        scoreboard.addPlayerToTeam("turret-uuid", allies);

        bridge.sync(scoreboard, members("Bob", ALLIES));
        assertEquals("flans_allies", teamOf(scoreboard, "Ann"));
        assertEquals("flans_allies", teamOf(scoreboard, "turret-uuid"));

        bridge.sync(scoreboard, members("Bob", null));
        assertEquals("builders", teamOf(scoreboard, "Ann"));
        assertNull(teamOf(scoreboard, "turret-uuid"));
        assertNull(scoreboard.getPlayerTeam("flans_allies"));
    }

    /** After a crash the mirrored teams are still in the saved scoreboard, with nothing remembered about them. */
    @Test
    void leftOverTeamsOfAnEarlierSessionAreCleared()
    {
        Scoreboard scoreboard = new Scoreboard();
        scoreboard.addPlayerToTeam("Ann", scoreboard.addPlayerTeam("flans_allies"));
        new ScoreboardTeamBridge().sync(scoreboard, members("Ann", null));
        assertNull(teamOf(scoreboard, "Ann"));
        assertTrue(scoreboard.getPlayerTeams().isEmpty());
    }

    private static Map<String, ScoreboardTeamBridge.Side> members(Object... pairs)
    {
        Map<String, ScoreboardTeamBridge.Side> members = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2)
            members.put((String)pairs[i], (ScoreboardTeamBridge.Side)pairs[i + 1]);
        return members;
    }

    private static String teamOf(Scoreboard scoreboard, String member)
    {
        PlayerTeam team = scoreboard.getPlayersTeam(member);
        return team == null ? null : team.getName();
    }
}
