package com.wolffsmod.npcs.combat;

import com.flansmodultimate.api.projectiles.FlansProjectiles;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.wolffsmod.npcs.sim.NpcTuning;
import com.wolffsmod.npcs.tactics.NpcCombatAdvance;
import com.wolffsmod.npcs.tactics.NpcCombatIntent;
import com.wolffsmod.npcs.tactics.NpcCombatMovement;
import com.wolffsmod.npcs.teams.NpcDuties;
import com.wolffsmod.npcs.teams.NpcSuppression;
import com.wolffsmod.npcs.teams.TeamsBots;
import noppes.npcs.entity.EntityNPCInterface;
import noppes.npcs.entity.data.DataMelee;
import noppes.npcs.entity.data.DataStats;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.control.LookControl;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.sensing.Sensing;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NpcMeleeOnlyTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void onlyASoldierWithNothingToShootCountsAsMeleeOnly()
    {
        EntityNPCInterface npc = mock(EntityNPCInterface.class);
        ItemStack staff = mock(ItemStack.class);
        ItemStack grenade = mock(ItemStack.class);
        ItemStack blaster = mock(ItemStack.class);
        try (var equipment = mockStatic(NpcEquipment.class);
            var ammunition = mockStatic(NpcAmmunition.class);
            var projectiles = mockStatic(FlansProjectiles.class))
        {
            equipment.when(() -> NpcEquipment.weaponAuthority(npc)).thenReturn(true);
            equipment.when(() -> NpcEquipment.meleeWeapon(npc)).thenReturn(staff);
            equipment.when(() -> NpcEquipment.meleeWeapon(staff)).thenReturn(true);
            equipment.when(() -> NpcEquipment.ranged(grenade)).thenReturn(true);
            equipment.when(() -> NpcEquipment.ranged(blaster)).thenReturn(true);
            projectiles.when(() -> FlansProjectiles.isGrenade(grenade)).thenReturn(true);
            ammunition.when(() -> NpcAmmunition.supplies(npc)).thenReturn(List.of(staff, grenade));
            assertTrue(NpcMeleeRoleGoal.meleeOnly(npc), "grenades do not make a rifleman");
            ammunition.when(() -> NpcAmmunition.supplies(npc)).thenReturn(List.of(staff, blaster));
            assertFalse(NpcMeleeRoleGoal.meleeOnly(npc), "with a blaster it can fight from cover");
            ammunition.when(() -> NpcAmmunition.supplies(npc)).thenReturn(List.of(staff));
            equipment.when(() -> NpcEquipment.weaponAuthority(npc)).thenReturn(false);
            assertFalse(NpcMeleeRoleGoal.meleeOnly(npc), "an NPC that ignores its items keeps its own behaviour");
        }
    }

    @Test
    void theAreaOfASquadTaskDoesNotStopTheChargeButAnOrderDoes()
    {
        EntityNPCInterface npc = mock(EntityNPCInterface.class);
        LivingEntity target = mock(LivingEntity.class);
        PathNavigation navigation = mock(PathNavigation.class);
        Sensing sensing = mock(Sensing.class);
        Level level = mock(Level.class);
        when(npc.getTarget()).thenReturn(target);
        when(npc.getNavigation()).thenReturn(navigation);
        when(npc.getSensing()).thenReturn(sensing);
        when(sensing.hasLineOfSight(target)).thenReturn(true);
        LookControl look = mock(LookControl.class);
        when(npc.getLookControl()).thenReturn(look);
        when(npc.level()).thenReturn(level);
        when(npc.position()).thenReturn(Vec3.ZERO);
        when(target.position()).thenReturn(new Vec3(30D, 0D, 0D));
        npc.stats = mock(DataStats.class);
        npc.stats.melee = mock(DataMelee.class);
        try (var equipment = mockStatic(NpcEquipment.class);
            var movement = mockStatic(NpcCombatMovement.class);
            var suppression = mockStatic(NpcSuppression.class);
            var orders = mockStatic(NpcCombatAdvance.class);
            var squads = mockStatic(TeamsBots.class);
            var tunings = mockStatic(NpcTuning.class);
            var duties = mockStatic(NpcDuties.class);
            var ammunition = mockStatic(NpcAmmunition.class))
        {
            ItemStack staff = mock(ItemStack.class);
            NpcTuning tuning = mock(NpcTuning.class);
            when(npc.getItemInHand(InteractionHand.MAIN_HAND)).thenReturn(staff);
            equipment.when(() -> NpcEquipment.meleeHand(npc)).thenReturn(InteractionHand.MAIN_HAND);
            when(tuning.tactic()).thenReturn(NpcTuning.Tactic.CUSTOM_NPCS);
            tunings.when(() -> NpcTuning.of(npc)).thenReturn(tuning);
            equipment.when(() -> NpcEquipment.weaponAuthority(npc)).thenReturn(true);
            equipment.when(() -> NpcEquipment.meleeWeapon(npc)).thenReturn(staff);
            equipment.when(() -> NpcEquipment.meleeWeapon(staff)).thenReturn(true);
            orders.when(() -> NpcCombatAdvance.assigned(npc)).thenReturn(new NpcCombatIntent(Vec3.ZERO, 8D));
            NpcMeleeRoleGoal goal = new NpcMeleeRoleGoal(npc);
            goal.tick();
            verify(navigation, never()).moveTo(target, 1.3D);
            squads.when(() -> TeamsBots.inAutonomousSquad(npc)).thenReturn(true);
            when(level.getGameTime()).thenReturn(20L);
            goal.tick();
            verify(navigation).moveTo(target, 1.3D);
            when(tuning.tactic()).thenReturn(NpcTuning.Tactic.HOLD);
            assertFalse(NpcMeleeRoleGoal.charges(npc), "a soldier told to hold does");
            when(tuning.tactic()).thenReturn(NpcTuning.Tactic.CUSTOM_NPCS);
            duties.when(() -> NpcDuties.retreating(npc)).thenReturn(true);
            assertFalse(NpcMeleeRoleGoal.charges(npc), "one badly hurt falls back");
        }
    }
}
