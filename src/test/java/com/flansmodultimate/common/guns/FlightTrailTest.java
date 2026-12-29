package com.flansmodultimate.common.guns;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FlightTrailTest
{
    private static final double EPSILON = 1.0E-9D;
    /** Blocks the round flies in a tick. */
    private static final double STEP = 3D;

    private final FlightTrail trail = new FlightTrail(at(0D));
    private final List<FlightTrail.Stretch> drawn = new ArrayList<>();
    private double flown;

    @Test
    void anUndisturbedFlightIsDrawnTickByTick()
    {
        tick(0D);
        tick(1D);
        tick(2D);
        assertUnbroken(3);
        assertEquals(3, drawn.size());
    }

    @Test
    void aJumpAheadLeavesNoGap()
    {
        tick(0D);
        tick(2D);
        tick(6D);
        assertUnbroken(7);
        assertEquals(7, drawn.size(), "the missed ticks are drawn as densely as any other");
    }

    @Test
    void aJumpBeforeTheFirstTickLeavesNoGap()
    {
        tick(1D);
        assertUnbroken(2);
    }

    @Test
    void beingSetBackDrawsNothingTwice()
    {
        tick(0D);
        tick(0D);
        tick(1D);
        tick(1D);
        tick(0D);
        tick(3D);
        assertUnbroken(4);
        assertEquals(4, drawn.size());
    }

    @Test
    void anOverlappingTickIsDrawnFromWhereTheTrailEnds()
    {
        tick(0D);
        tick(0.5D);
        assertUnbroken(1.5D);
    }

    @Test
    void aSliverWaitsForTheNextTick()
    {
        tick(0D);
        tick(0.05D);
        assertEquals(1, drawn.size());
        tick(1.05D);
        assertUnbroken(2.05D);
    }

    @Test
    void roundingOfTheServersPositionDoesNotBreakTheTrail()
    {
        tick(0D);
        tick(1.0001D);
        tick(1.9999D);
        assertUnbroken(2.9999D);
        assertEquals(3, drawn.size());
    }

    @Test
    void effectsHeldBackAreDrawnWithTheNextTick()
    {
        flown += trail.fly(at(0D), at(1D));
        tick(1D);
        assertUnbroken(2);
        assertEquals(2, drawn.size());
    }

    @Test
    void aDeflectedRoundStartsAnewWhereItWasTurned()
    {
        tick(0D);
        trail.restart(at(0.5D));
        List<FlightTrail.Stretch> back = trail.advance(at(0.5D), at(-0.5D));
        assertEquals(List.of(new FlightTrail.Stretch(at(0.5D), at(-0.5D))), back);
    }

    @Test
    void aRoundMovedFarAwayDrawsNoLineAcross()
    {
        tick(0D);
        assertEquals(List.of(new FlightTrail.Stretch(at(50D), at(51D))), trail.advance(at(50D), at(51D)));
        assertEquals(STEP, new FlightTrail(at(0D)).fly(at(50D), at(51D)), EPSILON);
    }

    @Test
    void aRoundAtRestStillSmokes()
    {
        tick(0D);
        assertEquals(List.of(new FlightTrail.Stretch(at(1D), at(1D))), trail.advance(at(1D), at(1D)));
        assertEquals(0D, trail.fly(at(1D), at(1D)), EPSILON);
    }

    /** Flies a tick's worth from the given place, counted in ticks of flight, as the round does wherever the server has put it. */
    private void tick(double from)
    {
        flown += trail.fly(at(from), at(from + 1D));
        assertEquals((from + 1D) * STEP, flown, EPSILON);
        drawn.addAll(trail.advance(at(from), at(from + 1D)));
    }

    private void assertUnbroken(double ticks)
    {
        Vec3 end = at(0D);
        for (FlightTrail.Stretch stretch : drawn)
        {
            assertEquals(0D, end.distanceTo(stretch.from()), EPSILON);
            assertTrue(stretch.to().x > stretch.from().x);
            end = stretch.to();
        }
        assertEquals(0D, at(ticks).distanceTo(end), EPSILON);
    }

    private static Vec3 at(double ticks)
    {
        return new Vec3(10D + ticks * STEP, 65D, -4D);
    }
}
