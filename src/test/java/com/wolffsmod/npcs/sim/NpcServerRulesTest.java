package com.wolffsmod.npcs.sim;

import com.wolffsmod.npcs.combat.AttackWarnings;
import com.wolffsmod.npcs.diag.NpcServerSettings;
import com.wolffsmod.npcs.diag.NpcServerSettings.AmmoPolicy;
import com.wolffsmod.npcs.tactics.AirTargets;
import com.wolffsmod.npcs.tactics.AirTargets.Choice;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NpcServerRulesTest
{
    @Test
    void theServersAmmunitionRuleOutranksTheNpcsSwitchUnlessItLeavesItToEachNpc()
    {
        assertTrue(NpcServerRules.consumesAmmo(AmmoPolicy.PER_NPC, true));
        assertFalse(NpcServerRules.consumesAmmo(AmmoPolicy.PER_NPC, false));
        assertFalse(NpcServerRules.consumesAmmo(AmmoPolicy.NEVER, true));
        assertTrue(NpcServerRules.consumesAmmo(AmmoPolicy.ALWAYS, false));
        // Off the server thread there is no rule to apply.
        assertTrue(NpcServerRules.consumesAmmo((AmmoPolicy) null, true));
    }

    @Test
    void aRoundsRuleOnAircraftOutranksTheNpcsChoiceAndThatTheServers()
    {
        assertEquals(AirTargets.NEVER, NpcServerRules.airTargets(Choice.NEVER, Choice.ALWAYS, AirTargets.MISSILES_ONLY));
        assertEquals(AirTargets.ALWAYS, NpcServerRules.airTargets(Choice.ALWAYS, Choice.NEVER, AirTargets.NEVER));
        assertEquals(AirTargets.MISSILES_ONLY, NpcServerRules.airTargets(Choice.INHERIT, Choice.MISSILES_ONLY, AirTargets.NEVER));
        assertEquals(AirTargets.NEVER, NpcServerRules.airTargets(Choice.INHERIT, Choice.INHERIT, AirTargets.NEVER));
    }

    @Test
    void soldiersFireAtAircraftUnlessSomeoneChangesIt()
    {
        assertEquals(AirTargets.ALWAYS.ordinal(), NpcServerSettings.Setting.AIR_TARGETS.getFallback());
        assertEquals(Choice.INHERIT, new NpcTuning().airTargets());
    }

    @Test
    void npcEquipmentDoesNotWearOutUnlessAnOperatorTurnsItOn()
    {
        assertEquals(0, NpcServerSettings.Setting.ARMOR_DURABILITY.getFallback());
        assertEquals(0, NpcServerSettings.Setting.MELEE_DURABILITY.getFallback());
    }

    @Test
    void onlyThrownGrenadesAreAnnouncedUnlessAnOperatorChangesIt()
    {
        assertEquals(AttackWarnings.Mode.GRENADES.ordinal(), NpcServerSettings.Setting.ATTACK_WARNINGS.getFallback());
    }

    @Test
    void cinematicModeLeavesPlayersHalfAHeartAndIsOffUnlessAnOperatorTurnsItOn()
    {
        assertEquals(0, NpcServerSettings.Setting.CINEMATIC.getFallback());
        assertEquals(4F, NpcServerRules.spared(20F, 4F), 1.0E-6F);
        assertEquals(5F, NpcServerRules.spared(6F, 50F), 1.0E-6F);
        assertEquals(0F, NpcServerRules.spared(0.5F, 3F), 1.0E-6F);
    }
}
