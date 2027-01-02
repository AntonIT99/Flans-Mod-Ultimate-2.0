package com.flansmodultimate.common.driveables;

import com.flansmodultimate.common.driveables.TowBar.Fit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** What a hook takes, and how a trailer follows it. */
class TowBarTest
{
    /** From the axle to the end of the trail of a gun that is pulled tail first, in the model's frame. */
    private static final Vec3 TAIL = LegacyDriveableCoordinates.toLocal(new Vec3(-3D, -0.2D, 0D));
    private static final Vec3 SOUTH = new Vec3(0D, 0D, 1D);

    private static double degreesBetween(Vec3 a, Vec3 b)
    {
        return Math.toDegrees(Math.acos(Mth.clamp(a.normalize().dot(b.normalize()), -1D, 1D)));
    }

    @Test
    void aHookTakesWhatIsNearAndLightEnough()
    {
        assertEquals(Fit.FITS, TowBar.fit(new Vec3(2D, 0.5D, 0D), 1425D, 2000D));
        assertEquals(Fit.TOO_HEAVY, TowBar.fit(Vec3.ZERO, 7400D, 2000D));
        assertEquals(Fit.FITS, TowBar.fit(Vec3.ZERO, 7400D, 0D), "no limit");
        assertEquals(Fit.OUT_OF_REACH, TowBar.fit(new Vec3(3D, 0D, 0D), 1D, 0D));
        assertEquals(Fit.OUT_OF_REACH, TowBar.fit(new Vec3(0D, 2D, 0D), 1D, 0D));
    }

    @Test
    void aTrailerRollsOnTheAxleFarthestFromItsEye()
    {
        List<Vec3> wheels = List.of(new Vec3(1D, 0D, -0.3D), new Vec3(-1D, 0D, -0.3D), new Vec3(0D, 0D, 2D));
        Vec3 axle = TowBar.axle(wheels, new Vec3(0D, 0.5D, 2.2D));
        assertEquals(new Vec3(0D, 0D, -0.3D), axle);
        assertTrue(TowBar.isOnAxle(wheels.get(0), axle));
        assertFalse(TowBar.isOnAxle(wheels.get(2), axle), "the end of the trail is lifted");
        assertNull(TowBar.axle(List.of(), Vec3.ZERO));
    }

    @ParameterizedTest
    @ValueSource(doubles = {-170D, -90D, -20D, 0D, 35D, 90D, 135D})
    void theTailPointsAtTheHook(double degrees)
    {
        Vec3 wanted = SOUTH.yRot((float) Math.toRadians(degrees));
        for (Vec3 bar : List.of(TAIL, new Vec3(-TAIL.x, TAIL.y, -TAIL.z)))
        {
            Vec3 pointed = LegacyDriveableCoordinates.modelLocalToWorldDirection(bar, TowBar.yaw(bar, wanted), 0F, 0F);
            assertEquals(0D, degreesBetween(pointed.multiply(1D, 0D, 1D), wanted), 1.0E-2D);
        }
    }

    @Test
    void theTailIsLiftedToTheHook()
    {
        for (Vec3 bar : List.of(TAIL, new Vec3(-TAIL.x, TAIL.y, -TAIL.z)))
            assertEquals(0.3D, LegacyDriveableCoordinates.modelLocalToWorldDirection(bar, 40F, TowBar.pitch(bar, 0.3D), 0F).y, 1.0E-3D);
    }

    @Test
    void aTrailerFollowsInACurveAndNeverStandsAcross()
    {
        Vec3 aside = SOUTH.yRot((float) Math.toRadians(30D));
        assertEquals(0D, degreesBetween(TowBar.direction(aside, SOUTH, false), aside), 1.0E-3D);
        Vec3 folded = SOUTH.yRot((float) Math.toRadians(120D));
        assertEquals(TowBar.MAX_ANGLE, degreesBetween(TowBar.direction(folded, SOUTH, false), SOUTH), 1.0E-3D);
    }

    @Test
    void aTrailerStraightensInReverse()
    {
        Vec3 bar = SOUTH.yRot((float) Math.toRadians(40D));
        for (int tick = 0; tick < 60; tick++)
            bar = TowBar.direction(bar, SOUTH, true);
        assertTrue(degreesBetween(bar, SOUTH) < 1D);
    }

    @Test
    void aTrailerKeepsUpWithItsHook()
    {
        // A truck goes round in a circle; the gun's tail stays on the hook and its axle runs inside the truck's way.
        Vec3 axle = new Vec3(0D, 0D, -3D);
        for (int tick = 0; tick < 400; tick++)
        {
            double angle = tick * 0.02D;
            Vec3 hook = new Vec3(10D * (1D - Math.cos(angle)), 0D, 10D * Math.sin(angle));
            Vec3 ahead = new Vec3(Math.sin(angle), 0D, Math.cos(angle));
            axle = hook.subtract(TowBar.direction(hook.subtract(axle), ahead, false).scale(3D));
        }
        assertEquals(Math.sqrt(91D), axle.distanceTo(new Vec3(10D, 0D, 0D)), 0.1D);
    }

    @Test
    void aTrailerIsDrawnUpInSteps()
    {
        assertEquals(TowBar.CLOSING_SPEED, TowBar.step(new Vec3(2D, 1D, 0D), Vec3.ZERO).length(), 1.0E-9D);
        assertEquals(0.5D, TowBar.step(new Vec3(0.5D, 0D, 0D), new Vec3(0.5D, 0D, 0D)).length(), 1.0E-9D);
    }

    @Test
    void aCaughtTrailerHoldsTheTruckButLetsItBackUp()
    {
        Vec3 gap = new Vec3(0D, 0D, 1D);
        assertEquals(new Vec3(0.1D, -0.05D, 0D), TowBar.holdBack(new Vec3(0.1D, -0.05D, 0.4D), gap));
        assertEquals(new Vec3(0D, 0D, -0.4D), TowBar.holdBack(new Vec3(0D, 0D, -0.4D), gap));
        assertEquals(new Vec3(0D, 0D, 0.4D), TowBar.holdBack(new Vec3(0D, 0D, 0.4D), gap.scale(0.3D)), "slack");
    }
}
