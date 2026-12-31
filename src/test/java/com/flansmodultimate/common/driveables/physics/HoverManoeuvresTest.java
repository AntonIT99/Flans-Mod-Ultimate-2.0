package com.flansmodultimate.common.driveables.physics;

import com.flansmodultimate.api.driveables.HoverManoeuvre;
import com.flansmodultimate.common.driveables.physics.HoverFlight.State;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

class HoverManoeuvresTest
{
    private static final double SINK = -HoverFlight.LIFT_SPEED;

    private final HoverManoeuvres manoeuvres = new HoverManoeuvres();

    @ParameterizedTest
    @CsvSource({"LANDED, LEVELLING, 0, TAKEOFF", "LANDED, LIFTING_OFF, 0, TAKEOFF", "FLYING, LIFTING_OFF, 0, TAKEOFF", "HOVERING, STARTING, 0, FLY_AWAY", "LEVELLING, STARTING, 0, FLY_AWAY",
        "FLYING, LEVELLING, 2, APPROACH", "STARTING, LEVELLING, 2, APPROACH", "FLYING, LEVELLING, 0.1,", "LANDED, FLYING, 0,", "HOVERING, LANDED, 0.1,", "HOVERING, FLYING, 0.1,", "LEVELLING, HOVERING, 2,",
        "LIFTING_OFF, HOVERING, 0.1,", "STARTING, FLYING, 2,", "FLYING, LANDED, 0,"})
    void aChangeOfStateBeginsAManoeuvre(State before, State now, double speed, HoverManoeuvre expected)
    {
        assertEquals(expected, HoverManoeuvres.ofChange(before, now, speed));
    }

    @Test
    void anAircraftIsNotHeardForWhatItDidBefore()
    {
        assertNull(tick(State.LEVELLING, 0D, true));
        assertNull(tick(State.LANDED, 0D, true));
        manoeuvres.reset();
        assertNull(tick(State.LIFTING_OFF, 0D, true));
    }

    @Test
    void theApproachCountsTheSpeedBeforeTheBrakes()
    {
        assertNull(manoeuvres.tick(State.FLYING, 3D, 0D, () -> false));
        assertEquals(HoverManoeuvre.APPROACH, manoeuvres.tick(State.LEVELLING, 0.4D, 0D, () -> false));
    }

    @Test
    void aLandingBeginsOnceTheGroundIsClose()
    {
        tick(State.HOVERING, 0D, false);
        assertNull(tick(State.HOVERING, SINK, false));
        assertEquals(HoverManoeuvre.LANDING, tick(State.HOVERING, SINK, true));
        for (int i = 0; i < 2 * HoverManoeuvres.PAUSE_TICKS; i++)
            assertNull(tick(State.HOVERING, SINK, true), "one descent is one landing, however long it takes");
    }

    @Test
    void whatIsLeftOfADiveIsNoLanding()
    {
        manoeuvres.tick(State.FLYING, 2D, -1D, () -> true);
        assertEquals(HoverManoeuvre.APPROACH, manoeuvres.tick(State.LEVELLING, 1.9D, -0.9D, () -> true));
        for (double climb = -0.85D; climb < 0D; climb += 0.01D)
            assertNull(tick(State.LEVELLING, climb, true));
        assertEquals(HoverManoeuvre.LANDING, tick(State.LEVELLING, SINK, true));
    }

    @Test
    void bobbingNearTheGroundIsHeardOnce()
    {
        tick(State.HOVERING, 0D, true);
        assertEquals(HoverManoeuvre.LANDING, tick(State.HOVERING, SINK, true));
        assertNull(tick(State.HOVERING, 0D, true));
        assertNull(tick(State.HOVERING, SINK, true));
        for (int i = 0; i < HoverManoeuvres.PAUSE_TICKS; i++)
            assertNull(tick(State.HOVERING, 0D, true));
        assertEquals(HoverManoeuvre.LANDING, tick(State.HOVERING, SINK, true));
    }

    @Test
    void aTakeoffMayFollowALandingAtOnce()
    {
        tick(State.HOVERING, 0D, true);
        assertEquals(HoverManoeuvre.LANDING, tick(State.HOVERING, SINK, true));
        assertNull(tick(State.LANDED, 0D, true));
        assertEquals(HoverManoeuvre.TAKEOFF, tick(State.LEVELLING, 0D, true));
        assertEquals(HoverManoeuvre.FLY_AWAY, tick(State.STARTING, 0D, true));
    }

    private HoverManoeuvre tick(State state, double climb, boolean overGround)
    {
        return manoeuvres.tick(state, Math.abs(climb), climb, () -> overGround);
    }
}
