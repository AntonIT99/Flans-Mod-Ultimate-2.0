package com.flansmodultimate.client.tutorial;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The card keeps clear of the vehicle readout and the chat. */
class TutorialPlacementTest
{
    private static final int SCREEN = 267;
    private static final float CHAT = 130F;
    private static final float VEHICLE = 77F;

    @Test
    void theCardLiesInTheMiddleWhereItIsFree()
    {
        assertEquals(118.5F, TutorialPlacement.top(SCREEN, 30F, 0F, 40F));
    }

    @Test
    void theCardStaysAboveTheChat()
    {
        assertEquals(SCREEN - CHAT - TutorialPlacement.GAP, TutorialPlacement.top(SCREEN, 100F, 0F, CHAT) + 100F);
    }

    @Test
    void theVehicleReadoutComesBeforeTheChat()
    {
        assertEquals(VEHICLE + TutorialPlacement.GAP, TutorialPlacement.top(SCREEN, 80F, VEHICLE, CHAT));
    }

    @Test
    void theCardNeverLeavesTheScreen()
    {
        assertEquals(SCREEN - 80F - TutorialPlacement.GAP, TutorialPlacement.top(SCREEN, 80F, 250F, CHAT));
        assertEquals(TutorialPlacement.GAP, TutorialPlacement.top(SCREEN, 300F, 0F, CHAT));
    }
}
