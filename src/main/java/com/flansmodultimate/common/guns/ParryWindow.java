package com.flansmodultimate.common.guns;

import org.jetbrains.annotations.Nullable;

/**
 * When a raised guard parries, in game time.
 *
 * @param until
 *            first tick at which hits are no longer parried
 * @param readyAt
 *            first tick at which raising the guard again opens another window
 */
record ParryWindow(long until, long readyAt)
{
    /** Ticks after a window closes in which raising the guard only blocks, so that tapping the key does not parry everything. */
    static final int RECOVERY_TICKS = 20;

    /** @return the window after raising a guard now: a new one, or the previous one while it is still open or recovering */
    @Nullable
    static ParryWindow raise(@Nullable ParryWindow previous, long now, int parryTime)
    {
        if (parryTime <= 0 || previous != null && now < previous.readyAt())
            return previous;
        return new ParryWindow(now + parryTime, now + parryTime + RECOVERY_TICKS);
    }

    boolean isOpen(long now)
    {
        return now < until;
    }
}
