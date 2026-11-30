package com.flansmodultimate.client.distant;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DistantContactOpticsTest
{
    /** A render distance of 12 chunks: the far clip plane lies four times as far away. */
    private static final double RENDER_DISTANCE = 192D;
    private static final double DEPTH_FAR = RENDER_DISTANCE * 4D;
    /** Vertical projection scale of a 70 degree field of view. */
    private static final float FOV_70 = (float) (1D / Math.tan(Math.toRadians(35D)));

    @Test
    void aLengthHalvesOnScreenWhenItsDistanceDoubles()
    {
        float pixelsPerBlock = DistantContactOptics.pixelsPerBlock(FOV_70, 1080);
        assertEquals(771.2F, pixelsPerBlock, 0.1F);
        float near = DistantContactOptics.spanPixels(5D, 500D, pixelsPerBlock);
        assertEquals(7.7F, near, 0.1F);
        assertEquals(near * 0.5F, DistantContactOptics.spanPixels(5D, 1000D, pixelsPerBlock), 1.0E-3F);
    }

    @Test
    void aLengthThatCannotBeMeasuredIsNeverTooSmall()
    {
        assertEquals(Float.POSITIVE_INFINITY, DistantContactOptics.spanPixels(0D, 500D, 771F));
        assertEquals(Float.POSITIVE_INFINITY, DistantContactOptics.spanPixels(Double.NaN, 500D, 771F));
        assertEquals(Float.POSITIVE_INFINITY, DistantContactOptics.spanPixels(5D, Double.NaN, 771F));
        // The camera is inside it
        assertEquals(Float.POSITIVE_INFINITY, DistantContactOptics.spanPixels(5D, 3D, 771F));
        assertEquals(Float.POSITIVE_INFINITY, DistantContactOptics.spanPixels(5D, 500D, 0F));
        assertEquals(0F, DistantContactOptics.pixelsPerBlock(Float.NaN, 1080));
    }

    @Test
    void aDotSpansTheLeastSizeOnScreen()
    {
        float pixelsPerBlock = DistantContactOptics.pixelsPerBlock(FOV_70, 1080);
        float halfSize = DistantContactOptics.dotHalfSize(2F, 3000D, pixelsPerBlock);
        assertEquals(2F, DistantContactOptics.spanPixels(2D * halfSize, 3000D, pixelsPerBlock), 1.0E-3F);
    }

    @Test
    void aShapeGetsADotOnceItsThinnestSideIsBelowTheLeastSize()
    {
        float pixelsPerBlock = DistantContactOptics.pixelsPerBlock(FOV_70, 1080);
        // A bomber 6 blocks high: 3.9 pixels at 1200 blocks, 1.6 at 2900
        assertFalse(DistantContactOptics.needsDot(6D, 1200D, pixelsPerBlock, 2F));
        assertTrue(DistantContactOptics.needsDot(6D, 2900D, pixelsPerBlock, 2F));
        assertFalse(DistantContactOptics.needsDot(6D, 2900D, pixelsPerBlock, 0F));
        assertFalse(DistantContactOptics.needsDot(6D, 2900D, 0F, 2F));
        // Its wings still reach past the dot there, and no longer do from much farther away
        assertFalse(DistantContactOptics.fitsInDot(20D, 2900D, pixelsPerBlock, 2F));
        assertTrue(DistantContactOptics.fitsInDot(20D, 16000D, pixelsPerBlock, 2F));
    }

    @Test
    void anAircraftIsDrawnBehindTheVanillaTerrainAndWithinTheFarPlane()
    {
        // Near enough already
        assertEquals(1F, DistantContactOptics.depthScale(RENDER_DISTANCE, DEPTH_FAR));
        double distance = 2000D;
        double drawn = distance * DistantContactOptics.depthScale(distance, DEPTH_FAR);
        assertTrue(drawn < DEPTH_FAR);
        // The far corner of the vanilla terrain, one section past the render distance on every axis
        assertTrue(drawn > Math.sqrt(3D) * (RENDER_DISTANCE + 16D));
        assertEquals(1F, DistantContactOptics.depthScale(distance, 0D));
        assertEquals(1F, DistantContactOptics.depthScale(Double.NaN, DEPTH_FAR));
    }

    @Test
    void hazeThickensFromTheChunkEdgeToTheEndOfTheRange()
    {
        assertEquals(DistantContactOptics.HAZE_NEAR, DistantContactOptics.haze(100D, 176D, 2048D));
        assertEquals(DistantContactOptics.HAZE_NEAR, DistantContactOptics.haze(176D, 176D, 2048D));
        assertEquals(DistantContactOptics.HAZE_FAR, DistantContactOptics.haze(2048D, 176D, 2048D));
        assertEquals(DistantContactOptics.HAZE_FAR, DistantContactOptics.haze(5000D, 176D, 2048D));
        float middle = DistantContactOptics.haze(1112D, 176D, 2048D);
        assertEquals((DistantContactOptics.HAZE_NEAR + DistantContactOptics.HAZE_FAR) * 0.5F, middle, 1.0E-4F);
        // A range that ends within the chunks leaves nothing to thicken over
        assertEquals(DistantContactOptics.HAZE_FAR, DistantContactOptics.haze(300D, 176D, 100D));
    }

    @Test
    void theFogPositionUndoesTheFogsEasing()
    {
        for (float fraction : new float[]{0F, 0.1F, 0.3F, 0.5F, 0.85F, 1F})
        {
            float position = DistantContactOptics.fogPosition(fraction);
            // What the fog shader makes of the position: a smoothstep
            assertEquals(fraction, position * position * (3F - 2F * position), 1.0E-4F);
        }
        assertEquals(0F, DistantContactOptics.fogPosition(-1F), 1.0E-6F);
        assertEquals(1F, DistantContactOptics.fogPosition(2F), 1.0E-6F);
    }
}
