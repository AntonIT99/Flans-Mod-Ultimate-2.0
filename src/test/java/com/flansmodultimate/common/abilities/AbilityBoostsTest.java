package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.abilities.AbilityBoosts.Change;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AbilityBoostsTest
{
    @Test
    void ofSeveralGainsOnlyTheBestCounts()
    {
        Change sum = Change.sum(List.of(new Change(0.4F, 0.1F, 0F), new Change(0.2F, 0.3F, 0.2F)));
        assertEquals(new Change(0.4F, 0.3F, 0.2F), sum);
        assertEquals(Change.NONE, Change.sum(List.of()));
    }

    @Test
    void aBurdenIsTakenFromTheBestGain()
    {
        Change sum = Change.sum(List.of(new Change(0.5F, 0.5F, 0F), new Change(-0.25F, -0.25F, 0F), new Change(-0.125F, -0.5F, 0F)));
        assertEquals(new Change(0.25F, 0F, 0F), sum);
    }

    @Test
    void theShocksOfAQuakeRunFartherWithTime()
    {
        assertTrue(AbilityQuake.reach(10F, 0) > 3F);
        assertTrue(AbilityQuake.reach(10F, 20) > AbilityQuake.reach(10F, 0));
        assertEquals(10F, AbilityQuake.reach(10F, 200));
    }
}
