package com.flansmodultimate.common.driveables;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class RemoteDroneLinkTest
{
    @Test
    void aDroneIsInRangeInsideTheSquareOfChunksSentToItsPilotShortOfTheLastRing()
    {
        assertTrue(RemoteDroneLink.withinRange(0, 0, 0, 0, 10));
        assertTrue(RemoteDroneLink.withinRange(9, -9, 0, 0, 10));
        assertFalse(RemoteDroneLink.withinRange(10, 0, 0, 0, 10));
        assertFalse(RemoteDroneLink.withinRange(3, -14, 3, -4, 10));
        assertTrue(RemoteDroneLink.withinRange(-5, 100, -1, 96, 5));
    }

    @Test
    void aRemotePilotWorksTheSwitchesButCannotLeaveAnythingThatNeedsSomeoneAtTheAircraft()
    {
        int permitted = RemoteDroneLink.PERMITTED_ACTIONS;
        for (int action : new int[] {DriveableInput.TOGGLE_GEAR, DriveableInput.TOGGLE_ENGINE, DriveableInput.TOGGLE_MODE, DriveableInput.FLARE, DriveableInput.SWITCH_AMMO})
            assertTrue(DriveableInput.isDown(permitted, action), Integer.toBinaryString(action));
        for (int action : new int[] {DriveableInput.EXIT, DriveableInput.MENU, DriveableInput.CHANGE_SEAT, DriveableInput.REPAIR, DriveableInput.DOCK})
            assertFalse(DriveableInput.isDown(permitted, action), Integer.toBinaryString(action));
        assertEquals(0, permitted & DriveableInput.CONTINUOUS_MASK, "held controls pass through the input mask, not as actions");
    }

    @Test
    void everyOutcomeHasAMessage() throws IOException
    {
        JsonObject english;
        try (InputStream stream = RemoteDroneLinkTest.class.getResourceAsStream("/assets/flansmodultimate/lang/en_us.json"))
        {
            assertNotNull(stream);
            english = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        for (RemoteDroneLink.Outcome outcome : RemoteDroneLink.Outcome.values())
            assertTrue(english.has(outcome.translationKey()), outcome.translationKey());
    }
}
