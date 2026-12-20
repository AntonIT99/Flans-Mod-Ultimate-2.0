package com.flansmodultimate.client.input;

import org.junit.jupiter.api.Test;

import net.minecraft.world.InteractionHand;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HeldGunTrackerTest
{
    private static final String RIFLE = "rifle";
    private static final String PISTOL = "pistol";

    private final HeldGunTracker<String> tracker = new HeldGunTracker<>();

    @Test
    void gunIsDrawnOnceWhileItStaysInTheHand()
    {
        assertTrue(tracker.hold(InteractionHand.MAIN_HAND, RIFLE, 0));
        assertFalse(tracker.hold(InteractionHand.MAIN_HAND, RIFLE, 0));
    }

    @Test
    void sameGunIsDrawnAgainAfterAnEmptyHand()
    {
        tracker.hold(InteractionHand.MAIN_HAND, RIFLE, 0);
        tracker.release(InteractionHand.MAIN_HAND);

        assertTrue(tracker.hold(InteractionHand.MAIN_HAND, RIFLE, 0));
    }

    @Test
    void otherGunsAndSlotsAreDrawn()
    {
        tracker.hold(InteractionHand.MAIN_HAND, RIFLE, 0);

        assertTrue(tracker.hold(InteractionHand.MAIN_HAND, RIFLE, 1));
        assertTrue(tracker.hold(InteractionHand.MAIN_HAND, PISTOL, 1));
    }

    @Test
    void offHandGunIgnoresTheSelectedSlot()
    {
        tracker.hold(InteractionHand.OFF_HAND, PISTOL, 0);

        assertFalse(tracker.hold(InteractionHand.OFF_HAND, PISTOL, 3));
        tracker.release(InteractionHand.MAIN_HAND);
        assertFalse(tracker.hold(InteractionHand.OFF_HAND, PISTOL, 3));
    }
}
