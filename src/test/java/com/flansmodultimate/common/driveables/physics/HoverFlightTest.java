package com.flansmodultimate.common.driveables.physics;

import com.flansmodultimate.common.driveables.physics.HoverFlight.Clearance;
import com.flansmodultimate.common.driveables.physics.HoverFlight.State;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

class HoverFlightTest
{
    private static final Vec3 NOSE = new Vec3(1D, 0D, 0D);

    private record Stop(double seconds, double distance, double drop)
    {}

    private static Stop stop(double kmh, double dive)
    {
        double speed = kmh / 3.6D / 20D;
        Vec3 velocity = new Vec3(speed * Math.cos(Math.toRadians(dive)), -speed * Math.sin(Math.toRadians(dive)), 0D);
        Vec3 position = Vec3.ZERO;
        int ticks = 0;
        while (!velocity.equals(Vec3.ZERO))
        {
            Vec3 slower = HoverFlight.brake(velocity);
            assertTrue(slower.length() < velocity.length());
            velocity = slower;
            position = position.add(velocity);
            assertTrue(++ticks < 1000);
        }
        return new Stop(ticks / 20D, position.length(), -position.y);
    }

    @ParameterizedTest
    @CsvSource({"148, 0, 2.8, 28", "550, 0, 3.9, 115", "2170, 0, 5.0, 466", "2400, 0, 5.0, 516", "148, 90, 1.4, 13", "550, 90, 1.9, 55", "2170, 90, 2.5, 218", "2400, 90, 2.5, 241"})
    void itStopsInTheTimeAndDistanceSpecified(double kmh, double dive, double seconds, double distance)
    {
        Stop stop = stop(kmh, dive);
        assertEquals(seconds, stop.seconds(), 0.15D);
        assertEquals(distance, stop.distance(), distance * 0.04D + 1D);
    }

    @Test
    void theBrakingWayIsTheOneItFlies()
    {
        assertEquals(stop(550D, 0D).distance(), HoverFlight.brakingWay(new Vec3(550D / 3.6D / 20D, 0D, 0D)).x, 1.0E-6D);
        assertEquals(Vec3.ZERO, HoverFlight.brakingWay(Vec3.ZERO));
    }

    @ParameterizedTest
    @CsvSource({"148, 7", "550, 28", "2170, 110", "2400, 122"})
    void aDiveIsPulledOut(double kmh, double drop)
    {
        assertEquals(drop, stop(kmh, 30D).drop(), drop * 0.04D + 0.6D);
    }

    @Test
    void itStopsCompletelyFromEveryDirection()
    {
        for (Vec3 velocity : new Vec3[] { new Vec3(3D, 1D, -2D), new Vec3(-4D, -4D, 0.1D), new Vec3(0D, 9D, 0D), new Vec3(1.0E-9D, 0D, 0D) })
        {
            Vec3 now = velocity;
            for (int tick = 0; tick < 200; tick++)
                now = HoverFlight.velocity(now, 0);
            assertEquals(Vec3.ZERO, now);
        }
        assertEquals(Vec3.ZERO, HoverFlight.brake(Vec3.ZERO));
    }

    @ParameterizedTest
    @ValueSource(ints = {1, -1})
    void theThrottleKeysMoveItSoftlyStraightUpOrDown(int lift)
    {
        Vec3 velocity = Vec3.ZERO;
        for (int tick = 0; tick < 29; tick++)
            velocity = HoverFlight.velocity(velocity, lift);
        assertTrue(Math.abs(velocity.y) < HoverFlight.LIFT_SPEED);
        for (int tick = 0; tick < 100; tick++)
            velocity = HoverFlight.velocity(velocity, lift);
        assertEquals(new Vec3(0D, lift * HoverFlight.LIFT_SPEED, 0D), velocity);
        for (int tick = 0; tick < 30; tick++)
            velocity = HoverFlight.velocity(velocity, 0);
        assertEquals(Vec3.ZERO, velocity);
    }

