package com.flansmodultimate.common.raytracing;

import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.common.raytracing.hits.DriveableHit;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class RiderInFrontOfHullTest
{
    private static final Vec3 ORIGIN = new Vec3(10, 1, 0);

    private final Driveable tank = mock(Driveable.class);
    private final Seat seat = mock(Seat.class);
    private final LivingEntity gunner = mock(LivingEntity.class);

    // Entity classes need Minecraft's registries.
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void aRoundThatWouldMeetTheHullPassesItsRider()
    {
        aboard();
        when(tank.attackFromBullet(any(), any())).thenReturn(List.of(mock(DriveableHit.class)));
        assertTrue(Raytracer.isInFrontOfOwnHull(gunner, ORIGIN, new Vec3(-38, 0, 0)));
    }

    @Test
    void aRoundThatMeetsOnlyTheRiderEndsThere()
    {
        aboard();
        when(tank.attackFromBullet(any(), any())).thenReturn(List.of());
        assertFalse(Raytracer.isInFrontOfOwnHull(gunner, ORIGIN, new Vec3(-38, 0, 0)));
    }

    @Test
    void aSlowRoundLooksForTheHullBeyondItsNextStep()
    {
        aboard();
        when(tank.attackFromBullet(any(), any())).thenReturn(List.of());
        Raytracer.isInFrontOfOwnHull(gunner, ORIGIN, new Vec3(-1, 0, 0));
        ArgumentCaptor<Vec3> looked = ArgumentCaptor.forClass(Vec3.class);
        verify(tank).attackFromBullet(eq(ORIGIN), looked.capture());
        assertEquals(-9D, looked.getValue().x, 1e-6);
    }

    @Test
    void someoneOnFootIsHitAsBefore()
    {
        assertFalse(Raytracer.isInFrontOfOwnHull(gunner, ORIGIN, new Vec3(-38, 0, 0)));
    }

    private void aboard()
    {
        when(gunner.getVehicle()).thenReturn(seat);
        when(seat.getDriveable()).thenReturn(tank);
    }
}
