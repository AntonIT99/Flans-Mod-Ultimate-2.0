package com.flansmodultimate.common.driveables;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.flansmodultimate.common.raytracing.RotatedAxes;
import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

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

    /** Guided rounds a remote drone fires steer by where its camera looks, which has to be straight out of the airframe's nose. */
    @Test
    void theRemoteCameraLooksOutOfTheNose()
    {
        Vec3 noseLocal = LegacyDriveableCoordinates.applyPlaneModelFacing(LegacyDriveableCoordinates.toLocal(new Vec3(1D, 0D, 0D)));
        float[][] attitudes = {{0F, 0F, 0F}, {37F, 0F, 0F}, {-120F, 25F, 0F}, {200F, -40F, 30F}, {75F, 60F, -70F}};
        for (float[] attitude : attitudes)
        {
            RotatedAxes axes = new RotatedAxes(attitude[0], 0F, 0F);
            axes.rotateLocalPitch(attitude[1]);
            axes.rotateLocalRoll(attitude[2]);
            Vec3 nose = LegacyDriveableCoordinates.modelLocalToWorldDirection(noseLocal, axes.getYaw(), axes.getPitch(), axes.getRoll()).normalize();
            Vec3 view = RemoteDroneLink.viewDirection(axes.getYaw(), axes.getPitch(), axes.getRoll());
            assertEquals(0D, view.subtract(nose).length(), 1.0E-4D, Arrays.toString(attitude));
        }
    }

    @Test
    void onlyALostOrOutOfRangeDroneCutsItsFeedToStatic()
    {
        for (RemoteDroneLink.Outcome outcome : RemoteDroneLink.Outcome.values())
            assertEquals(outcome == RemoteDroneLink.Outcome.LOST || outcome == RemoteDroneLink.Outcome.SIGNAL_LOST, outcome.cutsFeed(), outcome.name());
    }
}
