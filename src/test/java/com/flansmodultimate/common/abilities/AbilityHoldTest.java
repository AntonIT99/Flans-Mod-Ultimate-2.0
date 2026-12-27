package com.flansmodultimate.common.abilities;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** What held abilities tell the clients, when a storm strikes, and how many points a target has to give. */
class AbilityHoldTest
{
    @Test
    void linksSurviveTheirWayAsNumbers()
    {
        List<AbilityLink> links = List.of(new AbilityLink(4, 9, false), new AbilityLink(9, 12, true));
        assertEquals(links, AbilityLink.unpack(AbilityLink.pack(links)));
        assertTrue(AbilityLink.unpack(new int[]{4, 9}).isEmpty());
    }

    @Test
    void theStormStrikesEachTargetTwiceAfterItRose()
    {
        assertEquals(6, AbilityStorm.strikeCount(3));
        assertEquals(AbilityStorm.RISE_TICKS, AbilityStorm.strikeTick(0, 3));
        for (int strike = 1; strike < 6; strike++)
            assertTrue(AbilityStorm.strikeTick(strike, 3) > AbilityStorm.strikeTick(strike - 1, 3));
        assertTrue(AbilityStorm.strikeTick(71, 36) < AbilityStorm.RISE_TICKS + 44);
    }

    @Test
    void aTargetGivesPointsOnlyUpToItsHealth()
    {
        AbilityPoints.Ledger ledger = new AbilityPoints.Ledger();
        UUID target = UUID.randomUUID();
        assertEquals(15F, ledger.take(target, 15F, 20F, 0L));
        assertEquals(5F, ledger.take(target, 15F, 20F, 100L));
        assertEquals(0F, ledger.take(target, 15F, 20F, 200L));
        assertEquals(15F, ledger.take(UUID.randomUUID(), 15F, 20F, 200L));
        // Asking in vain does not put off the recovery.
        assertEquals(15F, ledger.take(target, 15F, 20F, 100L + 5L * 60L * 20L));
    }
}
