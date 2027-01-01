package com.flansmodultimate.common.entity;

import com.flansmodultimate.common.entity.CompanionSavedData.Place;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Finds the companion aircraft a player calls, also where nobody is around to keep it loaded. Server side. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class Companions
{
    private static final TicketType<ChunkPos> TICKET = TicketType.create("flansmodultimate_companion", Comparator.comparingLong(ChunkPos::toLong), 60);
    private static final int TICKET_INTERVAL = 10;
    private static final int TICKET_DISTANCE = 3;
    /** Ticks a companion may take to load. */
    private static final int LOADING_TICKS = 400;
    private static final String TEXT = "message.flansmodultimate.companion.";

    /** Companions that were called and do not run yet, by who called them. */
    private static final Map<UUID, Call> CALLS = new HashMap<>();

    private record Call(UUID companion, Place place, int until)
    {}

    /** The companion key of a player on foot. */
    public static void call(ServerPlayer player)
    {
        if (player.isSpectator() || Driveable.ofRiddenEntity(player.getVehicle()) != null)
            return;
        ServerLevel level = player.serverLevel();
        Plane near = nearest(player, level);
        Map.Entry<UUID, Place> away = nearestAway(player, level);
        if (near != null && (away == null || near.distanceToSqr(player) <= away.getValue().position().distToCenterSqr(player.position())))
        {
            CALLS.remove(player.getUUID());
            if (isRunning(near, level))
                command(near, player);
            else
                CALLS.put(player.getUUID(), new Call(near.getUUID(), new Place(player.getUUID(), level.dimension(), near.blockPosition()), level.getServer().getTickCount() + LOADING_TICKS));
            return;
        }
        if (away == null)
            away = elsewhere(player, level);
        if (away != null)
        {
            CALLS.put(player.getUUID(), new Call(away.getKey(), away.getValue(), level.getServer().getTickCount() + LOADING_TICKS));
            return;
        }
        boolean any = !CompanionSavedData.get(level.getServer()).of(player.getUUID()).isEmpty();
        tell(player, any ? "out_of_reach" : "none");
    }

    /** @return whether it gets to act on an order. Far from every player it is loaded, but stands still. */
    private static boolean isRunning(Plane plane, ServerLevel level)
    {
        PlaneCompanion companion = plane.getCompanion();
        return companion != null && companion.isReady() && level.isPositionEntityTicking(plane.blockPosition());
    }

    private static void command(Plane plane, ServerPlayer player)
    {
        PlaneCompanion companion = plane.getCompanion();
        if (companion != null)
            companion.call(player);
    }

    private static void tell(ServerPlayer player, String message)
    {
        player.displayClientMessage(Component.translatable(TEXT + message), true);
    }

    private static boolean isTheirs(Plane plane, ServerPlayer player)
    {
        return plane.getCompanion() != null && player.getUUID().equals(plane.ownerId) && plane.isAlive() && !plane.isWreck();
    }

    /** @return the nearest loaded one in the player's world, one that is free before one somebody sits in */
    @Nullable
    private static Plane nearest(ServerPlayer player, ServerLevel level)
    {
        Plane nearest = null;
        for (Entity entity : level.getAllEntities())
        {
            if (!(entity instanceof Plane plane) || !isTheirs(plane, player))
                continue;
            if (nearest == null || nearest.hasRider() && !plane.hasRider() || nearest.hasRider() == plane.hasRider() && plane.distanceToSqr(player) < nearest.distanceToSqr(player))
                nearest = plane;
        }
        return nearest;
    }

    /** @return the nearest one in the player's world that is not loaded */
    @Nullable
    private static Map.Entry<UUID, Place> nearestAway(ServerPlayer player, ServerLevel level)
    {
        return CompanionSavedData.get(level.getServer()).of(player.getUUID()).entrySet().stream()
            .filter(entry -> entry.getValue().level().equals(level.dimension()) && level.getEntity(entry.getKey()) == null)
            .min(Comparator.comparingDouble(entry -> entry.getValue().position().distToCenterSqr(player.position()))).orElse(null);
    }

    /** @return one in another world that gets to the player's by itself */
    @Nullable
    private static Map.Entry<UUID, Place> elsewhere(ServerPlayer player, ServerLevel level)
    {
        MinecraftServer server = level.getServer();
        return CompanionSavedData.get(server).of(player.getUUID()).entrySet().stream().filter(entry ->
        {
            ServerLevel from = server.getLevel(entry.getValue().level());
            return from != null && from != level && PlaneAutopilot.wayToOwner(from, player) != null;
        }).findFirst().orElse(null);
    }

    /** Goes on with the calls of companions that do not run yet. */
    public static void tick(MinecraftServer server)
    {
        if (!CALLS.isEmpty())
            CALLS.entrySet().removeIf(entry -> isAnswered(server, server.getPlayerList().getPlayer(entry.getKey()), entry.getValue()));
    }

    private static boolean isAnswered(MinecraftServer server, @Nullable ServerPlayer player, Call call)
    {
        ServerLevel level = server.getLevel(call.place.level());
        if (player == null || level == null)
            return true;
        if (level.getEntity(call.companion) instanceof Plane plane && (isRunning(plane, level) || !isTheirs(plane, player)))
        {
            if (isTheirs(plane, player))
                command(plane, player);
            return true;
        }
        ChunkPos chunk = new ChunkPos(call.place.position());
        if (server.getTickCount() % TICKET_INTERVAL == 0)
        {
            // A level without players stops ticking its entities after 300 ticks.
            level.resetEmptyTime();
            level.getChunkSource().addRegionTicket(TICKET, chunk, TICKET_DISTANCE, chunk);
        }
        if (server.getTickCount() < call.until)
            return false;
        if (level.areEntitiesLoaded(chunk.toLong()) && level.getEntity(call.companion) == null)
            CompanionSavedData.get(server).forget(call.companion);
        tell(player, "out_of_reach");
        return true;
    }

    public static void clear()
    {
        CALLS.clear();
    }
}
