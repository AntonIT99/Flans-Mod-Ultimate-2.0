package com.flansmodultimate.common.driveables.physics;

import org.junit.jupiter.api.Test;

import java.util.function.DoubleUnaryOperator;

import static org.junit.jupiter.api.Assertions.*;

class StrideFootprintTest
{
    private static StrideFootprint over(DoubleUnaryOperator ground)
    {
        StrideFootprint footprint = new StrideFootprint(7);
        for (int row = 0; row < 7; row++)
        {
            double share = row / 3D - 1D;
            footprint.add(share, ground.applyAsDouble(share));
        }
        return footprint;
    }

    @Test
    void aWallOrATrenchLeavesTheBodyWhereItIs()
    {
        assertEquals(0D, over(share -> Math.abs(share) < 0.4D ? 3D : 0D).height());
        assertEquals(0D, over(share -> Math.abs(share) < 0.4D ? Double.NEGATIVE_INFINITY : 0D).height());
    }

    @Test
    void groundBelowHalfOfTheStrideRaisesIt()
    {
        assertEquals(2D, over(share -> share > -0.1D ? 2D : 0D).height());
    }

    @Test
    void withoutGroundNothingCarriesIt()
    {
        assertEquals(Double.NEGATIVE_INFINITY, over(share -> Double.NEGATIVE_INFINITY).height());
        assertEquals(Double.NEGATIVE_INFINITY, new StrideFootprint(7).height());
        assertEquals(0F, over(share -> share > 0D ? 0D : Double.NEGATIVE_INFINITY).slope(4D));
    }

    @Test
    void itFeelsTheSlope()
    {
        assertEquals(45F, over(share -> share > 0D ? 2D : -2D).slope(4D), 0.01F);
        assertEquals(-45F, over(share -> share > 0D ? -2D : 2D).slope(4D), 0.01F);
    }

    @Test
    void theLegsCatchAFallAndReachTheirHeight()
    {
        double y = 1D;
        double speed = -0.9D;
        for (int tick = 0; tick < 80; tick++)
        {
            speed = StrideFootprint.carry(speed - 0.08D, 2D - y);
            y += speed;
            assertTrue(y > 0D, "falls through at " + tick);
        }
        assertEquals(2D, y, 0.02D);
    }
}
