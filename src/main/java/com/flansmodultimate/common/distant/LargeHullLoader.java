package com.flansmodultimate.common.distant;

import com.flansmodultimate.common.driveables.collision.DriveableSearch;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.common.types.InfoType;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;

/**
 * Keeps driveables with a large hull loaded while a player is near any part of the hull, in one of its seats included. The
 * level would otherwise unload them, and stop them in flight, as soon as their centre is out of everybody's view distance,
 * although the players still stand on the bow. Those parked in unloaded chunks are loaded as their hull comes near.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class LargeHullLoader
{
    private static final int INTERVAL = 20;
    private static final int MOVING_INTERVAL = 5;
    private static final int TICKET_LIFESPAN = 60;
    /** Enough for the chunk of the centre to tick its entities. */
    private static final int TICKET_DISTANCE = 3;
    /** How far ahead a flying hull has its path loaded, in ticks. A fast one would reach chunks that are not ready, and stand still in them. */
    private static final int LOOK_AHEAD = 40;
    private static final int CHUNK_SIZE = 16;
    /** Bounds the path of one that crosses space. */
    private static final int MAX_CHUNKS_AHEAD = 32;
    private static final double MOVING_SPEED_SQUARED = 0.01D;
    private static final TicketType<ChunkPos> TICKET = TicketType.create("flansmodultimate_large_hull", Comparator.comparingLong(ChunkPos::toLong), TICKET_LIFESPAN);

    /** Called at the end of every server tick. */
    public static void tick(MinecraftServer server, long tick)
    {
        if (tick % MOVING_INTERVAL != 0)
            return;
        boolean all = tick % INTERVAL == 0;
        double view = server.getPlayerList().getViewDistance() * 16D;
        for (ServerLevel level : server.getAllLevels())
        {
            if (level.players().isEmpty())
                continue;
            for (Driveable driveable : DriveableSearch.largeHulls(level))
            {
                Vec3 motion = driveable.getDeltaMovement();
                boolean moving = motion.horizontalDistanceSqr() > MOVING_SPEED_SQUARED;
                if (!moving && !all || !isNeeded(level, driveable.getX(), driveable.getZ(), driveable.getConfigType().getHullReach() + view))
                    continue;
                int steps = moving ? chunksAhead(motion.horizontalDistance()) : 0;
                Vec3 step = moving ? new Vec3(motion.x, 0D, motion.z).normalize().scale(CHUNK_SIZE) : Vec3.ZERO;
                loadPath(level, driveable, steps, step);
                // What stands on the bow would be left behind in a chunk that is not loaded.
                if (moving && driveable.getCollisionHelper() != null)
                    driveable.getCollisionHelper().getRiders().forEach(rider -> loadPath(level, rider, steps, step));
            }

            if (!all)
                continue;
            DistantParkedDriveables parked = DistantParkedDriveables.of(level);
            if (parked.size() == 0)
                continue;
            parked.forgetLoaded(level);
            parked.forEach(entry ->
            {
                if (InfoType.getInfoType(entry.contact().shortName()) instanceof DriveableType type && type.isLargeHull()
                    && isNeeded(level, entry.contact().x(), entry.contact().z(), type.getHullReach() + view))
                    load(level, entry.contact().x(), entry.contact().z());
            });
        }
    }

    private static void loadPath(ServerLevel level, Driveable driveable, int steps, Vec3 step)
    {
        for (int i = 0; i <= steps; i++)
            load(level, driveable.getX() + i * step.x, driveable.getZ() + i * step.z);
    }

    private static boolean isNeeded(ServerLevel level, double x, double z, double distance)
    {
        return level.players().stream().anyMatch(player -> isWithin(player.getX() - x, player.getZ() - z, distance));
    }

    private static void load(ServerLevel level, double x, double z)
    {
        ChunkPos chunk = new ChunkPos(BlockPos.containing(x, 0D, z));
        level.getChunkSource().addRegionTicket(TICKET, chunk, TICKET_DISTANCE, chunk);
    }

    /** How many chunks of its path a hull needs loaded at a speed in blocks per tick. */
    static int chunksAhead(double speed)
    {
        return Math.min(MAX_CHUNKS_AHEAD, (int) Math.ceil(speed * LOOK_AHEAD / CHUNK_SIZE));
    }

    static boolean isWithin(double dx, double dz, double distance)
    {
        return dx * dx + dz * dz <= distance * distance;
    }
}
