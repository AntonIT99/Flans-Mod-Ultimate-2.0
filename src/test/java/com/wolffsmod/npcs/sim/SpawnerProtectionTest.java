package com.wolffsmod.npcs.sim;

import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SpawnerProtectionTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void onlyRegularJobChecksKeepClonesProtected()
    {
        Level level = mock(Level.class);
        Mob clone = mock(Mob.class, withSettings().extraInterfaces(SpawnerProtection.class));
        when(clone.level()).thenReturn(level);
        SpawnerProtection state = (SpawnerProtection) clone;
        doAnswer(call -> {
            long until = call.getArgument(0);
            when(state.wolffsmodnpcsProtectedUntil()).thenReturn(until);
            return null;
        }).when(state).wolffsmodnpcsProtectUntil(anyLong());

        assertFalse(SpawnerProtection.active(clone));
        SpawnerProtection.renew(clone);
        when(level.getGameTime()).thenReturn(80L);
        assertTrue(SpawnerProtection.active(clone));
        SpawnerProtection.renew(clone);
        when(level.getGameTime()).thenReturn(100L);
        assertTrue(SpawnerProtection.active(clone));
        when(level.getGameTime()).thenReturn(180L);
        assertFalse(SpawnerProtection.active(clone));
    }

    @Test
    void ignoresFailedSpawnsAndOtherMobs()
    {
        SpawnerProtection.renew(null);
        Mob mob = mock(Mob.class);
        SpawnerProtection.renew(mob);
        assertFalse(SpawnerProtection.active(mob));
    }
}
