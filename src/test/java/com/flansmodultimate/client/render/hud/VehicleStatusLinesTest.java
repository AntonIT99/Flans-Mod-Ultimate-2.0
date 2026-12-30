package com.flansmodultimate.client.render.hud;

import com.flansmodultimate.client.render.hud.VehicleStatusLines.Flooding;
import com.flansmodultimate.client.render.hud.VehicleStatusLines.Repair;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VehicleStatusLinesTest
{
    @Test
    void roundingInTheSumOfManyPartsIsNoDamage()
    {
        assertFalse(VehicleStatusLines.isDamaged(99.99999F));
        assertEquals(Flooding.NONE, Flooding.of(99.99999F));
        assertTrue(VehicleStatusLines.isDamaged(99.8F));
    }

    @Test
    void floodingFollowsWhatIsLeftOfTheHull()
    {
        assertEquals(Flooding.NONE, Flooding.of(100F));
        assertEquals(Flooding.MINOR, Flooding.of(99F));
        assertEquals(Flooding.HEAVY, Flooding.of(75F));
        assertEquals(Flooding.SEVERE, Flooding.of(40F));
        assertEquals(Flooding.ABANDON, Flooding.of(10F));
    }

    @Test
    void theRepairLineNamesTheNextStepAndOnlyShowsWhenThereIsSomethingToRepair()
    {
        assertNull(Repair.of(false, false, true, true));
        assertEquals(Repair.READY, Repair.of(false, true, true, true));
        assertEquals(Repair.THROTTLE, Repair.of(false, true, false, true));
        assertEquals(Repair.LAND, Repair.of(false, true, false, false));
        assertEquals(Repair.RUNNING, Repair.of(true, true, true, true));
    }

    @Test
    void theSpeedOfSoundIsMachOne()
    {
        assertEquals(1D, VehicleStatusLines.mach(343D / 20D), 1.0E-9D);
    }

    @Test
    void theAttitudeModelFitsItsBoxAndLeavesTheHotbarLinesAlone()
    {
        // A ship is long, but seen from behind; an aircraft may loop, so its length counts in full.
        assertTrue(VehicleAttitudeHud.scale(30D, 40D, 250D, false) > VehicleAttitudeHud.scale(30D, 40D, 250D, true));
        assertEquals(0F, VehicleAttitudeHud.scale(0D, 0D, 0D, false));
        assertTrue(VehicleAttitudeHud.hasRoom(480));
        assertFalse(VehicleAttitudeHud.hasRoom(427));
    }
}
