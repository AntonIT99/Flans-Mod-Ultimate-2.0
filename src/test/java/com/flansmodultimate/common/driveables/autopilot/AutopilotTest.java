package com.flansmodultimate.common.driveables.autopilot;

import com.flansmodultimate.api.driveables.AutopilotEnd;
import com.flansmodultimate.api.driveables.AutopilotGoal;
import com.flansmodultimate.common.driveables.autopilot.FlightHull.Leg;
import com.flansmodultimate.common.driveables.autopilot.FlightHull.Part;
import com.flansmodultimate.common.driveables.autopilot.FlightSimulator.Ship;
import com.flansmodultimate.common.driveables.autopilot.LandingSearch.Spot;
import com.flansmodultimate.common.driveables.physics.HoverFlight;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.IntBinaryOperator;

import static org.junit.jupiter.api.Assertions.*;

/** Flies ships of the size and speed of those that have an autopilot from start to end. */
class AutopilotTest
{
    private static final Component NAME = Component.empty();
    /** Fall speed from which touching the ground harms an aircraft; a sinking hover stays far below. */
    private static final double HARMLESS = 0.3D;
    private static final IntBinaryOperator PLAIN = (x, z) -> 64;
    /** Hills 40 blocks high every 400 blocks. */
    private static final IntBinaryOperator HILLS = (x, z) -> 64 + (int) (20D + 20D * Math.sin(x / 64D) * Math.cos(z / 64D));
    /** Hills that even a ship 60 blocks long finds room on. */
    private static final IntBinaryOperator LOW_HILLS = (x, z) -> 64 + (int) (8D + 8D * Math.sin(x / 64D) * Math.cos(z / 64D));

    /** Ground that rises and falls by no more blocks than the legs of a warship bridge. */
    private static final IntBinaryOperator WIDE_HILLS = (x, z) -> 64 + (int) (1D + Math.sin(x / 300D) * Math.cos(z / 300D));

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    private static FlightHull hull(double length, double width, double height, double legBottom)
    {
        double legs = Math.min(length, width) / 3D;
        return new FlightHull(List.of(new Part(-length / 2D, length / 2D, -width / 2D, width / 2D, legBottom + 1.5D, height)),
            List.of(new Leg(legs, 0D), new Leg(-legs, legs), new Leg(-legs, -legs)), legBottom);
    }

    static List<Ship> ships()
    {
        return List.of(new Ship("Fury", hull(66D, 63D, 12D, -2.75D), 15.3D, 3.6D, 0.026D, 1.3F, 0.5F), new Ship("Basilisk", hull(6D, 7D, 5D, 0D), 8.3D, 1.4D, 0.026D, 2.4F, 1F),
            new Ship("TIE Fighter", hull(7D, 7D, 7D, -2D), 16.7D, 2.8D, 0.03D, 2.3F, 1F), new Ship("TIE Interceptor", hull(10D, 7D, 7D, -2D), 17.4D, 2.8D, 0.03D, 2.4F, 1F),
            new Ship("X-wing", hull(13D, 12D, 4D, -1.5D), 14.6D, 2.8D, 0.03D, 2F, 1F), new Ship("Harrower", hull(800D, 433D, 90D, -59D), 6.9D, 2.6D, 0.02D, 0.35F, 0.1F));
    }

    private static IntBinaryOperator hills(Ship ship)
    {
        if (ship.hull().radius() > 200D)
            return WIDE_HILLS;
        return ship.hull().radius() > 20D ? LOW_HILLS : HILLS;
    }

    private static FlightSimulator simulator(Ship ship, AutopilotGoal goal, Vec3 from, float yaw, IntBinaryOperator ground)
    {
        return new FlightSimulator(ship, new Autopilot(goal, ship.hull()), from, yaw, ground);
    }

    private static double standing(Ship ship, IntBinaryOperator ground, int x, int z)
    {
        return ground.applyAsInt(x, z) - ship.hull().legBottom();
    }

    @ParameterizedTest
    @MethodSource("ships")
    void everyShipClimbsFromTheGroundToTheBorder(Ship ship)
    {
        FlightSimulator flight = simulator(ship, new AutopilotGoal.Climb(NAME), new Vec3(0D, standing(ship, HILLS, 0, 0), 0D), 30F, HILLS);
        flight.grounded = true;
        flight.hover = HoverFlight.State.FLYING;
        AutopilotEnd end = flight.fly(4000, 1840D);
        assertNull(end, ship.name() + " at " + flight.position + " with " + flight.velocity + " in step " + flight.autopilot.getStep() + " after " + flight.ticks);
        assertTrue(flight.position.y >= 1840D, ship.name() + " only reached " + flight.position + " in step " + flight.autopilot.getStep());
        assertTrue(flight.velocity.normalize().y > (ship.hull().radius() > 200D ? 0.4D : 0.6D), "climbs steeply: " + flight.velocity);
    }

