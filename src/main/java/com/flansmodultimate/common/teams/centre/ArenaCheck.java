package com.flansmodultimate.common.teams.centre;

import com.flansmodultimate.common.block.entity.TeamSpawnerBlockEntity;
import com.flansmodultimate.common.teams.*;
import com.flansmodultimate.common.types.Team;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

import java.util.*;

/**
 * Finds what is missing or left over in the maps and rounds set up for the Teams game modes: teams without a base,
 * plates linked to nothing, rounds on maps that are gone. Reads the state of the server and changes nothing.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ArenaCheck
{
    /** More would not help anyone, and the list is sent to the operator's screen every few seconds. */
    public static final int MOST_FINDINGS = 64;

    /** Something to put right. The serious ones keep a round from being played as it is meant to be. */
    public enum Problem
    {
        NO_MAP(true), NO_ROUND(true), ROUND_MAP(true), ROUND_GAME_TYPE(true), ROUND_TEAM(true), ROUND_ERA(true), ROUND_POINTS(true), MAP_NO_BASE(true), TEAM_NO_BASE(true),
        TEAM_NO_SPAWN(false), MAP_UNLOADED(false), BASE_NO_MAP(false), BASE_NO_TEAM(false), BASE_SPARE_TEAM(false), PLATE_NOT_LINKED(false), PLATE_EMPTY(false);

        private final boolean serious;

        Problem(boolean serious)
        {
            this.serious = serious;
        }

        public boolean isSerious()
        {
            return serious;
        }

        public String id()
        {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** Somewhere an operator can be taken to. */
    public record Place(String dimension, BlockPos position)
    {}

    /**
     * One thing to put right.
     *
     * @param map
     *            the id of the map it concerns, or blank
     * @param round
     *            the rotation index of the round it concerns, or -1
     * @param team
     *            the id of the team it concerns, or blank
     * @param detail
     *            what else its text names, such as a base or a number, or blank
     */
    public record Finding(Problem problem, String map, int round, String team, String detail, @Nullable Place place)
    {
        private static final String NBT_PROBLEM = "problem";
        private static final String NBT_MAP = "map";
        private static final String NBT_ROUND = "round";
        private static final String NBT_TEAM = "team";
        private static final String NBT_DETAIL = "detail";
        private static final String NBT_DIMENSION = "dimension";
        private static final String NBT_POSITION = "position";

        public CompoundTag save()
        {
            CompoundTag tag = new CompoundTag();
            tag.putString(NBT_PROBLEM, problem.name());
            tag.putString(NBT_MAP, map);
            tag.putInt(NBT_ROUND, round);
            tag.putString(NBT_TEAM, team);
            tag.putString(NBT_DETAIL, detail);
            if (place != null)
            {
                tag.putString(NBT_DIMENSION, place.dimension());
                tag.putLong(NBT_POSITION, place.position().asLong());
            }
            return tag;
        }

        public static Finding load(CompoundTag tag)
        {
            Place place = tag.contains(NBT_POSITION, Tag.TAG_LONG) ? new Place(tag.getString(NBT_DIMENSION), BlockPos.of(tag.getLong(NBT_POSITION))) : null;
            return new Finding(Problem.valueOf(tag.getString(NBT_PROBLEM)), tag.getString(NBT_MAP), tag.getInt(NBT_ROUND), tag.getString(NBT_TEAM), tag.getString(NBT_DETAIL), place);
        }
    }

    /** A map with the places of those of its bases that are not loaded, which nothing more is known about. */
    record MapState(String id, boolean capturePoints, int bases, List<Place> unloaded)
    {}

    /** A loaded base, with the team slot it belongs to when a round starts. */
    record BaseState(UUID id, String name, String map, int owner, boolean capturePoint, Place place)
    {}

    /** A loaded spawner plate. */
    record PlateState(@Nullable UUID base, boolean spawnsPlayers, boolean empty, Place place)
    {}

    /**
     * @param sides
     *            the side of each team, parallel to {@code teams}
     * @param missingTeams
     *            those of the teams no installed content pack has
     * @param freeForAll
     *            whether everyone may come back at the bases of every team
     * @param eraProblem
     *            why its era window keeps it from starting, or blank
     */
    record RoundState(int index, String map, String gameType, boolean knownType, boolean needsPoints, boolean freeForAll, List<String> teams, List<Integer> sides, List<String> missingTeams,
        String eraProblem)
    {}

    /** Everything there is to put right, the serious things first. Server thread. */
    public static List<Finding> run(TeamsManager manager)
    {
        List<TeamsMap> allMaps = List.copyOf(manager.getMaps());
        List<ITeamObject> objects = manager.getObjects();
        Set<UUID> known = new HashSet<>();
        List<MapState> maps = new ArrayList<>();
        for (TeamsMap map : allMaps)
        {
            known.addAll(map.getBases());
            String dimension = map.getDimension().location().toString();
            List<Place> unloaded = map.getBasePositions().entrySet().stream().filter(entry -> manager.getBase(entry.getKey()).isEmpty()).map(entry -> new Place(dimension, entry.getValue())).toList();
            maps.add(new MapState(map.getShortName(), map.hasCapturePoints(), map.getBases().size(), unloaded));
        }
        List<BaseState> bases = new ArrayList<>();
        List<PlateState> plates = new ArrayList<>();
        for (ITeamObject object : objects)
        {
            Place place = new Place(object.getDimension().location().toString(), BlockPos.containing(object.getTeamObjectPosition()));
            if (object instanceof ITeamBase base)
            {
                known.add(base.getObjectId());
                bases.add(new BaseState(base.getObjectId(), base.getBaseName(), base.getMapId(), base.getDefaultOwnerId(), base instanceof ITeamCapturePoint, place));
            }
            else if (object instanceof TeamSpawnerBlockEntity plate)
                plates.add(new PlateState(plate.getBaseId(), plate.isSpawnPoint(), plate.getMode() == TeamSpawnerBlockEntity.Mode.ITEM && !plate.hasTemplates(), place));
        }
        List<RoundState> rounds = new ArrayList<>();
        List<TeamsRound> rotation = manager.getRounds();
        for (int i = 0; i < rotation.size(); i++)
            rounds.add(state(manager, rotation.get(i), i));
        return find(maps, bases, plates, rounds, known);
    }

    private static RoundState state(TeamsManager manager, TeamsRound round, int index)
    {
        GameType type = round.getGametype();
        List<String> missing = round.getTeamIds().stream().filter(team -> Team.getTeam(team) == null).toList();
        return new RoundState(index, round.getMapId(), round.getGameTypeId(), type != null, type instanceof GameTypeObjective, type instanceof GameTypeDM, round.getTeamIds(), round.getSides(), missing,
            TeamsEraScope.startProblem(manager, round, manager.getRoundRuleDefaults()).orElse(StringUtils.EMPTY));
    }

    /**
     * @param known
     *            the ids of all bases there are, loaded or not
     */
    static List<Finding> find(List<MapState> maps, List<BaseState> bases, List<PlateState> plates, List<RoundState> rounds, Set<UUID> known)
    {
        Set<Finding> findings = new LinkedHashSet<>();
        if (maps.isEmpty())
            findings.add(new Finding(Problem.NO_MAP, "", -1, "", "", null));
        else if (rounds.isEmpty())
            findings.add(new Finding(Problem.NO_ROUND, "", -1, "", "", null));
        // What several rounds on the same map have in common is only told once, for the first of them.
        Set<String> told = new HashSet<>();
        for (RoundState round : rounds)
            checkRound(round, maps, bases, plates, told, findings);
        for (BaseState base : bases)
            checkBase(base, maps, rounds, findings);
        for (PlateState plate : plates)
        {
            if (plate.base() == null || !known.contains(plate.base()))
                findings.add(new Finding(Problem.PLATE_NOT_LINKED, "", -1, "", "", plate.place()));
            else if (plate.empty())
                findings.add(new Finding(Problem.PLATE_EMPTY, "", -1, "", "", plate.place()));
        }
        return findings.stream().sorted(Comparator.comparing(finding -> !finding.problem().isSerious())).limit(MOST_FINDINGS).toList();
    }

    private static void checkRound(RoundState round, List<MapState> maps, List<BaseState> bases, List<PlateState> plates, Set<String> told, Set<Finding> findings)
    {
        round.missingTeams().forEach(team -> findings.add(new Finding(Problem.ROUND_TEAM, round.map(), round.index(), team, "", null)));
        if (!round.eraProblem().isBlank())
            findings.add(new Finding(Problem.ROUND_ERA, round.map(), round.index(), "", round.eraProblem(), null));
        if (!round.knownType())
            findings.add(new Finding(Problem.ROUND_GAME_TYPE, round.map(), round.index(), "", round.gameType(), null));
        MapState map = maps.stream().filter(candidate -> candidate.id().equals(round.map())).findFirst().orElse(null);
        if (map == null)
        {
            findings.add(new Finding(Problem.ROUND_MAP, round.map(), round.index(), "", "", null));
            return;
        }
        if (map.bases() == 0)
        {
            if (told.add(map.id()))
                findings.add(new Finding(Problem.MAP_NO_BASE, map.id(), round.index(), "", "", null));
            return;
        }
        if (round.needsPoints() && !map.capturePoints())
            findings.add(new Finding(Problem.ROUND_POINTS, map.id(), round.index(), "", "", null));
        if (!map.unloaded().isEmpty())
        {
            // The missing base may well be one of those that cannot be looked at from here.
            if (told.add(map.id()))
                findings.add(new Finding(Problem.MAP_UNLOADED, map.id(), round.index(), "", Integer.toString(map.unloaded().size()), map.unloaded().get(0)));
            return;
        }
        List<BaseState> onMap = bases.stream().filter(base -> base.map().equals(map.id())).toList();
        for (int slot = 0; slot < round.teams().size(); slot++)
        {
            List<BaseState> usable = usableBases(round, slot, onMap);
            String team = round.teams().get(slot);
            if (usable.isEmpty())
            {
                if (told.add(map.id() + '/' + slot + '/' + team))
                    findings.add(new Finding(Problem.TEAM_NO_BASE, map.id(), round.index(), team, Integer.toString(slot + 1), null));
            }
            else if (usable.stream().noneMatch(base -> plates.stream().anyMatch(plate -> plate.spawnsPlayers() && base.id().equals(plate.base()))) && told.add(map.id() + '/' + slot + '/' + team))
                findings.add(new Finding(Problem.TEAM_NO_SPAWN, map.id(), round.index(), team, Integer.toString(slot + 1), usable.get(0).place()));
        }
    }

    /** The bases a team may come back at when the round starts: its own or, when it has none, those of its allies. */
    private static List<BaseState> usableBases(RoundState round, int slot, List<BaseState> onMap)
    {
        List<BaseState> own = onMap.stream().filter(base -> base.owner() == slot + TeamsRound.FIRST_TEAM_ID).toList();
        if (!own.isEmpty())
            return own;
        return onMap.stream().filter(base ->
        {
            int other = base.owner() - TeamsRound.FIRST_TEAM_ID;
            return other >= 0 && other < round.teams().size() && (round.freeForAll() || side(round, other) == side(round, slot));
        }).toList();
    }

    private static int side(RoundState round, int slot)
    {
        return slot < round.sides().size() ? round.sides().get(slot) : slot;
    }

    private static void checkBase(BaseState base, List<MapState> maps, List<RoundState> rounds, Set<Finding> findings)
    {
        if (maps.stream().noneMatch(map -> map.id().equals(base.map())))
        {
            // Without any map, creating one comes first.
            if (!maps.isEmpty())
                findings.add(new Finding(Problem.BASE_NO_MAP, base.map(), -1, "", base.name(), base.place()));
            return;
        }
        List<RoundState> played = rounds.stream().filter(round -> round.map().equals(base.map())).toList();
        if (played.isEmpty())
            return;
        int slot = base.owner() - TeamsRound.FIRST_TEAM_ID;
        // Capture points start out neutral, and slot -1 is the spectators.
        if (base.owner() == 0 && !base.capturePoint())
            findings.add(new Finding(Problem.BASE_NO_TEAM, base.map(), -1, "", base.name(), base.place()));
        else if (slot >= 0 && played.stream().allMatch(round -> slot >= round.teams().size()))
            findings.add(new Finding(Problem.BASE_SPARE_TEAM, base.map(), -1, "", base.name(), base.place()));
    }
}
