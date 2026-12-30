package com.flansmodultimate.common.guns;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShotInheritanceTest
{
    private static final Vec3 SHIP = new Vec3(0D, 0D, 16D);

    private static float launch(float muzzle, Vec3 ship, Vec3 direction)
    {
        return ShotInheritance.launchSpeed(muzzle, ShotInheritance.along(ship, direction));
    }

    @Test
    void aShotGetsTheShareAlongItsBarrelOnly()
    {
        assertEquals(30F, launch(14F, SHIP, new Vec3(0D, 0D, 1D)), 1.0E-4F);
        assertEquals(14F, launch(14F, SHIP, new Vec3(1D, 0D, 0D)), 1.0E-4F);
        assertEquals(24F, launch(40F, SHIP, new Vec3(0D, 0D, -1D)), 1.0E-4F);
        assertEquals(14F, launch(14F, Vec3.ZERO, new Vec3(0D, 0D, 1D)), 1.0E-4F);
        assertEquals(30F, launch(14F, SHIP, new Vec3(0D, 0D, 5D)), 1.0E-4F, "the length of the direction does not count");
    }

    @Test
    void aShotAgainstTheFlightOfAFastShipStillLeavesTheBarrel()
    {
        assertEquals(1.4F, launch(14F, SHIP, new Vec3(0D, 0D, -1D)), 1.0E-4F);
    }

    @Test
    void noBoltIsSlowerThanItsShip()
    {
        for (float muzzle : new float[]{3F, 14F, 35F})
            assertTrue(launch(muzzle, SHIP, new Vec3(0D, 0D, 1D)) > SHIP.length());
    }
}
