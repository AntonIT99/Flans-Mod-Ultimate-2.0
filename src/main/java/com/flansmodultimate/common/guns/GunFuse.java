package com.flansmodultimate.common.guns;

import org.jetbrains.annotations.NotNull;

/**
 * The slow match of a gun with the Labjac {@code hasLabigunDelay} key. Pulling the trigger lights it and the round leaves when it has
 * burnt down, whether or not the trigger is still held. Whatever would stop the gun from firing puts it out.
 */
public final class GunFuse
{
    private int ticks;

    public boolean isLit()
    {
        return ticks > 0;
    }

    public void putOut()
    {
        ticks = 0;
    }

    /**
     * Holds a shot back until the fuse has burnt down. Call once a tick.
     *
     * @param decision
     *            what the gun would do without a fuse, asked as if the trigger were pulled while the fuse is lit
     * @param length
     *            ticks from pulling the trigger to the shot
     */
    @NotNull
    public EnumFireDecision tick(@NotNull EnumFireDecision decision, int length)
    {
        if (decision != EnumFireDecision.SHOOT)
        {
            putOut();
            return decision;
        }
        if (!isLit())
        {
            ticks = Math.max(0, length);
            return isLit() ? EnumFireDecision.NO_ACTION : EnumFireDecision.SHOOT;
        }
        return --ticks == 0 ? EnumFireDecision.SHOOT : EnumFireDecision.NO_ACTION;
    }
}
