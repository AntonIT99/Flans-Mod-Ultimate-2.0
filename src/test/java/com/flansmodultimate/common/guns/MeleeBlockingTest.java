package com.flansmodultimate.common.guns;

import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MeleeBlockingTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void theFrontIsWhereTheHeadLooksAndNotWhereTheBodyWalks()
    {
        LivingEntity soldier = mock(LivingEntity.class);
        when(soldier.getViewVector(1F)).thenReturn(new Vec3(1D, 0D, 0D));
        when(soldier.getLookAngle()).thenReturn(new Vec3(0D, 0D, 1D));
        assertTrue(MeleeBlocking.isFromFront(soldier, new Vec3(10D, 3D, 0D)));
        assertFalse(MeleeBlocking.isFromFront(soldier, new Vec3(0D, 0D, 10D)));
        assertFalse(MeleeBlocking.isFromFront(soldier, new Vec3(-10D, 0D, 0D)));
    }
}
