package com.flansmodultimate.common.abilities;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AbilityEnergyTest
{
    @Test
    void energyComesBackOnlyAfterAPauseAndThenFivePerSecond()
    {
        AbilityEnergy energy = new AbilityEnergy();
        energy.spend(50F);
        tick(energy, AbilityEnergy.REFILL_DELAY_TICKS);
        assertEquals(50F, energy.getEnergy());
        tick(energy, 20);
        assertEquals(55F, energy.getEnergy(), 1.0E-3F);
        energy.spend(5F);
        tick(energy, 1);
        assertEquals(50F, energy.getEnergy(), 1.0E-3F);
    }

    @Test
    void runningDryHoldsUntilEnoughIsBack()
    {
        AbilityEnergy energy = new AbilityEnergy();
        energy.spend(500F);
        assertEquals(0F, energy.getEnergy());
        assertTrue(energy.isExhausted());
        energy.setEnergy(AbilityEnergy.RESTART_ENERGY - 1F);
        assertTrue(energy.isExhausted());
        energy.setEnergy(AbilityEnergy.RESTART_ENERGY);
        assertFalse(energy.isExhausted());
    }

    @Test
    void cooldownsRunOutAndAShorterOneDoesNotCutALongerOne()
    {
        AbilityEnergy energy = new AbilityEnergy();
        energy.startCooldown("push", 10);
        energy.startCooldown("push", 4);
        assertEquals(10, energy.cooldown("push"));
        tick(energy, 9);
        assertEquals(1, energy.cooldown("push"));
        tick(energy, 1);
        assertEquals(0, energy.cooldown("push"));
        assertTrue(energy.getCooldowns().isEmpty());
    }

    @Test
    void savingKeepsEverything()
    {
        AbilityEnergy energy = new AbilityEnergy();
        energy.spend(100F);
        energy.lock();
        energy.startCooldown("push", 30);
        AbilityEnergy loaded = AbilityEnergy.load(energy.save());
        assertEquals(0F, loaded.getEnergy());
        assertTrue(loaded.isExhausted());
        assertEquals(AbilityEnergy.LOCK_TICKS, loaded.getLock());
        assertEquals(AbilityEnergy.REFILL_DELAY_TICKS, loaded.getRefillDelay());
        assertEquals(30, loaded.cooldown("push"));
    }

    private static void tick(AbilityEnergy energy, int ticks)
    {
        for (int i = 0; i < ticks; i++)
            energy.tick(1F);
    }
}
