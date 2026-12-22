package com.wolffsmod.npcs.tactics;

import com.wolffsmod.npcs.sim.NpcTuning;
import com.wolffsmod.npcs.sim.NpcTuning.Retarget;
import com.wolffsmod.npcs.sim.NpcTuning.Value;
import org.junit.jupiter.api.Test;

import net.minecraft.nbt.CompoundTag;

import static org.junit.jupiter.api.Assertions.*;

class NpcRetargetingTest
{
    private static final double FAR = 400D;
    private static final double NEAR = 25D;

    @Test
    void theDefaultIsCustomNpcsOwnTurnToANearerAttacker()
    {
        NpcTuning tuning = new NpcTuning();
        assertEquals(Retarget.NEAREST, tuning.retarget());
        assertTrue(NpcRetargeting.turns(Retarget.NEAREST, 0, 99, FAR, NEAR, 0F, 0F));
        assertFalse(NpcRetargeting.turns(Retarget.NEAREST, 0, 99, NEAR, FAR, 0F, 50F));
    }

    @Test
    void aNeverPolicyKeepsItsTargetWhoeverHitsIt()
    {
        assertFalse(NpcRetargeting.turns(Retarget.NEVER, 100, 0, FAR, NEAR, 0F, 50F));
    }

    @Test
    void theChancePolicyTurnsOnANearerAttackerOnlyWhenTheRollIsBelowItsChance()
    {
        assertTrue(NpcRetargeting.turns(Retarget.CHANCE, 25, 24, FAR, NEAR, 0F, 0F));
        assertFalse(NpcRetargeting.turns(Retarget.CHANCE, 25, 25, FAR, NEAR, 0F, 0F));
        assertFalse(NpcRetargeting.turns(Retarget.CHANCE, 100, 0, NEAR, FAR, 0F, 0F));
        assertFalse(NpcRetargeting.turns(Retarget.CHANCE, 0, 0, FAR, NEAR, 0F, 0F));
    }

    @Test
    void theDamagePolicyTurnsOnWhoeverHasHurtItMoreWhereverTheyAre()
    {
        assertTrue(NpcRetargeting.turns(Retarget.MOST_DAMAGE, 0, 99, NEAR, FAR, 4F, 6F));
        assertFalse(NpcRetargeting.turns(Retarget.MOST_DAMAGE, 0, 99, FAR, NEAR, 6F, 6F));
        assertFalse(NpcRetargeting.turns(Retarget.MOST_DAMAGE, 0, 99, FAR, NEAR, 8F, 6F));
    }

    @Test
    void thePolicyAndItsChanceAreSavedByName()
    {
        NpcTuning tuning = new NpcTuning();
        tuning.set(Value.RETARGET, Retarget.CHANCE.ordinal());
        tuning.set(Value.RETARGET_CHANCE, 150);
        CompoundTag root = new CompoundTag();
        tuning.save(root);
        NpcTuning loaded = new NpcTuning();
        loaded.load(root);
        assertEquals(Retarget.CHANCE, loaded.retarget());
        assertEquals(100, loaded.get(Value.RETARGET_CHANCE));
        assertEquals(Retarget.CHANCE.ordinal(), root.getCompound(NpcTuning.NBT_KEY).getInt("RETARGET"));
    }
}