    @ParameterizedTest
    @MethodSource("ships")
    void everyShipLandsOnAPlaceFarAway(Ship ship)
    {
        for (int[] goal : new int[][]{{1300, -700}, {-3000, 40}, {90, 60}, {5, -8}, {-260, 330}})
        {
            for (IntBinaryOperator ground : List.of(PLAIN, hills(ship)))
            {
                FlightSimulator flight = simulator(ship, new AutopilotGoal.Land(goal[0], goal[1], NAME), new Vec3(0D, standing(ship, ground, 0, 0), 0D), 100F, ground);
                flight.grounded = true;
                flight.radius = 256;
                flight.hover = HoverFlight.State.FLYING;
                AutopilotEnd end = flight.fly(12000, 5000D);
                String where = ship.name() + " to " + goal[0] + ", " + goal[1] + " at " + flight.position + " in step " + flight.autopilot.getStep() + " after " + flight.ticks;
                assertEquals(AutopilotEnd.ARRIVED, end, where);
                assertEquals(0D, Math.hypot(flight.position.x - flight.place.x(), flight.position.z - flight.place.z()), 1D, where);
                assertTrue(flight.touchdown < HARMLESS, where + " touched down at " + flight.touchdown);
            }
        }
    }

    @ParameterizedTest
    @MethodSource("ships")
    void aShipThatCameOutOfOrbitFliesOnToItsPlace(Ship ship)
    {
        Spot place = new Spot(0.5D, 64D - ship.hull().legBottom(), 0.5D, 0F);
        FlightSimulator flight = simulator(ship, new AutopilotGoal.Land(0D, 0D, NAME), new Vec3(-2700D, 1900D, 90D), 0F, PLAIN);
        flight.place = place;
        flight.hover = HoverFlight.State.FLYING;
        // The rendered nose follows the axes, whatever their yaw is called.
        Vec3 nose = flight.nose();
        flight.position = new Vec3(0D, 1900D, 0D).subtract(nose.scale(2900D));
        flight.velocity = nose.scale(3.47D);
        AutopilotEnd end = flight.fly(12000, 5000D);
        assertEquals(AutopilotEnd.ARRIVED, end, ship.name() + " at " + flight.position + " in step " + flight.autopilot.getStep());
        assertTrue(flight.touchdown < HARMLESS);
    }

    @ParameterizedTest
    @MethodSource("ships")
    void aHoveringShipReachesAPlaceNearItWithoutFlyingInCircles(Ship ship)
    {
        for (Vec3 from : new Vec3[]{new Vec3(539.5D, 540D, -538D), new Vec3(-229D, 529D, 572D), new Vec3(-14D, 160D, 3D), new Vec3(3D, 110D, 1D)})
        {
            FlightSimulator flight = simulator(ship, new AutopilotGoal.Land(0.5D, 1.5D, NAME), from, 90F, PLAIN);
            flight.radius = 256;
            AutopilotEnd end = flight.fly(ship.hull().radius() > 200D ? 6000 : 2400, 5000D);
            assertEquals(AutopilotEnd.ARRIVED, end, ship.name() + " from " + from + " at " + flight.position + " in step " + flight.autopilot.getStep());
        }
    }

    @ParameterizedTest
    @MethodSource("ships")
    void aFastShipStopsBeforeItLandsBelow(Ship ship)
    {
        FlightSimulator flight = simulator(ship, new AutopilotGoal.LandBelow(NAME), new Vec3(0D, 300D, 0D), 0F, hills(ship));
        flight.hover = HoverFlight.State.FLYING;
        flight.radius = 256;
        flight.velocity = flight.nose().scale(ship.topSpeed() * 0.8D);
        flight.throttle = 0.8F;
        assertEquals(AutopilotEnd.ARRIVED, flight.fly(12000, 5000D), ship.name() + " at " + flight.position + " in step " + flight.autopilot.getStep());
    }

