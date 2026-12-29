package com.flansmodultimate.common.guns;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

class MuzzlePathTest
{
    private static final double EPSILON = 1.0E-9D;
    private static final Vec3 EYE = new Vec3(10D, 65D, -4D);
    private static final Vec3 AHEAD = new Vec3(3D, 0D, 0D);

    @Test
    void startsAtTheMuzzleAndMeetsTheTruePathAtTheTarget()
    {
        Vec3 muzzle = EYE.add(1D, -0.3D, 0.4D);
        MuzzlePath path = aimed(20D, muzzle);

        assertTrue(path.isOffset());
        assertPoint(muzzle, EYE.add(path.offsetAt(0D)));
        assertPoint(new Vec3(0.5D, -0.15D, 0.2D), path.offsetAt(10D));
        assertEquals(Vec3.ZERO, path.offsetAt(20D));
        assertEquals(Vec3.ZERO, path.offsetAt(500D));
        assertPoint(muzzle.subtract(EYE), path.offsetAt(-2D));
    }

    @Test
    void neverComesBackOnceTheRoundIsTurnedRound()
    {
        MuzzlePath path = aimed(20D, EYE.add(0D, -0.5D, 0D));
        path.advance(15D);
        path.advance(15D);
        assertEquals(30D, path.flown(), EPSILON);
        assertEquals(Vec3.ZERO, path.offsetAt(path.flown()));
    }

    @Test
    void reachesTheMuzzleOfAGiantShooter()
    {
        Vec3 muzzle = EYE.add(2.2D, 1.4D, 1.1D);
        assertPoint(muzzle, EYE.add(aimed(30D, muzzle).offsetAt(0D)));
    }

    @Test
    void aMuzzlePastTheTargetDoesNotMakeTheRoundFlyBackwards()
    {
        MuzzlePath path = aimed(1D, EYE.add(2D, -0.3D, 0D));
        assertPoint(new Vec3(0.5D, -0.3D, 0D), path.offsetAt(0D));
        double previous = path.offsetAt(0D).x;
        for (double flown = 0.1D; flown <= 1D; flown += 0.1D)
        {
            double x = flown + path.offsetAt(flown).x;
            assertTrue(x > previous);
            previous = x;
        }
    }

    @Test
    void staysOnTheTruePathWithoutAUsableMuzzle()
    {
        assertFalse(aimed(20D, null).isOffset());
        assertFalse(aimed(20D, EYE.add(0D, 40D, 0D)).isOffset());
        assertFalse(aimed(20D, new Vec3(Double.NaN, 0D, 0D)).isOffset());
        assertFalse(aimed(0D, EYE.add(1D, 0D, 0D)).isOffset());
        assertEquals(Vec3.ZERO, aimed(0D, EYE.add(1D, 0D, 0D)).offsetAt(0D));
    }

    @Test
    void followsTheMuzzleUntilItsTrailHasBegun()
    {
        Vec3 raised = EYE.add(1D, -0.3D, 0.4D);
        MuzzlePath path = aimed(20D, EYE.add(1D, -1.2D, 0.4D));
        path.aimFrom(raised);
        path.settle();
        path.aimFrom(EYE.add(1.3D, -0.7D, 0.1D));
        assertPoint(raised, EYE.add(path.offsetAt(0D)));
        path.aimFrom(null);
        assertPoint(raised, EYE.add(path.offsetAt(0D)));
    }

    @Test
    void stillTakesAMuzzleThatIsKnownLate()
    {
        MuzzlePath path = aimed(20D, null);
        path.settle();
        Vec3 muzzle = EYE.add(1D, -0.3D, 0.4D);
        path.aimFrom(muzzle);
        assertPoint(muzzle, EYE.add(path.offsetAt(0D)));
    }

    private static MuzzlePath aimed(double reach, Vec3 muzzle)
    {
        MuzzlePath path = new MuzzlePath(EYE, AHEAD, reach);
        path.aimFrom(muzzle);
        return path;
    }

    private static void assertPoint(Vec3 expected, Vec3 actual)
    {
        assertEquals(0D, expected.distanceTo(actual), EPSILON, () -> expected + " but was " + actual);
    }
}
