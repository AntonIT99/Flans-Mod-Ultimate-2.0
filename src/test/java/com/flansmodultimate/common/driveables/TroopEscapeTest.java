package com.flansmodultimate.common.driveables;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TroopEscapeTest
{
    @Test
    void theLastSoldierAboardDiesWithTheBurningVehicle()
    {
        assertTrue(TroopHold.mayEscape(8));
        assertTrue(TroopHold.mayEscape(2));
        assertFalse(TroopHold.mayEscape(1));
        assertFalse(TroopHold.mayEscape(0));
    }
}
