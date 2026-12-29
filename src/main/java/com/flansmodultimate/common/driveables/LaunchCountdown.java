package com.flansmodultimate.common.driveables;

/**
 * The wait between pulling the trigger of a weapon bank and the round leaving, from the Labjac {@code LaunchDelay} keys. A launch
 * begun runs to its end, whether or not the trigger stays held.
 */
public final class LaunchCountdown
{
    private int ticks;

    public boolean isRunning()
    {
        return ticks > 0;
    }

    /** Starts the wait. A launch already under way keeps its own time. */
    public void begin(int delay)
    {
        if (!isRunning())
            ticks = Math.max(0, delay);
    }

    /** @return whether the round leaves this tick */
    public boolean tick()
    {
        return isRunning() && --ticks == 0;
    }
}
