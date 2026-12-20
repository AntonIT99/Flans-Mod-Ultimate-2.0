package com.flansmodultimate.common.driveables.weapons;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class MechaHandAimTest
{
    private static final double EPSILON = 1.0E-6D;

    @Test
    void roundFromALowHandReachesThePointTheDriverLooksAt()
    {
        // A battleship mecha: eyes 9 blocks up, hands under 5, looking at the ground 20 blocks ahead
        Vec3 eye = new Vec3(0D, 9D, 0D);
        Vec3 muzzle = new Vec3(3.6D, 4.8D, 0.8D);
        Vec3 point = new Vec3(0D, 0D, 20D);
        Vec3 look = point.subtract(eye).normalize();

        Vec3 direction = MechaHandAim.converge(muzzle, point, look);

        Vec3 landing = muzzle.add(direction.scale(muzzle.y / -direction.y));
        assertVector(point, landing);
        // Along the view it came down at about half the distance
        assertEquals(11.47D, muzzle.add(look.scale(muzzle.y / -look.y)).z, 0.01D);
    }

    @Test
    void pointBesideOrBehindTheMuzzleKeepsTheGunOnTheView()
    {
        Vec3 look = new Vec3(0D, 0D, 1D);

        assertSame(look, MechaHandAim.converge(new Vec3(2D, 5D, 4D), new Vec3(0D, 5D, 3D), look));
        assertSame(look, MechaHandAim.converge(new Vec3(2D, 5D, 4D), new Vec3(0D, 5D, 5.5D), look));
    }

    @Test
    void muzzleFollowsTheScaleTheGunIsDrawnAt()
    {
        assertVector(new Vec3(2.2D, 0.5D, 0D), MechaHandAim.muzzleExtension(1F, 1F, 1F));
        assertVector(new Vec3(3.4D, 1D, 0D), MechaHandAim.muzzleExtension(1F, 1F, 2F));
    }

    @Test
    void armStopsAtItsLimits()
    {
        assertEquals(15F, MechaHandAim.armPitch(60F, 90F, 15F));
        assertEquals(-45F, MechaHandAim.armPitch(-80F, 45F, 15F));
        assertEquals(10F, MechaHandAim.armPitch(10F, 90F, 15F));
    }

    private static void assertVector(Vec3 expected, Vec3 actual)
    {
        assertEquals(expected.x, actual.x, EPSILON);
        assertEquals(expected.y, actual.y, EPSILON);
        assertEquals(expected.z, actual.z, EPSILON);
    }
}
