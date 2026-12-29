package com.flansmodultimate.common.driveables.physics;

import com.flansmodultimate.common.driveables.LegacyDriveableCoordinates;
import com.flansmodultimate.common.driveables.physics.TargetFlight.Manoeuvre;
import com.flansmodultimate.common.driveables.physics.TargetFlight.Step;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

/** The figures of the Labjac fork's target aircraft. */
class TargetFlightTest
{
    private static final Vec3 NOSE = LegacyDriveableCoordinates.applyPlaneModelFacing(LegacyDriveableCoordinates.toLocal(new Vec3(1D, 0D, 0D)));
    private static final Vec3 UP = LegacyDriveableCoordinates.toLocal(new Vec3(0D, 1D, 0D));

    @ParameterizedTest
    @EnumSource(Manoeuvre.class)
    void everyFigureKeepsItsSpeedAndPointsTheNoseWhereItFlies(Manoeuvre manoeuvre)
    {
        TargetFlight flight = new TargetFlight(manoeuvre, 360, 30F);
        for (int i = 0; i < 400; i++)
        {
            Step step = flight.advance();
            assertEquals(5D, step.motion().length(), 1.0E-3D);
            assertTrue(world(NOSE, step.heading(), step.pitch(), step.bank()).dot(step.motion().normalize()) > 0.9999D, "tick " + i);
        }
    }

    @ParameterizedTest
    @EnumSource(value = Manoeuvre.class, names = {"CIRCLE", "FIGURE8", "LOOP"})
    void closedFiguresEndWhereTheyBegan(Manoeuvre manoeuvre)
    {
        for (int speed : new int[] {50, 250, 500})
        {
            TargetFlight flight = new TargetFlight(manoeuvre, speed, -75F);
            Vec3 position = Vec3.ZERO;
            for (int i = 0; i < 10 * flight.periodTicks(); i++)
                position = position.add(flight.advance().motion());
            assertTrue(position.length() < 2D, manoeuvre + " at " + speed + " drifted to " + position);
            assertFalse(flight.leadsAway());
        }
    }

    @Test
    void onlyTheLoopLeavesItsHeight()
    {
        for (Manoeuvre manoeuvre : Manoeuvre.values())
        {
            TargetFlight flight = new TargetFlight(manoeuvre, 250, 0F);
            double height = 0D;
            double lowest = 0D;
            double highest = 0D;
            for (int i = 0; i < flight.periodTicks(); i++)
            {
                height += flight.advance().motion().y;
                lowest = Math.min(lowest, height);
                highest = Math.max(highest, height);
            }
            assertTrue(lowest > -3D, manoeuvre + " sinks to " + lowest);
            assertEquals(manoeuvre == Manoeuvre.LOOP ? 80D : 0D, highest, 3D);
        }
    }

    @Test
    void theCircleTurnsRightWithTheRightWingDown()
    {
        TargetFlight flight = new TargetFlight(Manoeuvre.CIRCLE, 250, 0F);
        Step first = flight.advance();
        Step second = flight.advance();
        assertTrue(Mth.wrapDegrees(second.heading() - first.heading()) > 0F);
        // Heading 0 looks south, where right is west.
        assertTrue(world(UP, first.heading(), first.pitch(), first.bank()).x < -0.3D);
    }

    @Test
    void theLoopIsUpsideDownAtItsTop()
    {
        TargetFlight flight = new TargetFlight(Manoeuvre.LOOP, 250, 0F);
        for (int i = 0; i < flight.periodTicks() / 2; i++)
            flight.advance();
        Step top = flight.current();
        assertTrue(world(UP, top.heading(), top.pitch(), top.bank()).y < -0.98D);
        assertTrue(top.motion().z < 0D, "flying back the way it came");
    }

    @Test
    void easedAnglesDoNotSpinTheAircraftAtTheVertical()
    {
        TargetFlight flight = new TargetFlight(Manoeuvre.LOOP, 250, 40F);
        Step last = flight.advance();
        for (int i = 0; i < 2 * flight.periodTicks(); i++)
        {
            Step next = flight.advance();
            float yaw = Mth.rotLerp(0.5F, last.heading(), next.heading());
            float pitch = Mth.lerp(0.5F, last.pitch(), next.pitch());
            float bank = -Mth.rotLerp(0.5F, -last.bank(), -next.bank());
            Vec3 between = world(UP, last.heading(), last.pitch(), last.bank()).add(world(UP, next.heading(), next.pitch(), next.bank())).normalize();
            assertTrue(world(UP, yaw, pitch, bank).dot(between) > 0.95D, "tick " + i);
            last = next;
        }
    }

    @Test
    void theWeaveSwingsToBothSidesAndLeadsAway()
    {
        TargetFlight flight = new TargetFlight(Manoeuvre.WEAVE, 250, 0F);
        float left = 0F;
        float right = 0F;
        for (int i = 0; i < flight.periodTicks(); i++)
        {
            float heading = flight.advance().heading();
            left = Math.min(left, heading);
            right = Math.max(right, heading);
        }
        assertEquals(-35F, left, 1F);
        assertEquals(35F, right, 1F);
        assertTrue(flight.leadsAway());
        assertTrue(new TargetFlight(Manoeuvre.STRAIGHT, 250, 0F).leadsAway());
    }

    @Test
    void aSavedFlightGoesOnWhereItWas()
    {
        TargetFlight flight = new TargetFlight(Manoeuvre.FIGURE8, 300, 12F);
        for (int i = 0; i < flight.periodTicks() + 7; i++)
            flight.advance();
        TargetFlight loaded = TargetFlight.load(flight.save());
        assertNotNull(loaded);
        for (int i = 0; i < 50; i++)
            assertEquals(flight.advance(), loaded.advance());
        assertNull(TargetFlight.load(new CompoundTag()), "a target already shot down");
    }

    @Test
    void speedStaysWithinWhatADriveableCanMove()
    {
        assertEquals(500D / 72D, new TargetFlight(Manoeuvre.STRAIGHT, 90000, 0F).advance().motion().length(), 1.0E-3D);
        assertEquals(50D / 72D, new TargetFlight(Manoeuvre.STRAIGHT, 0, Float.NaN).advance().motion().length(), 1.0E-3D);
    }

    /** The attitude as the aircraft takes it and the renderer draws it. */
    private static Vec3 world(Vec3 local, float heading, float pitch, float bank)
    {
        return LegacyDriveableCoordinates.modelLocalToWorldDirection(local, LegacyDriveableCoordinates.driveableYawFromRenderedForward(heading, true),
            LegacyDriveableCoordinates.driveablePitchFromRenderedForward(pitch, true), -bank);
    }
}
