package com.flansmodultimate.common.driveables.physics;

import com.flansmodultimate.common.driveables.LegacyDriveableCoordinates;
import com.flansmodultimate.common.raytracing.RotatedAxes;
import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

class QuadcopterPhysicsTest
{
    /** The Tyrants and Plebeians FPV drone: 120 km/h, 10 m/s climb, 35 degrees of tilt, 10 degrees of yaw a tick. */
    private static final QuadcopterPhysics.Profile FPV = new QuadcopterPhysics.Profile(120F, 10F, 35F, 10F);
    private static final Vec3 EAST = new Vec3(1D, 0D, 0D);
    private static final double EPSILON = 1.0E-6D;

    private static QuadcopterPhysics.Step fly(QuadcopterPhysics.State state, QuadcopterPhysics.Controls controls, int ticks)
    {
        QuadcopterPhysics.Step step = null;
        Vec3 velocity = Vec3.ZERO;
        float pitch = 0F;
        float roll = 0F;
        for (int tick = 0; tick < ticks; tick++)
        {
            step = QuadcopterPhysics.step(state, FPV, controls, new QuadcopterPhysics.Flight(true, true, velocity, EAST, pitch, roll, 1D));
            velocity = step.velocity();
            pitch = step.pitchUp();
            roll = step.rollRight();
        }
        return step;
    }

    @Test
    void aPoweredDroneLeftAloneHoldsItsHeight()
    {
        QuadcopterPhysics.Step step = fly(new QuadcopterPhysics.State(), QuadcopterPhysics.Controls.NONE, 40);
        assertEquals(0D, step.velocity().length(), EPSILON);
        assertEquals(0F, step.rollRight(), 1.0E-4F);
    }

    @Test
    void theThrottleClimbsAtTheAuthoredRateWithinFiveTicks()
    {
        QuadcopterPhysics.State state = new QuadcopterPhysics.State();
        QuadcopterPhysics.Controls climb = new QuadcopterPhysics.Controls(0F, 0F, 1F, 0F, 0F);
        assertEquals(0.1D, fly(state, climb, 1).velocity().y, EPSILON, "the first tick builds a fifth of the rate");
        assertEquals(0.5D, fly(new QuadcopterPhysics.State(), climb, 5).velocity().y, EPSILON, "10 m/s is half a block a tick");
        assertEquals(0.5D, fly(new QuadcopterPhysics.State(), climb, 30).velocity().y, EPSILON);
    }

    @Test
    void forwardFliesAlongTheHeadingUpToTheTopSpeed()
    {
        QuadcopterPhysics.Step step = fly(new QuadcopterPhysics.State(), new QuadcopterPhysics.Controls(1F, 0F, 0F, 0F, 0F), 200);
        assertEquals(120D / 72D, step.velocity().x, 1.0E-4D, "120 km/h is the fork's 120 / 72 blocks a tick");
        assertEquals(0D, step.velocity().z, EPSILON);
        assertEquals(0D, step.velocity().y, EPSILON, "a level nose keeps the height");
    }

    @Test
    void aStrafeToTheRightMovesAcrossTheHeadingAndBanksUpToThirtyDegrees()
    {
        QuadcopterPhysics.Step step = fly(new QuadcopterPhysics.State(), new QuadcopterPhysics.Controls(0F, 1F, 0F, 0F, 0F), 60);
        assertTrue(step.velocity().z > 0.5D, "the right of east is south");
        assertEquals(0D, step.velocity().x, EPSILON);
        assertEquals(30F, step.rollRight(), 1.0E-4F, "the fork never banks a quadcopter beyond 30 degrees");
    }

    @Test
    void theNoseIsHeldWhereThePilotPitchesItAndForwardFollowsIt()
    {
        QuadcopterPhysics.State state = new QuadcopterPhysics.State();
        QuadcopterPhysics.Step tilted = QuadcopterPhysics.step(state, FPV, new QuadcopterPhysics.Controls(0F, 0F, 0F, 0F, -1F), new QuadcopterPhysics.Flight(true, true, Vec3.ZERO, EAST, 0F, 0F, 1D));
        assertEquals(-10F, tilted.pitchUp(), 1.0E-4F);
        assertEquals(-80F, QuadcopterPhysics.step(state, FPV, QuadcopterPhysics.Controls.NONE, new QuadcopterPhysics.Flight(true, true, Vec3.ZERO, EAST, -85F, 0F, 1D)).pitchUp(), 1.0E-4F);

        QuadcopterPhysics.State diving = new QuadcopterPhysics.State();
        Vec3 velocity = Vec3.ZERO;
        for (int tick = 0; tick < 20; tick++)
            velocity = QuadcopterPhysics.step(diving, FPV, new QuadcopterPhysics.Controls(1F, 0F, 0F, 0F, 0F), new QuadcopterPhysics.Flight(true, true, velocity, EAST, -30F, 0F, 1D)).velocity();
        assertTrue(velocity.y < -0.1D, "flying forward with the nose down descends");
    }

