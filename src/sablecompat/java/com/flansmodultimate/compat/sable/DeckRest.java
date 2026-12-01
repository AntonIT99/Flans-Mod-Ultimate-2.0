package com.flansmodultimate.compat.sable;

/**
 * Decides whether a parked vehicle still needs to press on its deck. A deck that stays put under the weight
 * is held up by something else, and pushing it every tick would only keep its physics body awake.
 */
final class DeckRest
{
    /** Ticks a deck must stay still under the weight before it counts as held. */
    static final int SETTLE_TICKS = 40;
    private static final double STILL_SPEED_SQR = 1.0E-6D;

    private int stillTicks;

    /** Whether to apply this tick's weight, given how fast the deck moved and turned last tick. */
    boolean presses(double linearSpeedSqr, double angularSpeedSqr)
    {
        if (linearSpeedSqr + angularSpeedSqr > STILL_SPEED_SQR)
            stillTicks = 0;
        else if (stillTicks <= SETTLE_TICKS)
            stillTicks++;
        return stillTicks <= SETTLE_TICKS;
    }
}
