package com.flansmodultimate.client.jetpack;

/**
 * Turns the jump key into thrust: pressing it in the air thrusts at once, and holding it on from a jump thrusts after a moment, so
 * that an ordinary jump burns no fuel. Once shut off, the jetpack stays off until the key is released.
 */
final class JetpackTrigger
{
    /** Ticks in the air before the key held from a jump thrusts, just short of the top of the jump. */
    static final int HOLD_TICKS = 5;

    private boolean jumpWasDown;
    private boolean pressedInAir;
    private boolean shutOff;
    private int airTicks;

    /** @return whether the wearer wants thrust this tick */
    boolean update(boolean jumpDown, boolean onGround)
    {
        if (!jumpDown)
        {
            shutOff = false;
            pressedInAir = false;
        }
        else if (!jumpWasDown)
            pressedInAir = !onGround;
        jumpWasDown = jumpDown;
        airTicks = onGround ? 0 : airTicks + 1;
        return jumpDown && !onGround && !shutOff && (pressedInAir || airTicks > HOLD_TICKS);
    }

    /** Ignores the key until it is released. */
    void shutOff()
    {
        shutOff = true;
    }
}