    @Test
    void itClimbsOnlyOnceItStandsStillSideways()
    {
        assertEquals(HoverFlight.brake(new Vec3(1D, 0D, 0D)), HoverFlight.velocity(new Vec3(1D, 0D, 0D), 1));
    }

    @Test
    void aFallIsBrakedIntoTheClimbAndAFastClimbIsNotCutOff()
    {
        Vec3 falling = new Vec3(0D, -1D, 0D);
        assertTrue(HoverFlight.velocity(falling, 1).y > HoverFlight.brake(falling).y);
        Vec3 rising = new Vec3(0D, 1D, 0D);
        assertEquals(HoverFlight.brake(rising), HoverFlight.velocity(rising, 1));
    }

    @ParameterizedTest
    @CsvSource({"60, 1.9", "-60, 1.9", "180, 3.9", "-90, 2.4", "0.2, 0.05"})
    void itLevelsInTheTimeSpecified(float angle, double seconds)
    {
        float now = angle;
        int ticks = 0;
        while (now != 0F)
        {
            float next = HoverFlight.level(now, 45D);
            assertTrue(Math.abs(next) < Math.abs(now));
            now = next;
            ticks++;
        }
        assertEquals(seconds, ticks / 20D, 0.16D);
    }

    @Test
    void theBowOfALongHullLevelsNoFasterThanItsDeckCarriesACrew()
    {
        float now = -57F;
        int ticks = 0;
        while (now != 0F)
        {
            float next = HoverFlight.level(now, 460D);
            assertTrue(Math.toRadians(next - now) * 460D < 2.6D);
            now = next;
            ticks++;
        }
        assertTrue(ticks < 200, "levels within ten seconds: " + ticks);
    }

    @Test
    void theThrottleKeysNeedAnEngineToClimbAndALevelHullToLand()
    {
        assertEquals(1, HoverFlight.lift(true, false, true, Clearance.FAR, false));
        assertEquals(0, HoverFlight.lift(true, false, false, Clearance.FAR, true));
        assertEquals(-1, HoverFlight.lift(false, true, false, Clearance.LANDING, false));
        assertEquals(0, HoverFlight.lift(false, true, true, Clearance.WAITING, false));
        assertEquals(-1, HoverFlight.lift(false, true, true, Clearance.WAITING, true));
        assertEquals(0, HoverFlight.lift(true, true, true, Clearance.FAR, true));
        assertEquals(0, HoverFlight.lift(false, false, true, Clearance.FAR, true));
    }

    @Test
    void itKeepsItsAttitudeUnlessItJustStoppedOrLands()
    {
        assertTrue(HoverFlight.levels(State.LEVELLING, false, Clearance.FAR));
        assertFalse(HoverFlight.levels(State.HOVERING, false, Clearance.LANDING));
        assertFalse(HoverFlight.levels(State.HOVERING, true, Clearance.FAR));
        assertTrue(HoverFlight.levels(State.HOVERING, true, Clearance.LANDING));
        assertFalse(HoverFlight.levels(State.STARTING, true, Clearance.LANDING));
        assertEquals(State.HOVERING, HoverFlight.afterTurning(State.LEVELLING));
        assertEquals(State.STARTING, HoverFlight.afterTurning(State.STARTING));
    }

    @Test
    void theHoverKeyStartsItEndsItAndTakesItBack()
    {
        assertEquals(State.LEVELLING, HoverFlight.afterKey(State.FLYING, true));
        assertEquals(State.STARTING, HoverFlight.afterKey(State.LEVELLING, true));
        assertEquals(State.STARTING, HoverFlight.afterKey(State.HOVERING, true));
        assertEquals(State.LEVELLING, HoverFlight.afterKey(State.STARTING, true));
        assertEquals(State.HOVERING, HoverFlight.afterKey(State.HOVERING, false));
    }

