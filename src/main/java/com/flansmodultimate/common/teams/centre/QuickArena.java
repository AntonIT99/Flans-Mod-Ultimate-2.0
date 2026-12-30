package com.flansmodultimate.common.teams.centre;

import com.flansmodultimate.FlansModBlocks;
import com.flansmodultimate.common.block.entity.TeamSpawnerBlockEntity;
import com.flansmodultimate.common.entity.Flagpole;
import com.flansmodultimate.common.teams.*;
import com.flansmodultimate.common.types.Team;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Sets up an arena to start from around the operator: a map, a base with spawn plates on either side and a Team Deathmatch round. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class QuickArena
{
    /** Blocks between the operator and either base. */
    static final int DISTANCE = 24;
    /** How far above or below the operator the ground of a base may lie. */
    static final int HEIGHT_RANGE = 24;
    /** The plates of a base, along and across the line between both bases. */
    private static final int[][] PLATES = {{0, 2}, {0, -2}, {2, 0}, {-2, 0}};
    private static final String MAP_ID = "arena";
    private static final String GAME_TYPE = "TDM";
    private static final int MINUTES = 15;

    /** What came of it: the text for the operator and whether there is an arena now. */
    public record Result(Component message, boolean created)
    {}

    /** The free ground of one base: where the flagpole goes and where the plates. */
    record Site(BlockPos pole, List<BlockPos> plates)
    {}

    public static Result create(TeamsManager manager, ServerPlayer player)
    {
        ServerLevel level = player.serverLevel();
        BlockPos centre = player.blockPosition();
        Direction towards = player.getDirection();
        List<Site> sites = new ArrayList<>();
        for (Direction side : List.of(towards.getOpposite(), towards))
        {
            // Nothing is placed before both bases have found their ground.
            Optional<Site> site = findSite(level, centre.relative(side, DISTANCE), towards);
            if (site.isEmpty())
                return new Result(text("no_ground", DISTANCE), false);
            sites.add(site.get());
        }

        int number = 1;
        while (manager.getMap(mapId(number)).isPresent())
            number++;
        TeamsMap map = manager.addMap(mapId(number), "Arena " + number, level);
        for (int i = 0; i < sites.size(); i++)
            build(manager, level, map, sites.get(i), i);

        Optional<List<Team>> teams = pickTeams(manager, map);
        if (teams.isEmpty())
            return new Result(text("no_teams", map.getName()), true);
        return new Result(text("created", map.getName(), teams.get().get(0).getDisplayComponent(), teams.get().get(1).getDisplayComponent()), true);
    }

    private static Component text(String key, Object... values)
    {
        return Component.translatable("message.flansmodultimate.quick_arena." + key, values);
    }

    private static String mapId(int number)
    {
        return MAP_ID + number;
    }

    /** The ground nearest to the height of the given position with room for a flagpole and at least one plate. */
    static Optional<Site> findSite(BlockGetter level, BlockPos position, Direction towards)
    {
        BlockPos pole = findGround(level, position, HEIGHT_RANGE);
        if (pole == null)
            return Optional.empty();
        List<BlockPos> plates = new ArrayList<>();
        for (int[] plate : PLATES)
        {
            BlockPos ground = findGround(level, pole.relative(towards, plate[0]).relative(towards.getClockWise(), plate[1]), 2);
            if (ground != null)
                plates.add(ground);
        }
        return plates.isEmpty() ? Optional.empty() : Optional.of(new Site(pole, List.copyOf(plates)));
    }

    /** The free block on solid ground nearest to a position, straight above or below it. */
    @Nullable
    private static BlockPos findGround(BlockGetter level, BlockPos position, int range)
    {
        for (int offset = 0; offset <= range; offset++)
        {
            if (isGround(level, position.above(offset)))
                return position.above(offset);
            if (isGround(level, position.below(offset)))
                return position.below(offset);
        }
        return null;
    }

    private static boolean isGround(BlockGetter level, BlockPos position)
    {
        BlockPos below = position.below();
        return isFree(level, position) && isFree(level, position.above()) && level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
    }

    /** Grass and snow give way, water does not: a plate below it would be of no use. */
    private static boolean isFree(BlockGetter level, BlockPos position)
    {
        BlockState state = level.getBlockState(position);
        return state.isAir() || state.canBeReplaced() && state.getFluidState().isEmpty();
    }

    private static void build(TeamsManager manager, ServerLevel level, TeamsMap map, Site site, int team)
    {
        Flagpole pole = new Flagpole(level, Vec3.atBottomCenterOf(site.pole()));
        pole.setBaseName("Base " + (team + 1));
        pole.setDefaultOwnerId(TeamsRound.FIRST_TEAM_ID + team);
        level.setBlockAndUpdate(site.pole(), Blocks.AIR.defaultBlockState());
        level.addFreshEntity(pole);
        manager.assignBaseToMap(pole, map);
        for (BlockPos plate : site.plates())
        {
            level.setBlockAndUpdate(plate, FlansModBlocks.playerSpawner.get().defaultBlockState());
            if (level.getBlockEntity(plate) instanceof TeamSpawnerBlockEntity spawner)
                manager.connectObject(pole, spawner);
        }
    }

    /**
     * Two teams that can fight each other here, already in a round on the map. Teams of the same content pack are tried
     * first, as those were made for each other.
     */
    private static Optional<List<Team>> pickTeams(TeamsManager manager, TeamsMap map)
    {
        List<Team> teams = Team.packValues().stream().filter(team -> !team.getClasses().isEmpty()).toList();
        for (boolean samePack : new boolean[]{true, false})
        {
            for (int first = 0; first < teams.size(); first++)
            {
                for (int second = first + 1; second < teams.size(); second++)
                {
                    Team one = teams.get(first);
                    Team other = teams.get(second);
                    if (samePack == one.getContentPack().equals(other.getContentPack()) && addRound(manager, map, one, other))
                        return Optional.of(List.of(one, other));
                }
            }
        }
        return Optional.empty();
    }

    private static boolean addRound(TeamsManager manager, TeamsMap map, Team one, Team other)
    {
        GameType type = GameType.get(GAME_TYPE);
        List<String> teams = List.of(one.getShortName(), other.getShortName());
        TeamsRound candidate = new TeamsRound(map.getShortName(), type.getId(), teams, List.of(), MINUTES, TeamsManager.defaultScoreLimit(type));
        if (TeamsEraScope.startProblem(manager, candidate, manager.getRoundRuleDefaults()).isPresent())
            return false;
        manager.addRound(map.getShortName(), type.getId(), teams, List.of(), MINUTES, TeamsManager.defaultScoreLimit(type));
        return true;
    }
}
