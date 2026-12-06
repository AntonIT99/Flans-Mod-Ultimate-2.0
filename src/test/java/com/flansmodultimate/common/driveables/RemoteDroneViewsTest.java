package com.flansmodultimate.common.driveables;

import com.flansmodultimate.common.entity.Plane;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** A remote drone pilot's chunks and entities come from around the drone they fly, and from around themselves otherwise. */
class RemoteDroneViewsTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    private static ServerPlayer player(ServerLevel level)
    {
        ServerPlayer player = mock(ServerPlayer.class);
        UUID id = UUID.randomUUID();
        when(player.getUUID()).thenReturn(id);
        when(player.level()).thenReturn(level);
        return player;
    }

    private static Plane drone(ServerLevel level, ServerPlayer pilot)
    {
        UUID pilotId = pilot.getUUID();
        Plane drone = mock(Plane.class);
        when(drone.isAlive()).thenReturn(true);
        when(drone.level()).thenReturn(level);
        when(drone.getRemotePilotId()).thenReturn(pilotId);
        return drone;
    }

    @Test
    void theViewFollowsTheDroneOnlyWhileThePlayerFliesIt()
    {
        ServerLevel level = mock(ServerLevel.class);
        ServerPlayer pilot = player(level);
        UUID pilotId = pilot.getUUID();
        Plane drone = drone(level, pilot);
        assertSame(pilot, RemoteDroneViews.viewAnchor(pilot));

        RemoteDroneViews.begin(pilot, drone);
        assertSame(drone, RemoteDroneViews.viewAnchor(pilot));

        when(drone.getRemotePilotId()).thenReturn(null);
        assertSame(pilot, RemoteDroneViews.viewAnchor(pilot), "the flight ended before the view was handed back");
        ServerLevel elsewhere = mock(ServerLevel.class);
        when(drone.getRemotePilotId()).thenReturn(pilotId);
        when(drone.level()).thenReturn(elsewhere);
        assertSame(pilot, RemoteDroneViews.viewAnchor(pilot), "a drone in another dimension is out of view");
        when(drone.level()).thenReturn(level);
        when(drone.isAlive()).thenReturn(false);
        assertSame(pilot, RemoteDroneViews.viewAnchor(pilot), "a destroyed drone sends nothing");

        when(drone.isAlive()).thenReturn(true);
        RemoteDroneViews.end(pilot.getUUID(), drone);
        assertSame(pilot, RemoteDroneViews.viewAnchor(pilot));
    }

    @Test
    void endingAnOldFlightLeavesANewerOneAlone()
    {
        ServerLevel level = mock(ServerLevel.class);
        ServerPlayer pilot = player(level);
        Plane first = drone(level, pilot);
        Plane second = drone(level, pilot);
        RemoteDroneViews.begin(pilot, first);
        RemoteDroneViews.begin(pilot, second);
        RemoteDroneViews.end(pilot.getUUID(), first);
        assertSame(second, RemoteDroneViews.viewAnchor(pilot));
        RemoteDroneViews.end(pilot.getUUID(), second);
    }
}