    @Test
    void anAircraftThatIsLeftOrThrottledBackWhileStartingHoversAgain()
    {
        assertEquals(State.FLYING, HoverFlight.afterLeaving(State.FLYING));
        assertEquals(State.LEVELLING, HoverFlight.afterLeaving(State.HOVERING));
        assertEquals(State.LEVELLING, HoverFlight.afterLeaving(State.STARTING));
        assertEquals(State.LANDED, HoverFlight.afterLeaving(State.WALKING), "it stands where it was left");
        assertEquals(State.STARTING, HoverFlight.afterThrottle(State.STARTING, 0F, 0F));
        assertEquals(State.STARTING, HoverFlight.afterThrottle(State.STARTING, 0F, 0.1F));
        assertEquals(State.LEVELLING, HoverFlight.afterThrottle(State.STARTING, 0.1F, 0F));
        assertEquals(State.FLYING, HoverFlight.afterThrottle(State.FLYING, 0.1F, 0F));
    }

    @Test
    void aStartingAircraftGathersSpeedAlongItsNoseWithoutItsWeight()
    {
        for (Vec3 nose : new Vec3[] { NOSE, new Vec3(0D, 1D, 0D), new Vec3(0D, -1D, 0D), new Vec3(0.6D, 0.8D, 0D) })
        {
            Vec3 velocity = Vec3.ZERO;
            for (int tick = 0; tick < 40; tick++)
            {
                // The flight pushes with 0.02 along the nose and pulls down with 0.05.
                Vec3 flown = velocity.add(nose.scale(0.02D)).add(0D, -0.05D, 0D);
                velocity = HoverFlight.starting(true, 1F, nose, velocity, flown, 0.05D);
            }
            assertEquals(0D, velocity.distanceTo(nose.scale(0.8D)), 1.0E-9D);
        }
    }

    @Test
    void anAircraftStartingInLiftModeDoesNotSink()
    {
        Vec3 started = HoverFlight.starting(false, 1F, NOSE, Vec3.ZERO, new Vec3(0.02D, -0.3D, 0D), 0.3D);
        assertEquals(0D, started.y);
        assertTrue(started.x > 0D);
    }

    @Test
    void anAircraftWaitingForItsThrottleComesToAHalt()
    {
        for (boolean winged : new boolean[] { true, false })
        {
            // The key was pressed while climbing, and the wings turn that into speed along the nose.
            Vec3 velocity = new Vec3(0.1D, HoverFlight.LIFT_SPEED, 0D);
            for (int tick = 0; tick < 60; tick++)
                velocity = HoverFlight.starting(winged, 0F, NOSE, velocity, velocity.add(0.02D, -0.05D, 0D), 0.05D);
            assertEquals(Vec3.ZERO, velocity);
        }
    }

    @Test
    void itIsLetGoOnceItCarriesItself()
    {
        Vec3 falling = new Vec3(0D, -0.05D, 0D);
        Vec3 rising = new Vec3(0D, 0.02D, 0D);
        assertFalse(HoverFlight.carriesItself(false, 0.2F, NOSE, Vec3.ZERO, falling, 1D));
        assertTrue(HoverFlight.carriesItself(false, 0.6F, NOSE, Vec3.ZERO, rising, 1D));
        assertFalse(HoverFlight.carriesItself(true, 0.6F, NOSE, Vec3.ZERO, rising, 1D));
        assertTrue(HoverFlight.carriesItself(true, 0.6F, NOSE, Vec3.ZERO, new Vec3(1D, 0D, 0D), 0.9D));
        assertTrue(HoverFlight.carriesItself(true, 0.6F, new Vec3(0D, 1D, 0D), Vec3.ZERO, new Vec3(0D, 1D, 0D), 0.9D));
        assertFalse(HoverFlight.carriesItself(true, 0F, NOSE, Vec3.ZERO, new Vec3(1D, 0D, 0D), 0.9D));
    }

