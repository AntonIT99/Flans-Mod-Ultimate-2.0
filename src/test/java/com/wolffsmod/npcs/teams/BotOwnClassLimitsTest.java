package com.wolffsmod.npcs.teams;

import com.flansmodultimate.api.teams.IPlayerClass;
import com.flansmodultimate.api.teams.ITeam;
import org.junit.jupiter.api.Test;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.players.PlayerList;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

/** Bots keep to the limits classes set themselves, on top of the caps of the bot settings. */
class BotOwnClassLimitsTest
{
    private static final String RIFLEMAN = "rifleman";
    private static final String VADER = "vader";

    @Test
    void looseInfantryFillsUpWithOtherClasses()
    {
        Fixture fixture = new Fixture();
        fixture.slots.put(VADER, 1);
        fixture.force.setCount(10);
        fixture.upkeep();
        assertEquals(Map.of(RIFLEMAN, 9L, VADER, 1L), fixture.fielded());
        fixture.upkeep();
        assertEquals(Map.of(RIFLEMAN, 9L, VADER, 1L), fixture.fielded(), "a bot waiting to respawn keeps its slot");
    }

    @Test
    void theSmallerOfTheOwnLimitAndTheOperatorsCapWins()
    {
        Fixture fixture = new Fixture();
        fixture.slots.put(VADER, 3);
        fixture.force.setCount(10);
        fixture.force.getClassLimits().put(VADER, new BotSettings.ClassLimit(2, -1F));
        fixture.upkeep();
        assertEquals(2L, fixture.fielded().get(VADER));
        fixture.slots.put(VADER, 1);
        fixture.upkeep();
        assertEquals(1L, fixture.fielded().get(VADER));
        assertEquals(9L, fixture.fielded().get(RIFLEMAN));
    }

    @Test
    void aLivingBotKeepsAClassAPlayerTookAndChangesItOnceFallen()
    {
        Fixture fixture = new Fixture();
        fixture.slots.put(VADER, 1);
        fixture.force.setCount(4);
        fixture.upkeep();
        BotSlot vader = fixture.battle.getSlots().values().stream().filter(slot -> slot.getRole().equals(VADER)).findFirst().orElseThrow();
        vader.setQueued(false);
        vader.setEntity(UUID.randomUUID());
        vader.setName("Darth Vader");
        fixture.slots.put(VADER, 0);
        fixture.upkeep();
        assertEquals(VADER, vader.getRole());
        assertFalse(vader.isRetired());
        vader.setEntity(null);
        vader.setRespawnAt(1000L);
        fixture.upkeep();
        assertEquals(RIFLEMAN, vader.getRole());
        assertEquals("", vader.getName());
        assertEquals(1000L, vader.getRespawnAt(), "changing class does not shorten the respawn delay");
        assertEquals(Map.of(RIFLEMAN, 4L), fixture.fielded());
    }

    @Test
    void theCommanderTakesItsSlotBeforeLooseInfantry()
    {
        Fixture fixture = new Fixture();
        fixture.slots.put(VADER, 1);
        fixture.force.setCount(6);
        fixture.force.setCommanderClass(VADER);
        fixture.settings.setCommanderBot(true);
        fixture.upkeep();
        assertEquals(Map.of(RIFLEMAN, 6L, VADER, 1L), fixture.fielded());
        assertEquals(BotSlot.Source.COMMANDER, fixture.battle.getSlots().values().stream().filter(slot -> slot.getRole().equals(VADER)).findFirst().orElseThrow().getSource());
    }

    @Test
    void noCommanderComesWhileAPlayerHasItsClass()
    {
        Fixture fixture = new Fixture();
        fixture.slots.put(VADER, 0);
        fixture.force.setCommanderClass(VADER);
        fixture.settings.setCommanderBot(true);
        fixture.upkeep();
        assertTrue(fixture.fielded().isEmpty());
        fixture.slots.put(VADER, 1);
        fixture.upkeep();
        assertEquals(Map.of(VADER, 1L), fixture.fielded());
    }

