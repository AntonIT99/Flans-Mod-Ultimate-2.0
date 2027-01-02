package com.wolffsmod.npcs.client;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

class AttackWarningTest
{
    private static final Vec3 IMPACT = new Vec3(10D, 64D, 10D);

    @Test
    void aRoundTheClientNeverSeesLastsALittlePastItsLanding()
    {
        AttackWarning warning = new AttackWarning(IMPACT, 4F, 100L, 20);
        assertTrue(warning.update(null, false, 120L));
        assertTrue(warning.update(null, false, 120L + AttackWarning.LINGER));
        assertFalse(warning.update(null, false, 121L + AttackWarning.LINGER));
    }

    @Test
    void theMarkingGoesWithTheRoundOnceTheClientHasSeenIt()
    {
        AttackWarning warning = new AttackWarning(IMPACT, 4F, 100L, 20);
        assertTrue(warning.update(new Vec3(0D, 70D, 0D), false, 105L));
        assertEquals(IMPACT, warning.getCentre(), "a round in flight leaves the marking where it lands");
        assertFalse(warning.update(null, false, 110L), "the round went off early");
    }

    @Test
    void aRestingGrenadeTakesTheMarkingAlongUntilItsFuseIsWaitedOut()
    {
        AttackWarning warning = new AttackWarning(IMPACT, 4F, 100L, 20);
        Vec3 rolled = new Vec3(12D, 64D, 11D);
        assertTrue(warning.update(rolled, true, 125L));
        assertEquals(rolled, warning.getCentre());
        assertEquals(1F, warning.progress(125L, 0F));
        assertTrue(warning.update(rolled, true, 125L + AttackWarning.RESTING_LIMIT));
        assertFalse(warning.update(rolled, true, 126L + AttackWarning.RESTING_LIMIT));
    }

    @Test
    void theMarkingFlashesForTheLastQuarterOfTheFlight()
    {
        AttackWarning warning = new AttackWarning(IMPACT, 4F, 100L, 20);
        assertEquals(0.5F, warning.progress(110L, 0F), 1.0E-6F);
        assertFalse(warning.imminent(110L, 0F));
        assertTrue(warning.imminent(115L, 0F));
        assertEquals(1F, warning.progress(200L, 0F));
    }
}
