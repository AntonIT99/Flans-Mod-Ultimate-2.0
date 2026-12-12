package com.flansmodultimate.common.guns;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

class RotorcraftDroneFlightTest
{
    private static final RotorcraftDroneTuning TUNING = new RotorcraftDroneTuning();
    /** Level, straight along the launch heading, south. */
    private static final Vec3 AHEAD = new Vec3(0D, 0D, 1D);
    private static final double EPSILON = 1.0E-6D;

    /** Flies {@code ticks} ticks from a hover at the origin, launched heading south, and returns the last step. */
    private static RotorcraftDroneFlight.Step fly(RotorcraftDroneFlight flight, RotorcraftDroneTuning tuning, RotorcraftDroneFlight.Commands commands, int ticks, Vec3[] position)
    {
        RotorcraftDroneFlight.Step step = null;
        Vec3 velocity = new Vec3(0D, 0D, 0.01D);
        float yaw = 0F;
        float pitch = 0F;
        for (int tick = 0; tick < ticks; tick++)
        {
            step = flight.step(tuning, commands, new RotorcraftDroneFlight.Body(position[0], velocity, yaw, pitch, 0.99D));
            if (step.selfDestruct())
                return step;
            velocity = step.velocity();
            yaw = step.yaw();
            pitch = step.pitch();
            position[0] = position[0].add(velocity);
        }
        return step;
    }

    private static Vec3[] origin()
    {
        return new Vec3[] {Vec3.ZERO};
    }

    @Test
    void aLevelAimAndNeutralCollectiveHoldTheDroneWhereItIs()
    {
        Vec3[] position = origin();
        RotorcraftDroneFlight.Step step = fly(new RotorcraftDroneFlight(), TUNING, new RotorcraftDroneFlight.Commands(true, AHEAD, 0F, 0F, false), 60, position);
        assertEquals(0D, step.velocity().y, EPSILON, "half collective is the fork's neutral");
        assertEquals(0F, step.pitch(), 1.0E-4F);
        assertEquals(0F, step.roll(), 1.0E-4F);
        assertTrue(step.velocity().horizontalDistance() < 0.01D);
    }

    @Test
    void theClimbKeyClimbsAtMostAtTheClimbRate()
    {
        Vec3[] position = origin();
        RotorcraftDroneFlight.Step step = fly(new RotorcraftDroneFlight(), TUNING, new RotorcraftDroneFlight.Commands(true, AHEAD, 1F, 0F, false), 80, position);
        assertTrue(step.velocity().y > 0.05D);
        assertTrue(step.velocity().y <= TUNING.getMaxClimbSpeed() + EPSILON);
        assertTrue(position[0].y > 1D);
    }

    @Test
    void lookingDownTiltsTheDroneForwardAlongItsHeading()
    {
        Vec3[] position = origin();
        Vec3 down = new Vec3(0D, -0.5D, 1D).normalize();
        RotorcraftDroneFlight.Step step = fly(new RotorcraftDroneFlight(), TUNING, new RotorcraftDroneFlight.Commands(true, down, 0F, 0F, false), 60, position);
        assertTrue(step.pitch() > 10F, "the fork's cyclic: a look below the horizon is a forward tilt");
        assertTrue(step.velocity().z > 0.05D, "forward is the launch heading, south");
        assertEquals(0D, step.velocity().x, 1.0E-3D);
        assertTrue(step.velocity().horizontalDistance() <= TUNING.getMaxHorizontalSpeed() + EPSILON);
    }

    @Test
    void theAimTurnsTheHeadingAtTheBoundedYawRate()
    {
        RotorcraftDroneFlight flight = new RotorcraftDroneFlight();
        Vec3 east = new Vec3(1D, 0D, 0D);
        RotorcraftDroneFlight.Step first = flight.step(TUNING, new RotorcraftDroneFlight.Commands(true, east, 0F, 0F, false),
            new RotorcraftDroneFlight.Body(Vec3.ZERO, new Vec3(0D, 0D, 0.01D), 0F, 0F, 0.99D));
        assertEquals(TUNING.getMaxYawRate(), first.yaw(), 1.0E-4F, "a quarter turn away is far over the yaw rate");
        assertTrue(first.roll() > 0F, "the drone banks into the turn");
    }