    @Test
    void theRudderTurnsAtTheYawRate()
    {
        assertEquals(10F, QuadcopterPhysics.step(new QuadcopterPhysics.State(), FPV, new QuadcopterPhysics.Controls(0F, 0F, 0F, 1F, 0F), new QuadcopterPhysics.Flight(true, true, Vec3.ZERO, EAST, 0F, 0F, 1D)).yawRight(),
            1.0E-4F);
    }

    @Test
    void anUnpoweredDroneIgnoresItsSticksAndFallsAtMostAtItsSinkRate()
    {
        QuadcopterPhysics.State state = new QuadcopterPhysics.State();
        QuadcopterPhysics.Controls full = new QuadcopterPhysics.Controls(1F, 1F, 1F, 1F, 1F);
        QuadcopterPhysics.Step step = QuadcopterPhysics.step(state, FPV, full, new QuadcopterPhysics.Flight(false, true, Vec3.ZERO, EAST, 0F, 0F, 1D));
        assertEquals(-0.06D, step.velocity().y, EPSILON);
        assertEquals(0F, step.yawRight());
        assertEquals(0F, step.pitchUp());
        Vec3 velocity = Vec3.ZERO;
        for (int tick = 0; tick < 40; tick++)
            velocity = QuadcopterPhysics.step(state, FPV, full, new QuadcopterPhysics.Flight(false, true, velocity, EAST, 0F, 0F, 1D)).velocity();
        assertEquals(-0.5D, velocity.y, EPSILON);
    }

    @Test
    void onTheGroundItOnlyRisesOnTheThrottle()
    {
        QuadcopterPhysics.Step step = QuadcopterPhysics.step(new QuadcopterPhysics.State(), FPV, new QuadcopterPhysics.Controls(1F, 0F, -1F, 0F, 0F), new QuadcopterPhysics.Flight(true, false, new Vec3(0.5D, -0.2D, 0D), EAST, 0F, 0F, 1D));
        assertEquals(0.4D, step.velocity().x, EPSILON, "ground drag, and no thrust builds up while landed");
        assertTrue(step.velocity().y > -0.2D);
    }

    /** The attitude read off the airframe must be the one the plane's local rotations produced, or levelling it would tip it over. */
    @Test
    void theMeasuredAttitudeMatchesThePlanesLocalRotations()
    {
        Vec3 noseLocal = LegacyDriveableCoordinates.applyPlaneModelFacing(LegacyDriveableCoordinates.toLocal(new Vec3(1D, 0D, 0D)));
        Vec3 roofLocal = LegacyDriveableCoordinates.toLocal(new Vec3(0D, 1D, 0D));
        RotatedAxes axes = new RotatedAxes(37F, 0F, 0F);
        Vec3 levelNose = LegacyDriveableCoordinates.modelLocalToWorldDirection(noseLocal, axes.getYaw(), axes.getPitch(), axes.getRoll());
        // The helicopter controls pitch the nose up with a positive local pitch and bank right with a negative local roll.
        axes.rotateLocalPitch(12F);
        axes.rotateLocalRoll(-20F);
        Vec3 nose = LegacyDriveableCoordinates.modelLocalToWorldDirection(noseLocal, axes.getYaw(), axes.getPitch(), axes.getRoll());
        Vec3 roof = LegacyDriveableCoordinates.modelLocalToWorldDirection(roofLocal, axes.getYaw(), axes.getPitch(), axes.getRoll());
        assertEquals(12F, QuadcopterPhysics.pitchUp(nose), 0.01F);
        assertEquals(20F, QuadcopterPhysics.rollRight(nose, roof), 0.01F);

        axes.rotateLocalRoll(20F);
        axes.rotateLocalPitch(-12F);
        Vec3 levelled = LegacyDriveableCoordinates.modelLocalToWorldDirection(noseLocal, axes.getYaw(), axes.getPitch(), axes.getRoll());
        assertEquals(0D, levelled.subtract(levelNose).length(), 1.0E-4D, "undoing the roll then the pitch levels the airframe on its heading");
    }
}
