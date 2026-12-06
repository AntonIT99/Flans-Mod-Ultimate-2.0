package com.flansmodultimate.common.guns;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class DroneMunitionControlsTest
{
    @Test
    void eachTapRaisesTheSignalWhichDiesAwayAsTheForksLauncherSignalDoes()
    {
        UUID pilot = UUID.randomUUID();
        assertNull(DroneMunitionControls.get(pilot, 0L));
        DroneMunitionControls.report(pilot, 100L, 0, 1, 0, 0, 0);
        assertEquals(1F, DroneMunitionControls.get(pilot, 100L).pitchSignal(), 1.0E-6F);
        assertEquals(0.8F, DroneMunitionControls.get(pilot, 101L).pitchSignal(), 1.0E-6F);
        assertEquals(0.64F, DroneMunitionControls.get(pilot, 102L).pitchSignal(), 1.0E-6F);
        assertEquals(0F, DroneMunitionControls.get(pilot, 104L).pitchSignal(), "under half a tap it is gone");

        DroneMunitionControls.report(pilot, 200L, 0, 0, 20, 0, 3);
        DroneMunitionControls.Controls tapped = DroneMunitionControls.get(pilot, 200L);
        assertEquals(-DroneMunitionControls.MAX_TAPS, tapped.pitchSignal(), 1.0E-6F, "a report counts at most eight taps a key");
        assertEquals(-3F, tapped.yawSignal(), 1.0E-6F, "left is negative");
        DroneMunitionControls.report(pilot, 200L, 0, 0, 8, 0, 0);
        assertEquals(-9F, DroneMunitionControls.get(pilot, 200L).pitchSignal(), 1.0E-6F, "the fork's limit");
    }

    @Test
    void heldKeysGiveTheCollectiveAndYawAxes()
    {
        UUID pilot = UUID.randomUUID();
        DroneMunitionControls.report(pilot, 5L, DroneMunitionControls.CLIMB | DroneMunitionControls.YAW_LEFT | DroneMunitionControls.HOVER, 0, 0, 0, 0);
        DroneMunitionControls.Controls controls = DroneMunitionControls.get(pilot, 9L);
        assertEquals(1F, controls.axis(DroneMunitionControls.CLIMB, DroneMunitionControls.SINK));
        assertEquals(-1F, controls.axis(DroneMunitionControls.YAW_RIGHT, DroneMunitionControls.YAW_LEFT));
        assertTrue(controls.isHeld(DroneMunitionControls.HOVER));
        assertEquals(5L, controls.reportedAt());
        DroneMunitionControls.report(pilot, 6L, DroneMunitionControls.CLIMB | DroneMunitionControls.SINK | 0x80, 0, 0, 0, 0);
        assertEquals(0F, DroneMunitionControls.get(pilot, 6L).axis(DroneMunitionControls.CLIMB, DroneMunitionControls.SINK), "both keys cancel");
        assertEquals(DroneMunitionControls.CLIMB | DroneMunitionControls.SINK, DroneMunitionControls.get(pilot, 6L).held(), "unknown bits are dropped");
    }

    @Test
    void anOverspeedTakesTheEdgeOffThePilotsSignal()
    {
        UUID pilot = UUID.randomUUID();
        DroneMunitionControls.report(pilot, 0L, 0, 5, 0, 0, 0);
        DroneMunitionControls.scalePitchSignal(pilot, 0L, 0.7F);
        assertEquals(3.5F, DroneMunitionControls.get(pilot, 0L).pitchSignal(), 1.0E-5F);
    }
}
