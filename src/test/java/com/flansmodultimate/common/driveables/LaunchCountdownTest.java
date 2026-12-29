package com.flansmodultimate.common.driveables;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LaunchCountdownTest
{
    @Test
    void theRoundLeavesOnceAfterTheDelay()
    {
        LaunchCountdown launch = new LaunchCountdown();
        assertFalse(launch.tick());
        launch.begin(3);
        assertTrue(launch.isRunning());
        assertFalse(launch.tick());
        assertFalse(launch.tick());
        assertTrue(launch.tick());
        assertFalse(launch.isRunning());
        assertFalse(launch.tick());
    }

    @Test
    void aHeldTriggerDoesNotRestartTheLaunch()
    {
        LaunchCountdown launch = new LaunchCountdown();
        launch.begin(2);
        assertFalse(launch.tick());
        launch.begin(2);
        assertTrue(launch.tick());
    }

    @Test
    void noDelayBeginsNothing()
    {
        LaunchCountdown launch = new LaunchCountdown();
        launch.begin(0);
        launch.begin(-4);
        assertFalse(launch.isRunning());
    }
}
