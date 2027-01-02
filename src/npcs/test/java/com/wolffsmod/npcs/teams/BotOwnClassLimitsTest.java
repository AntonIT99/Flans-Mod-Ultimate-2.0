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
    void aLivingBotKeepsAClassWhoseLimitWasLoweredAndChangesItOnceFallen()
    {
        Fixture fixture = new Fixture();
        fixture.slots.put(VADER, 1);
        fixture.force.setCount(4);
        fixture.upkeep();
        BotSlot vader = fixture.fieldVader();
        vader.setName("Darth Vader");
        fixture.slots.put(VADER, 0);
        fixture.upkeep();
        assertEquals(VADER, vader.getRole());
        assertFalse(vader.isRetired());
        assertFalse(vader.isRecalled(), "no player took the class");
        vader.setEntity(null);
        vader.setRespawnAt(1000L);
        fixture.upkeep();
        assertEquals(RIFLEMAN, vader.getRole());
        assertEquals("", vader.getName());
        assertEquals(1000L, vader.getRespawnAt(), "changing class does not shorten the respawn delay");
        assertEquals(Map.of(RIFLEMAN, 4L), fixture.fielded());
    }

    @Test
    void aLivingBotLeavesForAPlayerAndComesBackAsAnotherClassForFree()
    {
        Fixture fixture = new Fixture();
        fixture.slots.put(VADER, 1);
        fixture.force.setCount(4);
        fixture.force.setBudget(4);
        fixture.settings.setTickets(1);
        fixture.upkeep();
        BotSlot vader = fixture.fieldVader();
        fixture.battle.getInfantrySpawns().put("red", 4);
        fixture.battle.getTickets().put(0, 0);
        fixture.players.put(VADER, 1);
        fixture.upkeep();
        assertTrue(vader.isRecalled());
        assertFalse(vader.isRetired());
        assertEquals(VADER, vader.getRole(), "it keeps its class until its body is gone");
        vader.setEntity(null);
        fixture.upkeep();
        assertEquals(Map.of(RIFLEMAN, 4L), fixture.fielded());
        assertTrue(BotPopulation.canSpawn(fixture.battle, vader), "it is no loss, so spent budgets and tickets do not keep it away");
        BotPopulation.charge(fixture.battle, vader);
        assertEquals(4, fixture.battle.getInfantrySpawns().get("red"));
        assertEquals(0, BotPopulation.ticketsLeft(fixture.battle, 0));
    }

    @Test
    void onlyAsManyBotsLeaveAsPlayersNeedAndFallenOnesGiveWayFirst()
    {
        Fixture fixture = new Fixture();
        fixture.slots.put(VADER, 3);
        List<BotSlot> vaders = new ArrayList<>();
        for (int i = 0; i < 3; i++)
        {
            BotSlot slot = fixture.battle.newSlot("red", BotSlot.Source.INFANTRY, -1);
            slot.setRole(VADER);
            slot.setSpawns(1);
            slot.setEntity(UUID.randomUUID());
            vaders.add(slot);
        }
        vaders.get(0).setDiedAt(50L);
        fixture.players.put(VADER, 1);
        BotPopulation.recall(fixture.battle);
        assertTrue(vaders.stream().noneMatch(BotSlot::isRecalled), "the fallen bot leaves its slot to the player");
        fixture.players.put(VADER, 2);
        BotPopulation.recall(fixture.battle);
        BotPopulation.recall(fixture.battle);
        assertEquals(List.of(false, false, true), vaders.stream().map(BotSlot::isRecalled).toList());
    }

    @Test
    void theCommanderAndSoldiersThatNeverComeBackLeaveForGood()
    {
        for (BotSlot.Source source : List.of(BotSlot.Source.COMMANDER, BotSlot.Source.CARGO, BotSlot.Source.VOLUNTEER))
        {
            Fixture fixture = new Fixture();
            fixture.slots.put(VADER, 1);
            BotSlot slot = fixture.battle.newSlot("red", source, -1);
            slot.setRole(VADER);
            slot.setEntity(UUID.randomUUID());
            fixture.players.put(VADER, 1);
            BotPopulation.recall(fixture.battle);
            assertTrue(slot.isRetired(), source.name());
        }
    }

    @Test
    void aSquadMemberWaitsWhenEveryClassIsFull()
    {
        Fixture fixture = new Fixture();
        fixture.slots.put(VADER, 1);
        fixture.slots.put(RIFLEMAN, 0);
        BotSlot member = fixture.battle.newSlot("red", BotSlot.Source.SQUAD, 0);
        member.setRole(VADER);
        fixture.players.put(VADER, 1);
        fixture.upkeep();
        assertEquals("", member.getRole());
        assertFalse(BotPopulation.canSpawn(fixture.battle, member));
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
        /** The slots each class has; a class left out has no limit. */
        private final Map<String, Integer> slots = new HashMap<>();
        /** The players using each class, who take its slots first. */
        private final Map<String, Integer> players = new HashMap<>();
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
                when(playerClass.getClassSlots(anyInt())).thenAnswer(call -> slots.containsKey(name) ? OptionalInt.of(slots.get(name)) : OptionalInt.empty());
                classes.add(playerClass);
            }
            doReturn(classes).when(team).getClasses();
            Battleground ground = mock(Battleground.class);
            when(ground.teams()).thenReturn(List.of(team));
            when(ground.team("red")).thenReturn(Optional.of(team));
            when(ground.classSlots(any(), any(), anyInt())).thenAnswer(call ->
            {
                String name = call.getArgument(1, IPlayerClass.class).getShortName();
                return slots.containsKey(name) ? OptionalInt.of(Math.max(0, slots.get(name) - players.getOrDefault(name, 0))) : OptionalInt.empty();
            });
            battle = new BotBattle(UUID.randomUUID(), ground, settings, Map.of());
            PlayerList playerList = mock(PlayerList.class);
            when(server.getPlayerList()).thenReturn(playerList);
            when(playerList.getPlayers()).thenReturn(List.of());
        }

        /** Puts the bot that has the limited class in the field. */
        private BotSlot fieldVader()
        {
            BotSlot vader = battle.getSlots().values().stream().filter(slot -> slot.getRole().equals(VADER)).findFirst().orElseThrow();
            vader.setSpawns(1);
            vader.setEntity(UUID.randomUUID());
            return vader;
        }

        private void upkeep()
        {
            BotPopulation.recall(battle);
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