    @ParameterizedTest
    @CsvSource({"0, -1", "0.25, -0.5", "0.45, 0", "0.5, 0", "0.55, 0", "0.75, 0.5", "1, 1"})
    void theThrottleClimbsAboveItsMiddleAndSinksBelow(float throttle, double share)
    {
        assertEquals(share, HoverFlight.lever(throttle), 1.0E-6D);
        Vec3 velocity = Vec3.ZERO;
        for (int tick = 0; tick < 100; tick++)
            velocity = HoverFlight.climb(velocity, HoverFlight.lever(throttle));
        assertEquals(share * HoverFlight.LIFT_SPEED, velocity.y, 1.0E-6D);
    }

    @Test
    void aSlowerClimbIsReachedFromAFasterOne()
    {
        Vec3 velocity = new Vec3(0D, HoverFlight.LIFT_SPEED, 0D);
        for (int tick = 0; tick < 100; tick++)
            velocity = HoverFlight.climb(velocity, 0.2D);
        assertEquals(0.2D * HoverFlight.LIFT_SPEED, velocity.y, 1.0E-9D);
    }

    @Test
    void theLeverStopsInItsMiddle()
    {
        assertTrue(HoverFlight.passesHold(0.49F, 0.51F));
        assertTrue(HoverFlight.passesHold(0.51F, 0.47F));
        assertFalse(HoverFlight.passesHold(HoverFlight.HOLD_THROTTLE, 0.51F));
        assertFalse(HoverFlight.passesHold(0.6F, 0.7F));
    }

    @ParameterizedTest
    @EnumSource(State.class)
    void onlyOnTheGroundDoesTheThrottleStartTheEngine(State state)
    {
        assertEquals(state == State.LANDED, HoverFlight.startsEngine(state, 1));
        assertFalse(HoverFlight.startsEngine(state, 0));
        assertFalse(HoverFlight.startsEngine(state, -1));
    }

    @Test
    void anAircraftHasLandedOnceItStandsWithItsThrottleClosed()
    {
        assertTrue(HoverFlight.hasSettled(0F, 0D));
        assertFalse(HoverFlight.hasSettled(0F, 0.5D));
        assertFalse(HoverFlight.hasSettled(0.3F, 0D));
        assertFalse(State.LANDED.isHovering());
        assertEquals(State.LANDED, HoverFlight.afterLeaving(State.LANDED));
    }

    @ParameterizedTest
    @EnumSource(State.class)
    void statesSurviveBeingSynchronized(State state)
    {
        assertEquals(state, State.byId(state.ordinal()));
        assertEquals(State.FLYING, State.byId(99));
        assertEquals(Clearance.FAR, Clearance.byId(-1));
    }

    @Test
    void itRisesFromTheGroundToItsHeight()
    {
        Vec3 velocity = Vec3.ZERO;
        double height = 0D;
        State state = State.LIFTING_OFF;
        for (int tick = 0; tick < 200 && state == State.LIFTING_OFF; tick++)
        {
            assertTrue(state.isHovering() && HoverFlight.levels(state, false, HoverFlight.Clearance.WAITING));
            velocity = HoverFlight.velocity(velocity, 1);
            height += velocity.y;
            state = HoverFlight.afterRising(state, height, false);
        }
        assertEquals(State.LEVELLING, state);
        for (int tick = 0; tick < 200; tick++)
        {
            velocity = HoverFlight.velocity(velocity, 0);
            height += velocity.y;
        }
        assertEquals(HoverFlight.LIFT_OFF_HEIGHT, height, 1.5D);
    }

    @Test
    void whatStopsItLeavesItHoveringWhereItIs()
    {
        assertEquals(State.LIFTING_OFF, HoverFlight.afterRising(State.LIFTING_OFF, 2D, false));
        assertEquals(State.LEVELLING, HoverFlight.afterRising(State.LIFTING_OFF, 2D, true));
        assertEquals(State.LEVELLING, HoverFlight.afterLeaving(State.LIFTING_OFF));
        assertEquals(State.LIFTING_OFF, HoverFlight.afterTurning(State.LIFTING_OFF));
        assertEquals(State.STARTING, HoverFlight.afterKey(State.LIFTING_OFF, true));
        assertEquals(State.HOVERING, HoverFlight.afterRising(State.HOVERING, 9D, true));
    }
}
