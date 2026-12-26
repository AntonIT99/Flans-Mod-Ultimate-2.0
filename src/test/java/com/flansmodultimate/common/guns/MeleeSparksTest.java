package com.flansmodultimate.common.guns;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

class MeleeSparksTest
{
    private static final AABB TARGET = new AABB(-0.5D, 0D, 2D, 0.5D, 2D, 3D);
    private static final Vec3 EYE = new Vec3(0D, 1.6D, 0D);
    private static final Vec3 FORWARD = new Vec3(0D, 0D, 1D);

    @Test
    void sparksStartWhereTheAttackerLooksAtTheTarget()
    {
        Vec3 contact = MeleeSparks.contactPoint(EYE, FORWARD, TARGET);
        assertEquals(new Vec3(0D, 1.6D, 2D), contact);
        assertEquals(new Vec3(0D, 0D, -1D), MeleeSparks.outward(EYE, contact, FORWARD));
    }

    @Test
    void aSwingPastTheCrosshairStrikesTheNearestPointOfTheTarget()
    {
        assertEquals(new Vec3(0.5D, 1.6D, 2D), MeleeSparks.contactPoint(new Vec3(3D, 1.6D, 0D), FORWARD, TARGET));
    }

    @Test
    void anAttackerInsideTheTargetStillGetsADirection()
    {
        Vec3 inside = new Vec3(0D, 1D, 2.5D);
        Vec3 look = new Vec3(0D, 1D, 0D);
        assertEquals(look.reverse(), MeleeSparks.outward(inside, inside, look));
    }
}
