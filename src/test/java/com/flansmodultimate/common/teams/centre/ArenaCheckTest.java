package com.flansmodultimate.common.teams.centre;

import com.flansmodultimate.common.teams.centre.ArenaCheck.*;
import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;

import java.util.*;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class ArenaCheckTest
{
    private static final Place SOMEWHERE = new Place("minecraft:overworld", new BlockPos(10, 64, -20));
    private static final UUID FIRST = new UUID(0L, 1L);
    private static final UUID SECOND = new UUID(0L, 2L);

    @Test
    void arenaWithABaseAndASpawnPlateForEachTeamIsFine()
    {
        assertEquals(List.of(), problems(List.of(map(2)), List.of(base(FIRST, 2), base(SECOND, 3)), List.of(spawn(FIRST), spawn(SECOND)), List.of(round(0, 0, 1))));
    }

    @Test
    void emptyServerIsToldToStartWithAMapThenARound()
    {
        assertEquals(List.of(Problem.NO_MAP), problems(List.of(), List.of(), List.of(), List.of()));
        assertEquals(List.of(Problem.NO_ROUND), problems(List.of(map(0)), List.of(), List.of(), List.of()));
    }

    @Test
    void teamWithoutABaseIsNamedOnceForAllRoundsOfTheMap()
    {
        List<Finding> findings = find(List.of(map(1)), List.of(base(FIRST, 2)), List.of(spawn(FIRST)), List.of(round(0, 0, 1), round(1, 0, 1)));
        assertEquals(1, findings.size());
        assertEquals(Problem.TEAM_NO_BASE, findings.get(0).problem());
        assertEquals("team1", findings.get(0).team());
        assertEquals("2", findings.get(0).detail());
        assertEquals(0, findings.get(0).round());
    }

    @Test
    void alliesShareABaseAndEveryoneDoesInAFreeForAll()
    {
        assertEquals(List.of(), problems(List.of(map(1)), List.of(base(FIRST, 2)), List.of(spawn(FIRST)), List.of(round(0, 0, 0))));
        RoundState freeForAll = new RoundState(0, "arena", "DM", true, false, true, List.of("team0", "team1"), List.of(0, 1), List.of(), "");
        assertEquals(List.of(), problems(List.of(map(1)), List.of(base(FIRST, 2)), List.of(spawn(FIRST)), List.of(freeForAll)));
    }

    @Test
    void basesWithoutPlatesAndPlatesWithoutBasesAreFound()
    {
        PlateState unlinked = new PlateState(null, true, false, SOMEWHERE);
        PlateState orphan = new PlateState(new UUID(0L, 9L), true, false, SOMEWHERE);
        PlateState empty = new PlateState(FIRST, false, true, SOMEWHERE);
        List<Problem> found = problems(List.of(map(2)), List.of(base(FIRST, 2), base(SECOND, 3)), List.of(spawn(FIRST), unlinked, orphan, empty), List.of(round(0, 0, 1)));
        // The two loose plates stand in the same place here, so they are one finding.
        assertEquals(List.of(Problem.TEAM_NO_SPAWN, Problem.PLATE_NOT_LINKED, Problem.PLATE_EMPTY), found);
    }

    @Test
    void basesOutOfSightAreNotReportedAsMissing()
    {
        MapState farAway = new MapState("arena", false, 2, List.of(SOMEWHERE, SOMEWHERE));
        List<Finding> findings = find(List.of(farAway), List.of(), List.of(), List.of(round(0, 0, 1)));
        assertEquals(List.of(Problem.MAP_UNLOADED), findings.stream().map(Finding::problem).toList());
        assertEquals(SOMEWHERE, findings.get(0).place());
        assertEquals("2", findings.get(0).detail());
    }

    @Test
    void basesOfNoMapNoTeamOrATeamTooManyAreFound()
    {
        BaseState lost = new BaseState(new UUID(0L, 3L), "Lost", "gone", 2, false, SOMEWHERE);
        BaseState neutral = base(new UUID(0L, 4L), 0);
        BaseState spare = base(new UUID(0L, 5L), 6);
        BaseState point = new BaseState(new UUID(0L, 6L), "Point", "arena", 0, true, SOMEWHERE);
        List<Problem> found = problems(List.of(map(5)), List.of(base(FIRST, 2), base(SECOND, 3), lost, neutral, spare, point), List.of(spawn(FIRST), spawn(SECOND)), List.of(round(0, 0, 1)));
        assertEquals(List.of(Problem.BASE_NO_MAP, Problem.BASE_NO_TEAM, Problem.BASE_SPARE_TEAM), found);
    }

    @Test
    void roundsThatCannotBePlayedComeFirst()
    {
        RoundState gone = new RoundState(1, "gone", "TDM", true, false, false, List.of("team0", "team1"), List.of(0, 1), List.of(), "");
        RoundState points = new RoundState(2, "arena", "conquest", true, true, false, List.of("team0", "missing"), List.of(0, 1), List.of("missing"), "");
        List<Problem> found = problems(List.of(map(2)), List.of(base(FIRST, 2), base(SECOND, 3)), List.of(spawn(FIRST), new PlateState(null, true, false, SOMEWHERE), spawn(SECOND)),
            List.of(round(0, 0, 1), gone, points));
        assertEquals(List.of(Problem.ROUND_MAP, Problem.ROUND_TEAM, Problem.ROUND_POINTS, Problem.PLATE_NOT_LINKED), found);
    }

    @Test
    void findingSurvivesTheWayToTheScreen()
    {
        Finding placed = new Finding(Problem.BASE_NO_TEAM, "arena", -1, "", "Default Base", SOMEWHERE);
        Finding general = new Finding(Problem.ROUND_TEAM, "arena", 3, "german", "", null);
        assertEquals(placed, Finding.load(placed.save()));
        assertEquals(general, Finding.load(general.save()));
    }

    private static List<Problem> problems(List<MapState> maps, List<BaseState> bases, List<PlateState> plates, List<RoundState> rounds)
    {
        return find(maps, bases, plates, rounds).stream().map(Finding::problem).toList();
    }

    private static List<Finding> find(List<MapState> maps, List<BaseState> bases, List<PlateState> plates, List<RoundState> rounds)
    {
        return ArenaCheck.find(maps, bases, plates, rounds, bases.stream().map(BaseState::id).collect(Collectors.toSet()));
    }

    private static MapState map(int bases)
    {
        return new MapState("arena", false, bases, List.of());
    }

    private static BaseState base(UUID id, int owner)
    {
        return new BaseState(id, "Base " + owner, "arena", owner, false, SOMEWHERE);
    }

    private static PlateState spawn(UUID base)
    {
        return new PlateState(base, true, false, SOMEWHERE);
    }

    private static RoundState round(int index, Integer... sides)
    {
        List<String> teams = new ArrayList<>();
        for (int i = 0; i < sides.length; i++)
            teams.add("team" + i);
        return new RoundState(index, "arena", "TDM", true, false, false, teams, List.of(sides), List.of(), "");
    }
}
