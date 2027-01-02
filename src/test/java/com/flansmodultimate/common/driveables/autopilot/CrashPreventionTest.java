package com.flansmodultimate.common.driveables.autopilot;

import com.flansmodultimate.common.driveables.autopilot.CrashPrevention.Flight;
import com.flansmodultimate.common.driveables.autopilot.CrashPrevention.Ground;
import com.flansmodultimate.common.driveables.autopilot.CrashPrevention.Handling;
import com.flansmodultimate.common.driveables.autopilot.CrashPrevention.Order;
import com.flansmodultimate.common.driveables.autopilot.FlightHull.Part;
import com.flansmodultimate.common.driveables.physics.HoverFlight;
import com.flansmodultimate.common.raytracing.RotatedAxes;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class CrashPreventionTest
{
    private static final double THRUST = 0.02D;
    private static final Ground PLAIN = (x, z) -> 64D;

    record Ship(String name, FlightHull hull, Handling handling)
    {
        @Override
        public String toString()
        {
            return name;
        }
    }

    private static Ship ship(String name, double length, double width, double height, double bottom, float turn, float response, double top, double takeoff)
    {
        FlightHull hull = new FlightHull(List.of(new Part(-length / 2D, length / 2D, -width / 2D, width / 2D, bottom, height)), List.of(), bottom);
        return new Ship(name, hull, new Handling(turn, turn, turn, turn, response, top, takeoff));
    }

    static List<Ship> ships()
    {
        return List.of(ship("Fury", 66D, 63D, 12D, -2.75D, 1.3F, 0.5F, 15.3D, 3.6D), ship("LAAT", 17D, 17D, 5D, -2D, 1.5F, 1F, 8.6D, 1.6D),
            ship("Harrower", 800D, 433D, 90D, -59D, 0.12F, 0.1F, 6.9D, 2.6D));
    }

    /** A flight with the pilot's stick held where it is, which the crash prevention takes over. */
    private static final class Pilot
    {
        final Ship ship;
        final Ground ground;
        final CrashPrevention prevention;
        final RotatedAxes axes;
        Vec3 position;
        Vec3 velocity;
        float stick;
        float stickRoll;
        double least = Double.POSITIVE_INFINITY;
        int pulled;
        int takeovers;
        boolean stopped;
        boolean landing;
        CrashPrevention.Pullup flight;

        Pilot(Ship ship, Ground ground, double height, double speed, float pitch, float roll)
        {
            this.ship = ship;
            this.ground = ground;
            prevention = new CrashPrevention(ship.hull);
            axes = new RotatedAxes(40F, pitch, roll);
            position = new Vec3(0D, height, 0D);
            velocity = CrashPrevention.nose(axes).scale(speed);
            flight = new CrashPrevention.Pullup(now(), ship.handling);
        }

        private Flight now()
        {
            return flight == null
                ? new Flight(position, velocity, axes, 0F, 0F, 0F, 0F, 0F, 0F, THRUST, false, landing)
                : new Flight(position, velocity, flight.axes, stick, stickRoll, flight.flapPitch, flight.flapRoll, flight.spinPitch, flight.spinRoll, THRUST, false, landing);
        }

        void fly(int ticks)
        {
            Order order = Order.NONE;
            for (int tick = 0; tick < ticks; tick++)
            {
                if (tick % CrashPrevention.CHECK_TICKS == 0 && !stopped)
                {
                    Order next = prevention.look(now(), ship.handling, ground);
                    if (next != Order.NONE && order == Order.NONE)
                        takeovers++;
                    order = next;
                    stopped = order == Order.STOP;
                }
                if (stopped)
                {
                    velocity = HoverFlight.velocity(velocity, 0);
                    position = position.add(velocity);
                }
                else
                {
                    if (order == Order.PULL_UP)
                        pulled++;
                    flight.stickPitch = stick;
                    flight.stickRoll = stickRoll;
                    flight.step(order == Order.PULL_UP);
                    velocity = flight.velocity;
                    position = flight.position;
                }
                Vec3 up = CrashPrevention.up(flight.axes);
                Vec3 bow = CrashPrevention.nose(flight.axes).scale(ship.hull.halfLength());
                for (int end = -1; end <= 1; end++)
                {
                    Vec3 place = position.subtract(up.scale(ship.hull.depth())).add(bow.scale(end));
                    least = Math.min(least, place.y - ground.surface(place.x, place.z));
                }
            }
        }

        String where()
        {
            return ship + " at " + position + " with " + velocity + ", least " + least + ", pulled " + pulled + ", stopped " + stopped;
        }
    }

    private static double high(Ship ship)
    {
        return 64D + ship.hull.halfLength() + 900D;
    }

    @ParameterizedTest
    @MethodSource("ships")
    void aDiveIsPulledUpBeforeTheGround(Ship ship)
    {
        List.of(10F, 30F, 60F, 88F).parallelStream().forEach(pitch ->
        {
            for (float roll : new float[]{0F, 50F, -120F, 180F})
            {
                Pilot pilot = new Pilot(ship, PLAIN, high(ship), ship.handling.topSpeed(), pitch, roll);
                assertTrue(pilot.velocity.y < 0D, "a positive pitch points down");
                pilot.fly(1500);
                assertTrue(pilot.least > 0D, pitch + "/" + roll + ": " + pilot.where());
                assertTrue(pilot.pulled > 0, pitch + "/" + roll + ": " + pilot.where());
            }
        });
    }

    @ParameterizedTest
    @MethodSource("ships")
    void aPilotWhoKeepsPushingDownIsPulledUpAgain(Ship ship)
    {
        // Lower than a whole loop of the small ones.
        Pilot pilot = new Pilot(ship, PLAIN, 64D + ship.hull.halfLength() + ship.handling.topSpeed() * 50D, ship.handling.topSpeed() * 0.6D, 20F, 0F);
        pilot.stick = -1F;
        pilot.fly(4000);
        assertTrue(pilot.least > 0D, pilot.where());
        assertTrue(pilot.takeovers > 1, pilot.where());
        assertFalse(pilot.stopped, pilot.where());
    }

    @ParameterizedTest
    @MethodSource("ships")
    void aWildPilotNeverGetsToTheGround(Ship ship)
    {
        Ground hills = (x, z) -> 90D + 25D * Math.sin(x / 300D) * Math.cos(z / 400D);
        IntStream.range(0, 25).parallel().forEach(seed ->
        {
            Random random = new Random(seed);
            Pilot pilot = new Pilot(ship, hills, high(ship), ship.handling.topSpeed() * (0.5D + random.nextDouble() * 0.5D), random.nextFloat() * 60F - 30F, random.nextFloat() * 120F - 60F);
            for (int turn = 0; turn < 60; turn++)
            {
                pilot.stick = random.nextInt(3) - 1F;
                pilot.stickRoll = random.nextInt(3) - 1F;
                pilot.fly(10 + random.nextInt(60));
            }
            assertTrue(pilot.least > 0D, seed + ": " + pilot.where());
        });
    }

    @ParameterizedTest
    @MethodSource("ships")
    void levelFlightAndADiveThatIsEndedInTimeAreLeftAlone(Ship ship)
    {
        Pilot low = new Pilot(ship, PLAIN, 64D + ship.hull.depth() + 6D, ship.handling.topSpeed(), 0F, 0F);
        low.fly(300);
        assertEquals(0, low.pulled, low.where());
        Pilot high = new Pilot(ship, PLAIN, high(ship) + 2500D, ship.handling.topSpeed(), 40F, 0F);
        high.fly(60);
        assertEquals(0, high.pulled, high.where());
    }

    @ParameterizedTest
    @MethodSource("ships")
    void aMountainAheadIsFlownOverOrStoppedAt(Ship ship)
    {
        double away = ship.hull.halfLength() + 500D;
        Ground mountain = (x, z) -> 64D + Math.min(150D, Math.max(0D, Math.hypot(x, z) - away));
        Pilot pilot = new Pilot(ship, mountain, 64D + ship.hull.depth() + 20D, ship.handling.topSpeed(), 0F, 0F);
        pilot.fly(900);
        assertTrue(pilot.least > 0D, pilot.where());
        assertTrue(pilot.pulled > 0 || pilot.stopped, pilot.where());
    }

    @Test
    void aWallThatAppearsTooLateStopsTheShip()
    {
        Ship ship = ships().get(1);
        Ground wall = (x, z) -> Math.hypot(x, z) > 190D ? 600D : 64D;
        Pilot pilot = new Pilot(ship, wall, 90D, ship.handling.topSpeed(), 0F, 0F);
        pilot.fly(300);
        assertTrue(pilot.stopped, pilot.where());
        assertTrue(pilot.least > 0D, pilot.where());
    }

    @Test
    void aGentleLandingAndEmptySpaceAreLeftAlone()
    {
        Ship ship = ships().get(0);
        Pilot landing = new Pilot(ship, PLAIN, 75D, ship.handling.takeoffSpeed() * 1.2D, 3F, 0F);
        landing.landing = true;
        landing.fly(20);
        assertEquals(0, landing.pulled, landing.where());
        Pilot space = new Pilot(ship, (x, z) -> Double.NEGATIVE_INFINITY, 75D, ship.handling.topSpeed(), 80F, 0F);
        space.fly(200);
        assertEquals(0, space.pulled, space.where());
        assertFalse(space.stopped);
    }
}
