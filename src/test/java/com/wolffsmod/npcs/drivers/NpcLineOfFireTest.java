package com.wolffsmod.npcs.drivers;

import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.wolffsmod.npcs.sim.NpcSight;
import noppes.npcs.entity.EntityNPCInterface;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NpcLineOfFireTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void theLineIsTracedEveryFewTicksAndAtOnceForAnotherTarget()
    {
        ServerLevel level = mock(ServerLevel.class);
        EntityNPCInterface npc = mock(EntityNPCInterface.class);
        when(npc.level()).thenReturn(level);
        LivingEntity first = target(1);
        LivingEntity second = target(2);
        NpcLineOfFire line = new NpcLineOfFire();
        try (var sight = mockStatic(NpcSight.class))
        {
            sight.when(() -> NpcSight.unobstructed(eq(level), any(), any(), eq(npc))).thenReturn(true);
            for (long tick = 0; tick < NpcLineOfFire.INTERVAL; tick++)
            {
                when(level.getGameTime()).thenReturn(tick);
                assertTrue(line.clear(npc, Vec3.ZERO, first));
            }
            sight.verify(() -> NpcSight.unobstructed(eq(level), any(), any(), eq(npc)), times(1));
            sight.when(() -> NpcSight.unobstructed(eq(level), any(), any(), eq(npc))).thenReturn(false);
            assertFalse(line.clear(npc, Vec3.ZERO, second));
            sight.when(() -> NpcSight.unobstructed(eq(level), any(), any(), eq(npc))).thenReturn(true);
            when(level.getGameTime()).thenReturn(2L * NpcLineOfFire.INTERVAL);
            assertTrue(line.clear(npc, Vec3.ZERO, second));
        }
    }

    private static LivingEntity target(int id)
    {
        LivingEntity target = mock(LivingEntity.class);
        when(target.getId()).thenReturn(id);
        when(target.getBoundingBox()).thenReturn(new AABB(0D, 0D, 0D, 1D, 2D, 1D));
        return target;
    }
}