    @ParameterizedTest
    @MethodSource("ships")
    void aShipInOrbitDivesTowardsItsPlaceAndReachesTheBorderBeforeIt(Ship ship)
    {
        for (double distance : new double[]{0D, 100D, 3000D})
        {
            FlightSimulator flight = simulator(ship, new AutopilotGoal.Descend(Level.OVERWORLD, 8D * distance, 0D, 8D, 64D, NAME), new Vec3(0D, 400D, 0D), 70F, (x, z) -> -1000);
            flight.place = new Spot(8D * distance, 70D, 0D, 0F);
            flight.bottomless = true;
            int ticks = 0;
            AutopilotEnd end = null;
            while (flight.position.y > 64D && end == null && ticks++ < 6000)
                end = flight.fly(1, 5000D);
            assertNull(end, ship.name());
            assertTrue(flight.position.y <= 64D, ship.name() + " at " + flight.position + " in step " + flight.autopilot.getStep());
            assertEquals(50D, Math.hypot(flight.position.x - distance, flight.position.z), 25D, ship.name() + " from " + distance + " left the orbit at " + flight.position);
        }
    }

    @Test
    void aPlaceThatIsTakenIsGivenUpAndAfterThreeTheShipHovers()
    {
        Ship ship = ships().get(2);
        FlightSimulator flight = simulator(ship, new AutopilotGoal.LandBelow(NAME), new Vec3(0D, 90D, 0D), 0F, PLAIN);
        flight.placeFree = false;
        assertEquals(AutopilotEnd.NO_PLACE, flight.fly(8000, 5000D));
        assertTrue(flight.hover.isHovering());
        assertTrue(flight.position.y > 80D, "climbed back: " + flight.position);
    }

    @Test
    void nowhereToLandAndAreasThatDoNotLoadEndIt()
    {
        Ship ship = ships().get(0);
        assertEquals(AutopilotEnd.NO_PLACE, simulator(ship, new AutopilotGoal.LandBelow(NAME), new Vec3(0D, 200D, 0D), 0F, (x, z) -> 64 + (x + z & 3) * 3).fly(2000, 5000D));
        FlightSimulator lost = simulator(ship, new AutopilotGoal.Land(3000D, 0D, NAME), new Vec3(0D, 350D, 0D), 0F, PLAIN);
        lost.place = new Spot(3000D, 70D, 0D, 0F);
        lost.loaded = false;
        assertEquals(AutopilotEnd.NOT_LOADED, lost.fly(4000, 5000D));
    }

    @Test
    void aWallInTheWayIsNotFlownInto()
    {
        Ship ship = ships().get(4);
        // Nothing tells of the wall before the ship is close: it is not loaded when the way is planned.
        IntBinaryOperator wall = (x, z) -> Math.abs(x) > 400 && Math.abs(x) < 420 ? 200 : 64;
        FlightSimulator flight = simulator(ship, new AutopilotGoal.Land(900D, 0D, NAME), new Vec3(0D, 100D, 0D), 0F, wall);
        AutopilotEnd end = flight.fly(12000, 5000D);
        assertEquals(AutopilotEnd.ARRIVED, end);
        assertTrue(flight.leastClearance >= -1.0E-6D, "came no closer than " + flight.leastClearance);
    }

    @Test
    void itTurnsToADirectionAndKeepsIt()
    {
        Ship ship = ships().get(1);
        Vec3 course = Vec3.directionFromRotation(-20F, 135F);
        FlightSimulator flight = simulator(ship, new AutopilotGoal.Turn(course, NAME), new Vec3(0D, 400D, 0D), 0F, (x, z) -> -1000);
        assertNull(flight.fly(600, 5000D));
        assertTrue(flight.autopilot.isAligned(3D), "points to " + flight.nose() + " instead of " + course);
    }

    @ParameterizedTest
    @MethodSource("ships")
    void itTurnsRoundWithoutDroppingItsNose(Ship ship)
    {
        Vec3 course = Vec3.directionFromRotation(10F, 175F);
        FlightSimulator flight = simulator(ship, new AutopilotGoal.Turn(course, NAME), new Vec3(0D, 400D, 0D), 0F, (x, z) -> -1000);
        double lowest = 0D;
        for (int tick = 0; tick < 3000 && !flight.autopilot.isAligned(3D); tick++)
        {
            assertNull(flight.fly(1, 5000D), ship.name());
            lowest = Math.min(lowest, flight.nose().y);
        }
        assertTrue(flight.autopilot.isAligned(3D), ship.name() + " points to " + flight.nose() + " instead of " + course);
        assertTrue(lowest > Math.sin(Math.toRadians(-20D)), ship.name() + " dropped its nose to " + lowest);
    }
}
