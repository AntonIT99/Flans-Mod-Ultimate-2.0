package com.flansmodultimate.common.driveables.autopilot;

import com.flansmodultimate.common.driveables.DriveableInput;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ControlTakeoverTest
{
    @Test
    void aNewKeyTakesOverAndAHeldOneOnlyAfterItWasReleased()
    {
        ControlTakeover takeover = new ControlTakeover(DriveableInput.FORWARD, 0F, 0F);
        assertFalse(takeover.takes(DriveableInput.FORWARD, 0F, 0F, false));
        assertFalse(takeover.takes(0, 0F, 0F, false));
        assertTrue(takeover.takes(DriveableInput.FORWARD, 0F, 0F, false));
        assertTrue(new ControlTakeover(DriveableInput.FORWARD, 0F, 0F).takes(DriveableInput.FORWARD | DriveableInput.LEFT, 0F, 0F, false));
    }

    @Test
    void everyFlightControlTakesOverAndNothingElseDoes()
    {
        for (int control : new int[]{DriveableInput.FORWARD, DriveableInput.BACKWARD, DriveableInput.LEFT, DriveableInput.RIGHT, DriveableInput.ASCEND, DriveableInput.DESCEND,
            DriveableInput.ROLL_LEFT, DriveableInput.ROLL_RIGHT, DriveableInput.TOGGLE_AIR_BRAKE, DriveableInput.TOGGLE_AFTERBURNER, DriveableInput.TOGGLE_GEAR, DriveableInput.TOGGLE_MODE,
            DriveableInput.HOVER})
            assertTrue(new ControlTakeover(0, 0F, 0F).takes(control, 0F, 0F, false), Integer.toHexString(control));
        assertFalse(new ControlTakeover(0, 0F, 0F).takes(~ControlTakeover.CONTROLS, 0F, 0F, true));
    }

    @Test
    void onlyAClearMovementOfTheMouseTakesOver()
    {
        ControlTakeover takeover = new ControlTakeover(0, 12F, 0F);
        assertFalse(takeover.takes(0, 12F, 0F, true), "deflected since before");
        assertFalse(takeover.takes(0, 4F, -4F, true));
        assertFalse(takeover.takes(0, 0F, 9F, false), "not in mouse flight");
        assertTrue(takeover.takes(0, 0F, -6F, true));
    }
}
