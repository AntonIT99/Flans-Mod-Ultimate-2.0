package com.flansmodultimate.common.raytracing;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

class MovingBlockImpulseTest
{
    @Test
    void momentumIsMassTimesSpeedAlongTheShot()
    {
        // A 10 kg shell at 40 blocks per tick, which is 800 m/s.
        Vec3 shell = MovingBlockImpulse.momentum(10_000F, 40F, new Vec3(0, 0, 3));
        assertEquals(0D, shell.distanceTo(new Vec3(0, 0, 8000)), 1e-6);
    }

    @Test
    void roundsWithoutMassOrSpeedCarryNone()
    {
        assertEquals(Vec3.ZERO, MovingBlockImpulse.momentum(0F, 40F, new Vec3(0, 0, 1)));
        assertEquals(Vec3.ZERO, MovingBlockImpulse.momentum(10F, 0F, new Vec3(0, 0, 1)));
        assertEquals(Vec3.ZERO, MovingBlockImpulse.momentum(10F, 40F, Vec3.ZERO));
    }
}
