package com.flansmodultimate.common.raytracing;

import com.flansmodultimate.common.FlanDamageSources;
import com.flansmodultimate.common.driveables.damage.VehicleMeleeDamage;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.common.types.BulletType;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Energy blades and thrown spears go through a hull to its crew, unless the machine can be stabbed. */
class BladeThroughHullTest
{
    private final Driveable tank = mock(Driveable.class);
    private final DriveableType tankType = mock(DriveableType.class);
    private final Seat seat = mock(Seat.class);
    private final LivingEntity gunner = mock(LivingEntity.class);
    private final Level level = mock(Level.class);
    private final BulletType round = mock(BulletType.class);

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @BeforeEach
    void crewTheTank()
    {
        when(tank.getConfigType()).thenReturn(tankType);
        when(seat.getDriveable()).thenReturn(tank);
        when(gunner.getVehicle()).thenReturn(seat);
        when(gunner.level()).thenReturn(level);
    }

    @Test
    void onlyABladePassesAndOnlyWhereItCannotStab()
    {
        assertFalse(Raytracer.passesHull(round, tank));
        assertFalse(Raytracer.passesHull(null, tank));
        when(round.isSwordEnergy()).thenReturn(true);
        assertTrue(Raytracer.passesHull(round, tank));
        when(tankType.isCanStab()).thenReturn(true);
        assertFalse(Raytracer.passesHull(round, tank));
    }

    @Test
    void theCrewIsOnlyProtectedFromWhatTheHullStops()
    {
        DamageSource hit = mock(DamageSource.class);
        when(hit.getMsgId()).thenReturn("shootable");
        assertTrue(VehicleMeleeDamage.protectRider(gunner, hit, 5F));
        try (MockedStatic<FlanDamageSources> sources = mockStatic(FlanDamageSources.class))
        {
            sources.when(() -> FlanDamageSources.passesHulls(hit)).thenReturn(true);
            assertFalse(VehicleMeleeDamage.protectRider(gunner, hit, 5F));
            when(tankType.isCanStab()).thenReturn(true);
            assertTrue(VehicleMeleeDamage.protectRider(gunner, hit, 5F));
        }
    }
}
