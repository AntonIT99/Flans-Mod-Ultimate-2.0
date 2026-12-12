package com.flansmodultimate.common.driveables;

import com.flansmodultimate.common.entity.Plane;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Where the server streams a remote drone pilot's world from: the drone they fly, not where they stand. While they fly, the chunk map
 * sends them the chunks and entities around the drone and centres their client's chunk cache on it, so the drone can fly anywhere in
 * the dimension, as the fork's chunk watchers let it. Their body stays loaded through a chunk ticket of its own. Server side.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class RemoteDroneViews
{
    private static final Map<UUID, Plane> FLOWN = new ConcurrentHashMap<>();

    public static void begin(ServerPlayer pilot, Plane drone)
    {
        FLOWN.put(pilot.getUUID(), drone);
    }

    public static void end(UUID pilot, Plane drone)
    {
        FLOWN.remove(pilot, drone);
    }

    /** @return the drone the player flies from afar in their own dimension, or null */
    @Nullable
    public static Plane flown(ServerPlayer pilot)
    {
        Plane drone = FLOWN.get(pilot.getUUID());
        return drone != null && drone.isAlive() && drone.level() == pilot.level() && pilot.getUUID().equals(drone.getRemotePilotId()) ? drone : null;
    }

    /** @return the entity the player's chunks and tracked entities are centred on: the drone they fly, or themselves */
    public static Entity viewAnchor(ServerPlayer player)
    {
        Plane drone = flown(player);
        return drone == null ? player : drone;
    }
}