    @Test
    void aLostControllerFliesOnThenHoversThenDescends()
    {
        RotorcraftDroneFlight flight = new RotorcraftDroneFlight();
        Vec3[] position = origin();
        RotorcraftDroneFlight.Commands lost = new RotorcraftDroneFlight.Commands(false, AHEAD, 1F, 0F, false);
        RotorcraftDroneFlight.Step graced = fly(flight, TUNING, lost, TUNING.getControllerGraceTicks(), position);
        assertTrue(graced.velocity().y > 0D, "the last command, a climb, still flies it through the grace");
        Vec3 hoverPoint = position[0];
        fly(flight, TUNING, lost, TUNING.getLossHoverTicks(), position);
        assertTrue(position[0].distanceTo(hoverPoint) < 1.5D, "then it holds where it lost its controller");
        RotorcraftDroneFlight.Step descending = fly(flight, TUNING, lost, 60, position);
        assertTrue(descending.velocity().y < -0.05D);
        assertFalse(descending.selfDestruct());
    }

    @Test
    void aSelfDestructingDroneGoesOnceItsTimeIsUp()
    {
        RotorcraftDroneTuning tuning = tuning(RotorcraftDroneTuning.LossBehavior.SELF_DESTRUCT);
        RotorcraftDroneFlight flight = new RotorcraftDroneFlight();
        RotorcraftDroneFlight.Commands lost = new RotorcraftDroneFlight.Commands(false, AHEAD, 0F, 0F, false);
        assertFalse(fly(flight, tuning, lost, tuning.getLossSelfDestructTicks() - 1, origin()).selfDestruct());
        assertTrue(fly(flight, tuning, lost, 1, origin()).selfDestruct());
    }

    @Test
    void aBallisticDroneStopsItsRotorsAndFalls()
    {
        RotorcraftDroneTuning tuning = tuning(RotorcraftDroneTuning.LossBehavior.BALLISTIC);
        RotorcraftDroneFlight flight = new RotorcraftDroneFlight();
        RotorcraftDroneFlight.Commands lost = new RotorcraftDroneFlight.Commands(false, AHEAD, 0F, 0F, false);
        fly(flight, tuning, lost, tuning.getControllerGraceTicks() + tuning.getLossHoverTicks() + 1, origin());
        RotorcraftDroneFlight.Step falling = flight.step(tuning, lost, new RotorcraftDroneFlight.Body(Vec3.ZERO, new Vec3(0.5D, 0D, 0D), 0F, 0F, 0.9D));
        assertEquals(0.45D, falling.velocity().x, EPSILON, "the round's own drag");
        assertEquals(-tuning.getGravity(), falling.velocity().y, EPSILON, "and DroneGravity");
    }

    @Test
    void theHoverKeyHoldsTheDroneWhereItWasPressed()
    {
        RotorcraftDroneFlight flight = new RotorcraftDroneFlight();
        Vec3[] position = origin();
        Vec3 down = new Vec3(0D, -0.5D, 1D).normalize();
        fly(flight, TUNING, new RotorcraftDroneFlight.Commands(true, down, 0F, 0F, false), 40, position);
        fly(flight, TUNING, new RotorcraftDroneFlight.Commands(true, down, 0F, 0F, true), 1, position);
        Vec3 pressedAt = position[0];
        RotorcraftDroneFlight.Step held = fly(flight, TUNING, new RotorcraftDroneFlight.Commands(true, down, 0F, 0F, false), 200, position);
        assertEquals(0F, held.pitch(), 0.5F, "a hovering drone levels out");
        assertTrue(position[0].distanceTo(pressedAt) < 12D, "and draws back toward where the hover was set");
        assertTrue(held.velocity().length() < 0.1D);
    }

    private static RotorcraftDroneTuning tuning(RotorcraftDroneTuning.LossBehavior behavior)
    {
        RotorcraftDroneTuning tuning = new RotorcraftDroneTuning();
        tuning.setLossBehavior(behavior);
        return tuning;
    }
}
