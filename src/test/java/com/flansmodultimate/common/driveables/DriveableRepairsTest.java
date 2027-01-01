package com.flansmodultimate.common.driveables;

import com.flansmodultimate.common.driveables.collision.CollisionBox;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.Plane;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.server.level.ServerLevel;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DriveableRepairsTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void aircraftOnlyReceivePassiveRepairsWhenACarrierActuallySupportsThem()
    {
        Plane plane = mock(Plane.class);
        ServerLevel level = mock(ServerLevel.class);
        DriveableData data = mock(DriveableData.class);
        when(plane.level()).thenReturn(level);
        when(plane.getDriveableData()).thenReturn(data);
        DriveableType type = mock(DriveableType.class);
        when(plane.getConfigType()).thenReturn(type);
        when(plane.getBoundingBox()).thenReturn(new net.minecraft.world.phys.AABB(0, 0, 0, 1, 1, 1));
        DriveablePart part = new DriveablePart(EnumDriveablePart.CORE, new CollisionBox(1000F, 0, 0, 0, 16, 16, 16));
        part.damage(100F, false);
        for (int tick = 0; tick < 100; ++tick)
            part.tick();
        when(data.getParts()).thenReturn(Map.of(EnumDriveablePart.CORE, part));
        when(plane.canRepairPart(EnumDriveablePart.CORE)).thenReturn(true);
        when(plane.repairPart(eq(EnumDriveablePart.CORE), anyFloat())).thenAnswer(invocation -> part.repair(invocation.getArgument(1)) > 0F);
        when(level.getEntities(eq(plane), any(), any())).thenReturn(List.of());
        DriveableRepairs repairs = new DriveableRepairs();
        for (int tick = 0; tick < 40; ++tick)
            repairs.tick(plane, false, false);
        assertEquals(900F, part.getHealth());
        Driveable carrier = mock(Driveable.class);
        when(level.getEntities(eq(plane), any(), any())).thenReturn(List.of(carrier));
        for (int tick = 0; tick < 20; ++tick)
            repairs.tick(plane, false, false);
        assertEquals(915F, part.getHealth());
        part.damage(1000F, false);
        repairs.tick(plane, false, false);
        assertTrue(part.isDestroyed());
    }

    @Test
    void aShipWithoutACrewWorksAtFullPaceAndBuoyancyRecoveryScalesWithHp()
    {
        Driveable ship = mock(Driveable.class);
        DriveableData data = mock(DriveableData.class);
        DriveableType type = mock(DriveableType.class);
        ServerLevel level = mock(ServerLevel.class);
        when(ship.level()).thenReturn(level);
        when(ship.getDriveableData()).thenReturn(data);
        when(ship.getConfigType()).thenReturn(type);
        when(type.isEpicShip()).thenReturn(true);
        DriveablePart bow = new DriveablePart(EnumDriveablePart.BOW, new CollisionBox(1000F, 0, 0, 0, 16, 16, 16));
        DriveablePart buoyancy = new DriveablePart(EnumDriveablePart.BUOYANCY, new CollisionBox(6000F, 0, 0, 0, 16, 16, 16));
        bow.damage(100F, false);
        buoyancy.damage(1000F, false);
        for (int tick = 0; tick < 100; ++tick)
        {
            bow.tick();
            buoyancy.tick();
        }
        Map<EnumDriveablePart, DriveablePart> parts = Map.of(EnumDriveablePart.BOW, bow, EnumDriveablePart.BUOYANCY, buoyancy);
        when(data.getParts()).thenReturn(parts);
        when(data.getPart(EnumDriveablePart.BUOYANCY)).thenReturn(buoyancy);
        when(ship.canRepairPart(any())).thenReturn(true);
        when(ship.repairPart(any(), anyFloat())).thenAnswer(invocation ->
        {
            EnumDriveablePart part = invocation.getArgument(0);
            return parts.get(part).repair(invocation.getArgument(1)) > 0F;
        });
        DriveableRepairs repairs = new DriveableRepairs();
        for (int tick = 0; tick < 20; ++tick)
            repairs.tick(ship, false, true);
        assertEquals(925F, bow.getHealth());
        assertEquals(5100F, buoyancy.getHealth());
        buoyancy.damage(1F, false);
        for (int tick = 0; tick < 40; ++tick)
            repairs.tick(ship, false, false);
        assertEquals(5099F, buoyancy.getHealth());
    }

    @Test
    void aCrewIsReplacedOnlyWhileTheShipLiesStillAndItsGunsAreQuiet()
    {
        Driveable ship = mock(Driveable.class);
        DriveableData data = mock(DriveableData.class);
        ServerLevel level = mock(ServerLevel.class);
        when(ship.level()).thenReturn(level);
        when(ship.getDriveableData()).thenReturn(data);
        DriveablePart bow = new DriveablePart(EnumDriveablePart.BOW, new CollisionBox(1000F, 0, 0, 0, 16, 16, 16));
        DriveablePart core = new DriveablePart(EnumDriveablePart.CORE, new CollisionBox(1000F, 0, 0, 0, 16, 16, 16));
        bow.setCrewComplement(1100, 1000F);
        core.setCrewComplement(1100, 1000F);
        bow.damage(100F, false);
        core.damage(100F, false);
        when(data.getParts()).thenReturn(Map.of(EnumDriveablePart.BOW, bow, EnumDriveablePart.CORE, core));
        DriveableRepairs repairs = new DriveableRepairs();
        for (int tick = 0; tick < 30; ++tick)
            repairs.tick(ship, false, false);
        assertEquals(1000F, bow.getCrew(), 0.01F, "the guns are busy");
        when(ship.areWeaponBanksReady()).thenReturn(true);
        for (int tick = 0; tick < 30; ++tick)
            repairs.tick(ship, false, false);
        assertEquals(1010F, bow.getCrew(), 0.01F);
        assertEquals(1000F, core.getCrew(), 0.01F);
        when(ship.getThrottle()).thenReturn(0.5F);
        for (int tick = 0; tick < 30; ++tick)
            repairs.tick(ship, false, false);
        assertEquals(1010F, bow.getCrew(), 0.01F);
    }

    @Test
    void sessionRepairsEverySecondAndNeverRebuildsDestroyedParts()
    {
        Driveable driveable = mock(Driveable.class);
        DriveableData data = mock(DriveableData.class);
        DriveableType type = mock(DriveableType.class);
        ServerLevel level = mock(ServerLevel.class);
        when(driveable.level()).thenReturn(level);
        when(driveable.getDriveableData()).thenReturn(data);
        when(driveable.getConfigType()).thenReturn(type);
        DriveablePart part = new DriveablePart(EnumDriveablePart.CORE, new CollisionBox(1000F, 0, 0, 0, 16, 16, 16));
        part.damage(100F, false);
        for (int tick = 0; tick < 100; ++tick)
            part.tick();
        when(data.getParts()).thenReturn(Map.of(EnumDriveablePart.CORE, part));
        when(driveable.canRepairPart(EnumDriveablePart.CORE)).thenAnswer(invocation -> !part.isDestroyed() && part.getHealth() < part.getMaxHealth());
        when(driveable.repairPart(eq(EnumDriveablePart.CORE), anyFloat())).thenAnswer(invocation -> part.repair(invocation.getArgument(1)) > 0F);
        DriveableRepairs repairs = new DriveableRepairs();
        for (int tick = 0; tick < 19; ++tick)
            repairs.tick(driveable, true, false);
        assertEquals(900F, part.getHealth());
        repairs.tick(driveable, true, false);
        assertEquals(915F, part.getHealth());
        for (int tick = 0; tick < 20; ++tick)
            repairs.tick(driveable, true, false);
        assertEquals(930F, part.getHealth());
        part.damage(1F, false);
        repairs.tick(driveable, true, false);
        assertEquals(929F, part.getHealth());
        assertEquals(100, part.getRepairDelay());
        for (int tick = 0; tick < 100; ++tick)
            part.tick();
        for (int tick = 0; tick < 20; ++tick)
            repairs.tick(driveable, true, false);
        assertEquals(944F, part.getHealth());
        part.damage(1000F, false);
        for (int tick = 0; tick < 40; ++tick)
            repairs.tick(driveable, true, false);
        assertTrue(part.isDestroyed());
        assertEquals(0F, part.getHealth());
    }

    @Test
    void aRecoveryVehicleRepairsAnotherAndDoublesTheWorkOfItsOwnCrew()
    {
        Driveable driveable = mock(Driveable.class);
        DriveableData data = mock(DriveableData.class);
        ServerLevel level = mock(ServerLevel.class);
        when(driveable.level()).thenReturn(level);
        when(driveable.getDriveableData()).thenReturn(data);
        DriveablePart part = new DriveablePart(EnumDriveablePart.CORE, new CollisionBox(1000F, 0, 0, 0, 16, 16, 16));
        part.damage(100F, false);
        for (int tick = 0; tick < 100; ++tick)
            part.tick();
        when(data.getParts()).thenReturn(Map.of(EnumDriveablePart.CORE, part));
        when(driveable.canRepairPart(EnumDriveablePart.CORE)).thenReturn(true);
        when(driveable.repairPart(eq(EnumDriveablePart.CORE), anyFloat())).thenAnswer(invocation -> part.repair(invocation.getArgument(1)) > 0F);
        DriveableRepairs repairs = new DriveableRepairs();
        repairs.service();
        repairs.service();
        for (int tick = 0; tick < 60; ++tick)
            repairs.tick(driveable, false, false);
        assertEquals(915F, part.getHealth(), "one second of work, however many recovery vehicles there are");
        repairs.service();
        for (int tick = 0; tick < 20; ++tick)
            repairs.tick(driveable, true, false);
        assertEquals(945F, part.getHealth(), "both crews at work");
        when(driveable.getThrottle()).thenReturn(0.5F);
        repairs.service();
        for (int tick = 0; tick < 20; ++tick)
            repairs.tick(driveable, false, false);
        assertEquals(945F, part.getHealth(), "driving off");
    }

    @Test
    void aRecoveryVehicleRebuildsLostPartsOneByOneStartingWithTheRunningGear()
    {
        Driveable driveable = mock(Driveable.class);
        DriveableData data = mock(DriveableData.class);
        ServerLevel level = mock(ServerLevel.class);
        when(driveable.level()).thenReturn(level);
        when(driveable.getDriveableData()).thenReturn(data);
        Map<EnumDriveablePart, DriveablePart> parts = new EnumMap<>(EnumDriveablePart.class);
        for (EnumDriveablePart type : List.of(EnumDriveablePart.TURRET, EnumDriveablePart.LEFT_TRACK, EnumDriveablePart.ERA))
        {
            DriveablePart part = new DriveablePart(type, new CollisionBox(1000F, 0, 0, 0, 16, 16, 16));
            part.damage(1000F, false);
            parts.put(type, part);
        }
        when(data.getParts()).thenReturn(parts);
        when(driveable.canRepairPart(any())).thenAnswer(invocation -> parts.get(invocation.<EnumDriveablePart>getArgument(0)).getHealth() < 1000F);
        when(driveable.repairPart(any(), anyFloat())).thenAnswer(invocation -> parts.get(invocation.<EnumDriveablePart>getArgument(0)).repair(invocation.getArgument(1)) > 0F);
        DriveableRepairs repairs = new DriveableRepairs();
        work(repairs, driveable, DriveableRepairs.REBUILD_TICKS);
        assertTrue(parts.get(EnumDriveablePart.LEFT_TRACK).isDestroyed(), "a fresh hit holds the work up");
        for (int tick = 0; tick < 100; ++tick)
            parts.values().forEach(DriveablePart::tick);
        work(repairs, driveable, DriveableRepairs.REBUILD_TICKS - 1);
        assertTrue(parts.get(EnumDriveablePart.LEFT_TRACK).isDestroyed());
        work(repairs, driveable, 1);
        assertEquals(100F, parts.get(EnumDriveablePart.LEFT_TRACK).getHealth());
        assertTrue(parts.get(EnumDriveablePart.TURRET).isDestroyed());
        for (int tick = 0; tick < 400; ++tick)
            repairs.tick(driveable, true, false);
        assertTrue(parts.get(EnumDriveablePart.TURRET).isDestroyed(), "the vehicle's own crew rebuilds nothing");
        work(repairs, driveable, DriveableRepairs.REBUILD_TICKS);
        assertEquals(100F, parts.get(EnumDriveablePart.TURRET).getHealth());
        work(repairs, driveable, 2 * DriveableRepairs.REBUILD_TICKS);
        assertTrue(parts.get(EnumDriveablePart.ERA).isDestroyed(), "used up, so it is replaced in the menu");
    }

    private static void work(DriveableRepairs repairs, Driveable driveable, int ticks)
    {
        for (int tick = 0; tick < ticks; ++tick)
        {
            repairs.service();
            repairs.tick(driveable, false, false);
        }
    }
}
