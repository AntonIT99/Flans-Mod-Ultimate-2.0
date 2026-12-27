package com.wolffsmod.npcs.teams;

import com.flansmodultimate.api.driveables.DriveableKind;
import com.flansmodultimate.api.driveables.ISeat;
import com.wolffsmod.npcs.drivers.NpcDrivers;
import com.wolffsmod.npcs.mounts.NpcMounts;
import com.wolffsmod.npcs.tactics.NpcCover;
import noppes.npcs.entity.EntityNPCInterface;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;

/**
 * Walks, drives or flies a bot to where its squad's task puts it, while it has nobody to fight. Long ways are strung
 * through the map's route markers and covered a stretch at a time, which keeps each path search short; a fight on the
 * way takes over, and the bot carries on once it is over, except that a squad soldier on its way to an objective fires at
 * distant enemies as it walks on. Any NPC with a duty, bot or not, walks to its duty the same way.
 */
public final class BotObjectiveGoal extends Goal
{
    /** Ticks between checks whether the bot has somewhere to go. */
    private static final int CHECK_INTERVAL = 10;
    /** Ticks between new path searches on the way. */
    private static final int REPATH_INTERVAL = 20;
    /** Blocks within which a route point counts as reached. */
    private static final double ROUTE_REACHED = 6D;
    /** Blocks a spot may move before the route to it is planned again. */
    private static final double REPLAN_DISTANCE = 4D;
    /** Blocks a bot has to move between two path searches to count as getting somewhere. */
    private static final double MOVED = 0.75D;
    /** Path searches in a row without getting anywhere after which the bot tries another way. */
    private static final int STALLED_SEARCHES = 3;
    /** Blocks the surface has to be above an objective to count as a roof over it. */
    private static final double ROOF = 2D;

    private final EntityNPCInterface npc;
    @Nullable
    private BotCommander.Order order;
    private List<Vec3> route = List.of();
    @Nullable
    private Vec3 routedTo;
    private int routeIndex;
    private int cooldown;
    private int repath;
    /** Where the bot stood at the last path search, to tell whether it got anywhere since. */
    @Nullable
    private Vec3 lastPosition;
    /** Path searches in a row the bot barely moved over. */
    private int stalled;
    /** Ways round an obstacle tried since the bot last made progress; each tries another side and farther out. */
    private int detours;

    public BotObjectiveGoal(EntityNPCInterface npc)
    {
        this.npc = npc;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse()
    {
        if (--cooldown > 0)
            return false;
        cooldown = CHECK_INTERVAL;
        if (npc.level().isClientSide || !free())
            return false;
        order = TeamsBots.orderFor(npc).orElse(null);
        return order != null && away(order);
    }

    @Override
    public boolean canContinueToUse()
    {
        return order != null && free() && horizontalDistance(order.spot()) > arrival(order) * (NpcDrivers.isDriver(npc) ? 1D : 0.5D);
    }

    @Override
    public void start()
    {
        repath = 0;
        lastPosition = null;
        stalled = 0;
        detours = 0;
    }

    @Override
    public void tick()
    {
        if (--repath > 0 && !npc.getNavigation().isDone())
            return;
        repath = REPATH_INTERVAL;
        order = TeamsBots.orderFor(npc).orElse(order);
        if (order == null)
            return;
        Vec3 position = npc.position();
        if (routedTo == null || routedTo.distanceTo(order.spot()) > REPLAN_DISTANCE)
        {
            routedTo = order.spot();
            route = RoutePlanner.route(position, order.spot(), routePoints(), RoutePlanner.LINK_DISTANCE);
            routeIndex = 0;
        }
        routeIndex = RoutePlanner.advance(position, route, routeIndex, ROUTE_REACHED);
        Vec3 step = RoutePlanner.towards(position, route.get(routeIndex));
        if (stuck(position))
        {
            // Skip a route point it cannot reach, then try round the obstacle, on alternate sides and farther out.
            if (routeIndex < route.size() - 1)
                routeIndex++;
            step = RoutePlanner.detour(position, route.get(routeIndex), detours++);
        }
        double y = step.y;
        boolean flying = npc.getVehicle() instanceof ISeat seat && seat.getDriveableType().map(type -> type.getDriveableKind() == DriveableKind.PLANE && !type.isShip()).orElse(false);
        if (!flying && !order.role().flies() && order.role() != BotRole.NAVAL)
        {
            y = npc.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(step.x), (int) Math.floor(step.z));
            // An objective under a roof is reached below it, not on top.
            if (y > step.y + ROOF && step.distanceTo(order.spot()) < 1D && NpcCover.standable(npc.level(), BlockPos.containing(step)))
                y = step.y;
        }
        npc.getNavigation().moveTo(step.x, y, step.z, 1D);
    }

    @Override
    public void stop()
    {
        npc.getNavigation().stop();
        route = List.of();
        routedTo = null;
    }

    /**
     * Whether the bot has hardly moved over the last few path searches. Aircraft never count as stuck: they circle on
     * their own.
     */
    private boolean stuck(Vec3 position)
    {
        boolean moved = lastPosition == null || lastPosition.distanceTo(position) >= MOVED;
        lastPosition = position;
        if (moved || order == null || order.role().flies())
        {
            stalled = 0;
            if (moved)
                detours = 0;
            return false;
        }
        if (++stalled == STALLED_SEARCHES)
            TeamsBots.reportSquadRouteFailure(npc, npc.level().getGameTime());
        return stalled >= STALLED_SEARCHES;
    }

    /**
     * Whether the bot is free to move: alive, on foot or driving, and either not fighting and not pinned down by fire, or a squad
     * soldier still on its way, which fires as it walks on.
     */
    private boolean free()
    {
        if (!npc.isAlive() || npc.isKilled() || NpcMounts.seated(npc) && !NpcDrivers.isDriver(npc))
            return false;
        if (NpcDrivers.isDriver(npc))
            return npc.getTarget() == null;
        return npc.getTarget() == null ? !NpcSuppression.isPinned(npc) : TeamsBots.movesUnderFire(npc);
    }

    private boolean away(BotCommander.Order current)
    {
        return horizontalDistance(current.spot()) > arrival(current);
    }

    private double arrival(BotCommander.Order current)
    {
        if (NpcDrivers.isDriver(npc) && npc.getVehicle() instanceof ISeat seat && seat.getDriveable() != null)
            return Math.max(current.arrival(), Math.max(6D, seat.getDriveable().getBbWidth() * 0.5D + 4D));
        return current.arrival();
    }

    /** Blocks to a spot on the ground plane: an aircraft is there when it circles above it at any height. */
    private double horizontalDistance(Vec3 spot)
    {
        double dx = spot.x - npc.getX();
        double dz = spot.z - npc.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    private List<Vec3> routePoints()
    {
        MinecraftServer server = npc.getServer();
        return server == null ? List.of() : BotBattles.of(npc).map(battle -> BotCommander.markers(server, battle, BotMarkers.Type.ROUTE)).orElse(List.of());
    }
}
