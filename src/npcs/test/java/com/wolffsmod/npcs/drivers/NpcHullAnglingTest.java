package com.wolffsmod.npcs.drivers;

import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.wolffsmod.npcs.sim.NpcCombatants;
import com.wolffsmod.npcs.tactics.NpcVehicleThreats;
import noppes.npcs.entity.EntityNPCInterface;
import noppes.npcs.entity.data.DataRanged;
import noppes.npcs.entity.data.DataStats;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NpcHullAnglingTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @AfterEach
    void forgetLevels()
    {
        NpcCombatants.clear();
    }

    @Test
    void theHullFacesTheNearestEnemyVehicleWithinRangeOfTheSharedList()
    {
        ServerLevel level = mock(ServerLevel.class);
        EntityNPCInterface tank = vehicle(level, Vec3.ZERO);
        tank.stats = mock(DataStats.class);
        tank.stats.ranged = mock(DataRanged.class);
        when(tank.stats.ranged.getRange()).thenReturn(60);
        EntityNPCInterface ally = vehicle(level, new Vec3(0D, 0D, 5D));
        EntityNPCInterface enemy = vehicle(level, new Vec3(20D, 0D, 0D));
        EntityNPCInterface farther = vehicle(level, new Vec3(-40D, 0D, 0D));
        EntityNPCInterface beyond = vehicle(level, new Vec3(0D, 0D, 70D));
        when(level.getAllEntities()).thenReturn(List.of(tank, ally, farther, enemy, beyond));
        try (var threats = mockStatic(NpcVehicleThreats.class); var drivers = mockStatic(NpcDrivers.class))
        {
            threats.when(() -> NpcVehicleThreats.platform(any())).thenAnswer(call -> call.getArgument(0));
            threats.when(() -> NpcVehicleThreats.groundVehicle(any())).thenReturn(true);
            for (EntityNPCInterface hostile : List.of(enemy, farther, beyond))
                drivers.when(() -> NpcDrivers.hostile(tank, hostile)).thenReturn(true);
            Vec3 ahead = new Vec3(0D, 0D, 1D);
            // The nearest enemy lies on one side, the next one on the other; the last is out of range.
            assertEquals(-65F, new NpcHullAngling().turn(tank, tank, ahead), 1.0E-3F);
            when(enemy.isAlive()).thenReturn(false);
            assertEquals(65F, new NpcHullAngling().turn(tank, tank, ahead), 1.0E-3F);
            when(farther.isAlive()).thenReturn(false);
            assertNull(new NpcHullAngling().turn(tank, tank, ahead));
        }
    }

    private static EntityNPCInterface vehicle(ServerLevel level, Vec3 position)
    {
        EntityNPCInterface vehicle = mock(EntityNPCInterface.class);
        UUID id = UUID.randomUUID();
        when(vehicle.getUUID()).thenReturn(id);
        when(vehicle.level()).thenReturn(level);
        when(vehicle.isAlive()).thenReturn(true);
        when(vehicle.position()).thenReturn(position);
        when(vehicle.distanceToSqr(any(Entity.class))).thenAnswer(call -> position.distanceToSqr(call.<Entity>getArgument(0).position()));
        when(level.getEntity(id)).thenReturn(vehicle);
        return vehicle;
    }

    @Test
    void anAngledHullHoldsItsFacing()
    {
        assertEquals(0F, NpcHullAngling.course(25F, false));
        assertEquals(0F, NpcHullAngling.course(-38F, false));
        assertEquals(0F, NpcHullAngling.course(12F, false));
    }

    @Test
    void aSideOnHullTurnsItsFrontToTheThreat()
    {
        assertEquals(65F, NpcHullAngling.course(90F, false));
        assertEquals(-65F, NpcHullAngling.course(-90F, false));
        assertEquals(145F, NpcHullAngling.course(170F, false), 1.0E-3F);
    }

    @Test
    void aTurnContinuesUntilTheHullSettlesAtItsAngle()
    {
        assertEquals(10F, NpcHullAngling.course(35F, true));
        assertEquals(0F, NpcHullAngling.course(28F, true));
        assertEquals(-15F, NpcHullAngling.course(10F, true));
    }
}
