package com.flansmodultimate.common.teams.centre;

import com.flansmodultimate.FlansModItems;
import com.flansmodultimate.common.block.entity.TeamSpawnerBlockEntity;
import com.flansmodultimate.common.entity.geometry.EmplacementFrame;
import com.flansmodultimate.common.item.ItemOpStick;
import com.flansmodultimate.common.teams.*;
import com.flansmodultimate.common.types.Team;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.teams.PacketArenaGuide;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * Leads an operator through setting up an arena: tells the next step and marks the bases and plates around, with what is
 * still missing on them. Only for as long as the operator holds one of the tools.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ArenaGuide
{
    /** How often the guide is brought up to date, in ticks. */
    public static final int INTERVAL = 20;
    public static final int MOST_MARKERS = 128;
    private static final double MARKER_RANGE = 96D;

    /** What there is to do, in this order. */
    public enum Step
    {
        CREATE_MAP, PLACE_BASES, ASSIGN_MAP, ASSIGN_TEAM, LINK_SPAWNS, ADD_ROUND, START;

        public String id()
        {
            return name().toLowerCase(Locale.ROOT);
        }

        /** The mode the operator stick has to be in for this step, or null where it is not the stick that is needed. */
        @Nullable
        public ItemOpStick.Mode stickMode()
        {
            return switch (this)
            {
                case ASSIGN_MAP -> ItemOpStick.Mode.MAPPING;
                case ASSIGN_TEAM -> ItemOpStick.Mode.OWNERSHIP;
                case LINK_SPAWNS -> ItemOpStick.Mode.CONNECTING;
                default -> null;
            };
        }
    }

    /**
     * A base or plate to point out.
     *
     * @param label
     *            the name of a base, blank for a plate
     * @param problem
     *            what is missing on it, if anything
     * @param base
     *            where the base it is linked to stands
     */
    public record Marker(Vec3 position, String label, int colour, @Nullable ArenaCheck.Problem problem, @Nullable Vec3 base)
    {}

    /**
     * @param step
     *            what to do next, or null when there is nothing to do or a round is being played
     * @param map
     *            the name of the map being set up, or blank
     * @param open
     *            how many bases the step still concerns, or 0 where that does not apply
     */
    public record Guide(@Nullable Step step, String map, int open, List<Marker> markers)
    {}

    /**
     * How far the map around the operator is.
     *
     * @param bases
     *            the bases of the map
     * @param teams
     *            how many different teams they belong to
     * @param withoutMap
     *            bases around that belong to no map
     * @param withoutTeam
     *            bases of the map that belong to no team, not counting capture points
     * @param withoutSpawn
     *            bases of a team that no player spawner is linked to
     */
    record Progress(boolean map, int bases, int teams, int withoutMap, int withoutTeam, int withoutSpawn, boolean round, boolean playing)
    {}

    @Nullable
    static Step step(Progress progress)
    {
        if (progress.playing())
            return null;
        if (!progress.map())
            return Step.CREATE_MAP;
        // Once there is a round, whoever made it knows how many bases it needs: a deathmatch may do with one.
        int needed = progress.round() ? 1 : 2;
        if (progress.bases() + progress.withoutMap() < needed)
            return Step.PLACE_BASES;
        if (progress.withoutMap() > 0)
            return Step.ASSIGN_MAP;
        if (progress.withoutTeam() > 0 || progress.teams() < needed)
            return Step.ASSIGN_TEAM;
        if (progress.withoutSpawn() > 0)
            return Step.LINK_SPAWNS;
        return progress.round() ? Step.START : Step.ADD_ROUND;
    }

    /** Sends the guide to every operator who holds one of the tools. */
    public static void tick(TeamsManager manager, Collection<ServerPlayer> players)
    {
        for (ServerPlayer player : players)
            if (isToolHeld(player) && ItemOpStick.canUse(player))
                PacketHandler.sendTo(new PacketArenaGuide(create(manager, player)), player);
    }

    /** Whether the player holds the operator stick or anything of an arena that is placed. */
    public static boolean isToolHeld(Player player)
    {
        return Stream.of(player.getMainHandItem(), player.getOffhandItem()).filter(stack -> !stack.isEmpty()).anyMatch(stack -> tools().anyMatch(tool -> stack.is(tool.get())));
    }

    private static Stream<Supplier<? extends Item>> tools()
    {
        return Stream.of(FlansModItems.opStick, FlansModItems.flagpoleItem, FlansModItems.playerSpawnerItem, FlansModItems.itemSpawnerItem, FlansModItems.vehicleSpawnerItem,
            FlansModItems.capturePointItem);
    }

    private static Guide create(TeamsManager manager, ServerPlayer player)
    {
        ServerLevel level = player.serverLevel();
        List<ITeamObject> objects = manager.getObjects().stream().filter(object -> object.getDimension().equals(level.dimension())).toList();
        List<ITeamBase> bases = objects.stream().filter(ITeamBase.class::isInstance).map(ITeamBase.class::cast).toList();
        List<TeamSpawnerBlockEntity> plates = objects.stream().filter(TeamSpawnerBlockEntity.class::isInstance).map(TeamSpawnerBlockEntity.class::cast).toList();

        List<Marker> markers = new ArrayList<>();
        int withoutMap = 0;
        for (ITeamBase base : bases)
        {
            Vec3 position = EmplacementFrame.worldPoint(level, base.getTeamObjectPosition());
            if (position.distanceToSqr(player.position()) > MARKER_RANGE * MARKER_RANGE)
                continue;
            ArenaCheck.Problem problem = null;
            if (manager.getMap(base.getMapId()).isEmpty())
            {
                problem = ArenaCheck.Problem.BASE_NO_MAP;
                withoutMap++;
            }
            else if (isWithoutTeam(base))
                problem = ArenaCheck.Problem.BASE_NO_TEAM;
            Team team = manager.getDisplayTeamForBase(base);
            markers.add(new Marker(position, base.getBaseName(), team == null ? TeamSpawnerBlockEntity.UNOWNED_COLOUR : team.getTeamColour(), problem, null));
        }
        for (TeamSpawnerBlockEntity plate : plates)
        {
            Vec3 position = EmplacementFrame.worldPoint(level, plate.getTeamObjectPosition());
            if (position.distanceToSqr(player.position()) > MARKER_RANGE * MARKER_RANGE)
                continue;
            Vec3 base = plate.getBaseId() == null ? null : manager.getBase(plate.getBaseId()).map(found -> EmplacementFrame.worldPoint(level, found.getTeamObjectPosition())).orElse(null);
            ArenaCheck.Problem problem = null;
            if (plate.getBaseId() == null)
                problem = ArenaCheck.Problem.PLATE_NOT_LINKED;
            else if (plate.getMode() == TeamSpawnerBlockEntity.Mode.ITEM && !plate.hasTemplates())
                problem = ArenaCheck.Problem.PLATE_EMPTY;
            markers.add(new Marker(position, "", plate.getTeamColour(), problem, base));
        }

        Optional<TeamsMap> map = mapAround(manager, player);
        Progress progress = progress(manager, map.orElse(null), bases, plates, withoutMap);
        Step step = step(progress);
        int open = step == null ? 0 : switch (step)
        {
            case ASSIGN_MAP -> progress.withoutMap();
            case ASSIGN_TEAM -> progress.withoutTeam();
            case LINK_SPAWNS -> progress.withoutSpawn();
            default -> 0;
        };
        // Those with a problem stay when there are too many.
        List<Marker> shown = markers.stream().sorted(Comparator.comparing(marker -> marker.problem() == null)).limit(MOST_MARKERS).toList();
        return new Guide(step, map.map(TeamsMap::getName).orElse(""), open, shown);
    }

    private static Progress progress(TeamsManager manager, @Nullable TeamsMap map, List<ITeamBase> bases, List<TeamSpawnerBlockEntity> plates, int withoutMap)
    {
        boolean playing = manager.isEnabled() && manager.isRoundRunning();
        if (map == null)
            return new Progress(false, 0, 0, withoutMap, 0, 0, false, playing);
        List<ITeamBase> onMap = bases.stream().filter(base -> base.getMapId().equals(map.getShortName()) && !(base instanceof ITeamCapturePoint)).toList();
        List<ITeamBase> owned = onMap.stream().filter(base -> base.getDefaultOwnerId() >= TeamsRound.FIRST_TEAM_ID).toList();
        // Bases out of sight can only be counted. What they look like is not known, so they are taken to be finished.
        int unloaded = (int) map.getBases().stream().filter(id -> manager.getBase(id).isEmpty()).count();
        int teams = (int) owned.stream().map(ITeamBase::getDefaultOwnerId).distinct().count() + unloaded;
        int withoutTeam = (int) onMap.stream().filter(ArenaGuide::isWithoutTeam).count();
        int withoutSpawn = (int) owned.stream().filter(base -> plates.stream().noneMatch(plate -> plate.isSpawnPoint() && base.getObjectId().equals(plate.getBaseId()))).count();
        boolean round = manager.getRounds().stream().anyMatch(candidate -> candidate.getMapId().equals(map.getShortName()));
        return new Progress(true, onMap.size() + unloaded, teams, withoutMap, withoutTeam, withoutSpawn, round, playing);
    }

    private static boolean isWithoutTeam(ITeamBase base)
    {
        return base.getDefaultOwnerId() == 0 && !(base instanceof ITeamCapturePoint);
    }

    /** The map the player is on: the one whose playing area they stand in, else the one with the nearest base, else a new one without any. */
    private static Optional<TeamsMap> mapAround(TeamsManager manager, ServerPlayer player)
    {
        return manager.getMaps().stream().filter(map -> map.getDimension().equals(player.level().dimension()))
            .min(Comparator.comparingDouble(map -> map.getBounds() != null && map.getBounds().contains(player.position()) ? -1D : nearestBase(map, player.position())));
    }

    private static double nearestBase(TeamsMap map, Vec3 position)
    {
        // A map without a base is taken for the one being set up as soon as no other is within sight.
        return map.getBasePositions().values().stream().mapToDouble(base -> Vec3.atBottomCenterOf(base).distanceToSqr(position)).min().orElse(MARKER_RANGE * MARKER_RANGE);
    }
}
