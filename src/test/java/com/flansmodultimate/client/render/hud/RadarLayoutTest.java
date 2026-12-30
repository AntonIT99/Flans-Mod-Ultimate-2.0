package com.flansmodultimate.client.render.hud;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RadarLayoutTest
{
    private static final float EPSILON = 0.001F;

    @Test
    void theDirectionThePlayerLooksInIsUp()
    {
        // Facing north, with the contact north, then east of the player.
        assertBlip(0F, 0.5F, RadarLayout.project(0D, -50D, 180F, 100F));
        assertBlip(0.5F, 0F, RadarLayout.project(50D, 0D, 180F, 100F));
        // Facing east, the same contact in the east is ahead.
        assertBlip(0F, 0.5F, RadarLayout.project(50D, 0D, -90F, 100F));
    }

    @Test
    void aContactOutOfRangeStaysAtTheRim()
    {
        RadarLayout.Blip blip = RadarLayout.project(0D, 300D, 0F, 100F);
        assertBlip(0F, 1F, blip);
        assertTrue(blip.clamped());
    }

    @Test
    void theScreenZoomsInUntilTheFurthestContactJustFits()
    {
        assertEquals(1024F, RadarLayout.shownRange(1024F, 0D, 0F), EPSILON);
        assertEquals(1024F, RadarLayout.shownRange(1024F, 900D, 0F), EPSILON);
        assertEquals(128F, RadarLayout.shownRange(1024F, 110D, 0F), EPSILON);
        assertEquals(64F, RadarLayout.shownRange(1024F, 5D, 0F), EPSILON);
        assertEquals(69F, RadarLayout.shownRange(69F, 5D, 0F), EPSILON);
    }

    @Test
    void theZoomDoesNotFlickerForAContactAtItsLimit()
    {
        assertEquals(128F, RadarLayout.shownRange(1024F, 60D, 128F), EPSILON);
        assertEquals(64F, RadarLayout.shownRange(1024F, 50D, 128F), EPSILON);
        assertEquals(128F, RadarLayout.shownRange(1024F, 62D, 64F), EPSILON);
    }

    @Test
    void theScreenGoesBelowTheReadoutAndBesideItWhereThatIsFull()
    {
        assertEquals(new RadarLayout.Position(560F, 104F), RadarLayout.place(550F, 100F, 636F, 280F, 76F, 90F));
        assertEquals(new RadarLayout.Position(466F, 34F), RadarLayout.place(550F, 200F, 636F, 280F, 76F, 90F));
    }

    @Test
    void theSizeFollowsTheScreenWithinLimits()
    {
        assertEquals(48F, RadarLayout.size(200, 1F), EPSILON);
        assertEquals(72F, RadarLayout.size(360, 1F), EPSILON);
        assertEquals(192F, RadarLayout.size(1080, 2F), EPSILON);
    }

    private static void assertBlip(float right, float up, RadarLayout.Blip blip)
    {
        assertEquals(right, blip.right(), EPSILON);
        assertEquals(up, blip.up(), EPSILON);
    }
}
