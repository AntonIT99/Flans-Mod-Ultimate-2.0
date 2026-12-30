package com.flansmodultimate.common.driveables.radar;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RadarRulesTest
{
    private static final int SEA_LEVEL = 63;

    @Test
    void anAircraftRadarNeedsMoreHeightThanAGroundOne()
    {
        assertTrue(RadarRules.isTooLow(29.9D, SEA_LEVEL, false));
        assertFalse(RadarRules.isTooLow(30D, SEA_LEVEL, false));
        assertTrue(RadarRules.isTooLow(39.9D, SEA_LEVEL, true));
        assertFalse(RadarRules.isTooLow(40D, SEA_LEVEL, true));
    }

    @Test
    void theHeightCountsFromTheSeaSoARadarWorksInAFlatWorld()
    {
        assertFalse(RadarRules.isTooLow(-60D, -63, true));
    }

    @Test
    void aRoofCoversButTheDriveablesOwnHeightDoesNot()
    {
        assertTrue(RadarRules.isUnderOpenSky(64D, 64));
        assertTrue(RadarRules.isUnderOpenSky(64D, 66));
        assertFalse(RadarRules.isUnderOpenSky(64D, 67));
    }

    @Test
    void aPassiveRadarHearsOnlyThoseThatEmit()
    {
        assertTrue(RadarRules.isVisible(true, true, false));
        assertTrue(RadarRules.isVisible(true, false, true));
        assertFalse(RadarRules.isVisible(true, false, false));
        assertFalse(RadarRules.isVisible(false, true, true));
    }

    @Test
    void authoredNumbersStayWithinWhatAServerCanBear()
    {
        assertEquals(250F, RadarRules.range(250F));
        assertEquals(RadarRules.MAX_RANGE, RadarRules.range(50_000F));
        assertEquals(RadarRules.DEFAULT_RANGE, RadarRules.range(Float.NaN));
        assertEquals(RadarRules.DEFAULT_RANGE, RadarRules.range(-1F));
        assertEquals(RadarRules.MIN_REFRESH_DELAY, RadarRules.refreshDelay(0));
        assertEquals(40, RadarRules.refreshDelay(40));
        assertEquals(RadarRules.MAX_REFRESH_DELAY, RadarRules.refreshDelay(Integer.MAX_VALUE));
        assertTrue(RadarRules.isInRange(3D, 4D, 5D));
        assertFalse(RadarRules.isInRange(3D, 4.1D, 5D));
    }
}
