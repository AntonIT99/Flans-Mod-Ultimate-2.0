package com.wolffsmod.npcs.tactics;

import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.wolffsmod.npcs.combat.NpcEquipment;
import com.wolffsmod.npcs.combat.NpcVehicleCombat;
import com.wolffsmod.npcs.combat.NpcWeaponSettings;
import com.wolffsmod.npcs.sim.NpcTuning;
import com.wolffsmod.npcs.sim.NpcTuning.Retarget;
import com.wolffsmod.npcs.sim.NpcTuning.Value;
import com.wolffsmod.npcs.teams.FriendlyFire;
import noppes.npcs.entity.EntityNPCInterface;
import noppes.npcs.entity.data.DataStats;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NpcRetargetingTest
{
    private static final double FAR = 400D;
    private static final double NEAR = 25D;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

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
    void aVehicleHoldsItsTargetAgainstAHarmlessHitUnlessThatDidMoreDamage()
    {
        EntityNPCInterface npc = mock(EntityNPCInterface.class);
        npc.stats = mock(DataStats.class, withSettings().extraInterfaces(NpcWeaponSettings.class));
        NpcTuning tuning = new NpcTuning();
        when(((NpcWeaponSettings) npc.stats).wolffsmodnpcsTuning()).thenReturn(tuning);
        when(npc.getRandom()).thenReturn(RandomSource.create(0L));
        when(npc.isAttacking()).thenReturn(true);
        LivingEntity target = mock(LivingEntity.class);
        LivingEntity attacker = mock(LivingEntity.class);
        when(target.isAlive()).thenReturn(true);
        when(attacker.isAlive()).thenReturn(true);
        when(npc.getTarget()).thenReturn(target);
        when(npc.distanceToSqr(target)).thenReturn(FAR);
        when(npc.distanceToSqr(attacker)).thenReturn(NEAR);
        try (var combat = mockStatic(NpcVehicleCombat.class); var friends = mockStatic(FriendlyFire.class))
        {
            tuning.set(Value.RETARGET, Retarget.CHANCE.ordinal());
            tuning.set(Value.RETARGET_CHANCE, 100);
            combat.when(() -> NpcVehicleCombat.holdsTarget(npc, target, attacker)).thenReturn(true);
            assertTrue(NpcRetargeting.holds(npc, attacker));
            assertFalse(NpcRetargeting.holds(npc, target), "its own target is nobody to hold against");
            NpcRetargeting.hit(npc, attacker, Map.of(attacker, 6F));
            verify(npc, never()).setTarget(any());

            tuning.set(Value.RETARGET, Retarget.MOST_DAMAGE.ordinal());
            NpcRetargeting.hit(npc, attacker, Map.of(attacker, 6F));
            verify(npc).setTarget(attacker);

            tuning.set(Value.RETARGET, Retarget.CHANCE.ordinal());
            combat.when(() -> NpcVehicleCombat.holdsTarget(npc, target, attacker)).thenReturn(false);
            NpcRetargeting.hit(npc, attacker, Map.of());
            verify(npc, times(2)).setTarget(attacker);

            when(target.isAlive()).thenReturn(false);
            combat.when(() -> NpcVehicleCombat.holdsTarget(npc, target, attacker)).thenReturn(true);
            assertFalse(NpcRetargeting.holds(npc, attacker), "a fallen target frees it");
        }
    }

    @ParameterizedTest
    @EnumSource(Retarget.class)
    void anNpcInAFightLeavesItsLastAttackerToItsPolicy(Retarget policy)
    {
        EntityNPCInterface npc = mock(EntityNPCInterface.class);
        npc.stats = mock(DataStats.class, withSettings().extraInterfaces(NpcWeaponSettings.class));
        NpcTuning tuning = new NpcTuning();
        tuning.set(Value.RETARGET, policy.ordinal());
        when(((NpcWeaponSettings) npc.stats).wolffsmodnpcsTuning()).thenReturn(tuning);
        when(npc.isAttacking()).thenReturn(true);
        LivingEntity target = mock(LivingEntity.class);
        LivingEntity attacker = mock(LivingEntity.class);
        when(target.isAlive()).thenReturn(true);
        when(npc.getTarget()).thenReturn(target);
        try (var combat = mockStatic(NpcVehicleCombat.class); var equipment = mockStatic(NpcEquipment.class))
        {
            equipment.when(() -> NpcEquipment.modFeatures(npc)).thenReturn(true);
            assertTrue(NpcRetargeting.ignoresLastAttacker(npc, attacker));
            assertFalse(NpcRetargeting.ignoresLastAttacker(npc, target), "its own target may hit it");

            equipment.when(() -> NpcEquipment.modFeatures(npc)).thenReturn(false);
            assertEquals(policy != Retarget.NEAREST, NpcRetargeting.ignoresLastAttacker(npc, attacker), "Custom NPCs alone turns on it by default");
            equipment.when(() -> NpcEquipment.modFeatures(npc)).thenReturn(true);

            when(npc.isAttacking()).thenReturn(false);
            assertFalse(NpcRetargeting.ignoresLastAttacker(npc, attacker), "an NPC at peace defends itself");
            combat.when(() -> NpcVehicleCombat.holdsTarget(npc, target, attacker)).thenReturn(true);
            assertTrue(NpcRetargeting.ignoresLastAttacker(npc, attacker), "a vehicle holds its target before the fight counts as begun");
            combat.when(() -> NpcVehicleCombat.holdsTarget(npc, target, attacker)).thenReturn(false);

            when(npc.isAttacking()).thenReturn(true);
            when(target.isAlive()).thenReturn(false);
            assertFalse(NpcRetargeting.ignoresLastAttacker(npc, attacker), "a fallen target frees it");
            when(npc.getTarget()).thenReturn(null);
            assertFalse(NpcRetargeting.ignoresLastAttacker(npc, attacker), "without a target it takes on whoever hit it");
        }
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
