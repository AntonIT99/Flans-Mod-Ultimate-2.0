package com.flansmodultimate.common.teams.centre;

import com.flansmodultimate.common.teams.centre.ArenaGuide.Progress;
import com.flansmodultimate.common.teams.centre.ArenaGuide.Step;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ArenaGuideTest
{
    @Test
    void stepsFollowOneAnotherUntilTheRoundIsPlayed()
    {
        assertEquals(Step.CREATE_MAP, ArenaGuide.step(new Progress(false, 0, 0, 0, 0, 0, false, false)));
        assertEquals(Step.PLACE_BASES, ArenaGuide.step(new Progress(true, 0, 0, 1, 0, 0, false, false)));
        assertEquals(Step.ASSIGN_MAP, ArenaGuide.step(new Progress(true, 0, 0, 2, 0, 0, false, false)));
        assertEquals(Step.ASSIGN_TEAM, ArenaGuide.step(new Progress(true, 2, 1, 0, 1, 1, false, false)));
        assertEquals(Step.LINK_SPAWNS, ArenaGuide.step(new Progress(true, 2, 2, 0, 0, 1, false, false)));
        assertEquals(Step.ADD_ROUND, ArenaGuide.step(new Progress(true, 2, 2, 0, 0, 0, false, false)));
        assertEquals(Step.START, ArenaGuide.step(new Progress(true, 2, 2, 0, 0, 0, true, false)));
        assertNull(ArenaGuide.step(new Progress(true, 2, 2, 0, 0, 0, true, true)));
    }

    @Test
    void bothBasesOfOneTeamAreNotEnough()
    {
        assertEquals(Step.ASSIGN_TEAM, ArenaGuide.step(new Progress(true, 2, 1, 0, 0, 0, false, false)));
    }

    @Test
    void roundOnASingleBaseIsLeftAlone()
    {
        assertEquals(Step.START, ArenaGuide.step(new Progress(true, 1, 1, 0, 0, 0, true, false)));
    }
}
