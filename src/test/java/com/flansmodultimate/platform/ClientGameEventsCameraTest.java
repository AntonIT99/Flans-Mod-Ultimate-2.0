package com.flansmodultimate.platform;

import com.flansmodultimate.common.entity.Vehicle;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.flansmodultimate.platform.event.ClientGameEvents;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.client.Camera;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ClientGameEventsCameraTest
{
    private static final float UPSTREAM_DISTANCE = 11F;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void preservesAnUpstreamZoomUnlessAFlanVehicleSuppliesADistance()
    {
        LocalPlayer player = mock(LocalPlayer.class);
        Entity otherMount = mock(Entity.class);
        Vehicle vehicle = mock(Vehicle.class);
        Camera camera = mock(Camera.class);
        when(camera.getEntity()).thenReturn(player);

        when(player.getVehicle()).thenReturn(otherMount);
        assertEquals(UPSTREAM_DISTANCE, distance(camera));

        when(player.getVehicle()).thenReturn(vehicle);
        when(vehicle.getCameraDistance()).thenReturn(18F, 80F, Float.NaN);
        assertEquals(18F, distance(camera));
        assertEquals(64F, distance(camera));
        assertEquals(UPSTREAM_DISTANCE, distance(camera));
    }

    private static float distance(Camera camera)
    {
        CalculateDetachedCameraDistanceEvent event = new CalculateDetachedCameraDistanceEvent(camera, false, 1F, UPSTREAM_DISTANCE);
        ClientGameEvents.onDetachedCameraDistance(event);
        return event.getDistance();
    }
}