    @Test
    void crewsAndReplacementsLeaveLimitedClassesOut()
    {
        Fixture fixture = new Fixture();
        fixture.slots.put(VADER, 1);
        for (long seed = 0; seed < 20; seed++)
            assertEquals(RIFLEMAN, BotPopulation.pickCrewClass(fixture.battle, fixture.team, fixture.force, new Random(seed)));
        fixture.slots.put(RIFLEMAN, 5);
        assertFalse(BotPopulation.pickCrewClass(fixture.battle, fixture.team, fixture.force, new Random(1L)).isEmpty(), "a team of limited classes still crews its vehicles");
        fixture.slots.put(RIFLEMAN, 0);
        fixture.slots.put(VADER, 0);
        assertEquals("", BotPopulation.pickClass(fixture.battle, fixture.team, fixture.force, new Random(1L)));
    }

    @Test
    void limitsCountTheWholeTeamButNoOtherTeamAndNoRetiredBot()
    {
        Fixture fixture = new Fixture();
        fixture.slots.put(VADER, 1);
        fixture.battle.newSlot("blue", BotSlot.Source.INFANTRY, -1).setRole(VADER);
        BotSlot member = fixture.battle.newSlot("red", BotSlot.Source.SQUAD, 0);
        assertTrue(BotClassLimits.joining(fixture.battle, fixture.team, 1).hasSlot(VADER));
        member.setRole(VADER);
        assertFalse(BotClassLimits.joining(fixture.battle, fixture.team, 1).hasSlot(VADER));
        assertFalse(BotClassLimits.joining(fixture.battle, fixture.team, 1).isExceeded(VADER));
        assertEquals(6, BotClassLimits.joining(fixture.battle, fixture.team, 5).size());
        assertEquals(11, BotClassLimits.ofInfantry(fixture.battle, fixture.team, 10).size());
        member.setRetired(true);
        assertTrue(BotClassLimits.joining(fixture.battle, fixture.team, 1).hasSlot(VADER));
    }

    private static final class Fixture
    {
        private final BotSettings settings = new BotSettings();
        private final BotSettings.TeamForce force = settings.team("red");
        /** The slots the battleground leaves bots, by class; a class left out has no limit. */
        private final Map<String, Integer> slots = new HashMap<>();
        private final ITeam team = mock(ITeam.class);
        private final BotBattle battle;
        private final MinecraftServer server = mock(MinecraftServer.class);

        private Fixture()
        {
            when(team.getShortName()).thenReturn("red");
            List<IPlayerClass> classes = new ArrayList<>();
            for (String name : List.of(RIFLEMAN, VADER))
            {
                IPlayerClass playerClass = mock(IPlayerClass.class);
                when(playerClass.getShortName()).thenReturn(name);
                classes.add(playerClass);
            }
            doReturn(classes).when(team).getClasses();
            Battleground ground = mock(Battleground.class);
            when(ground.teams()).thenReturn(List.of(team));
            when(ground.team("red")).thenReturn(Optional.of(team));
            when(ground.classSlots(any(), any(), anyInt())).thenAnswer(call ->
            {
                Integer limit = slots.get(call.getArgument(1, IPlayerClass.class).getShortName());
                return limit == null ? OptionalInt.empty() : OptionalInt.of(limit);
            });
            battle = new BotBattle(UUID.randomUUID(), ground, settings, Map.of());
            PlayerList players = mock(PlayerList.class);
            when(server.getPlayerList()).thenReturn(players);
            when(players.getPlayers()).thenReturn(List.of());
        }

        private void upkeep()
        {
            BotPopulation.upkeep(server, battle, 100L, new Random(1L));
            // The spawn queue is worked off elsewhere; every bot waits for its next turn again.
            battle.getQueue().clear();
            battle.getSlots().values().forEach(slot -> slot.setQueued(false));
        }

        private Map<String, Long> fielded()
        {
            Map<String, Long> counts = new HashMap<>();
            battle.getSlots().values().stream().filter(slot -> !slot.isRetired() && "red".equals(slot.getTeam())).forEach(slot -> counts.merge(slot.getRole(), 1L, Long::sum));
            return counts;
        }
    }
}
