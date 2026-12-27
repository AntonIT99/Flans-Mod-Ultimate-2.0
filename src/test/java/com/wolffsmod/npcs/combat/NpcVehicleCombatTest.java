package com.wolffsmod.npcs.combat;

import com.flansmodultimate.api.driveables.IDriveableType;
import com.flansmodultimate.api.driveables.ISeat;
import com.flansmodultimate.api.entity.FlansEntityTypes;
import com.flansmodultimate.api.equipment.FlansEquipment;
import com.flansmodultimate.api.parts.IFlanPartTarget;
import com.flansmodultimate.api.parts.IPartBody;
import com.flansmodultimate.api.parts.PartArmor;
import com.flansmodultimate.api.parts.PartState;
import com.flansmodultimate.api.projectiles.AmmunitionArmor;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.wolffsmod.npcs.crew.NpcCrew;
import com.wolffsmod.npcs.sim.NpcCombatants;
import com.wolffsmod.npcs.sim.NpcSight;
import com.wolffsmod.npcs.sim.NpcVehicleState;
import com.wolffsmod.npcs.tactics.NpcTacticState;
import com.wolffsmod.npcs.tactics.NpcVehicleThreats;
import com.wolffsmod.npcs.tactics.NpcWeaponRange;
import noppes.npcs.ai.selector.NPCAttackSelector;
import noppes.npcs.entity.EntityNPCInterface;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NpcVehicleCombatTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @AfterEach
    void forgetLevels()
    {
        NpcCombatants.clear();
    }

    @Test
    void shieldedNpcCrewUseTheirVehicleArmorForIndependentGunFire()
    {
        EntityNPCInterface attacker = mock(EntityNPCInterface.class);
        EntityNPCInterface tank = mock(EntityNPCInterface.class);
        LivingEntity crew = mock(LivingEntity.class);
        var mg = Optional.of(new AmmunitionArmor(0D, false, 12.8D));
        try (var equipment = mockStatic(NpcEquipment.class); var threats = mockStatic(NpcVehicleThreats.class); var crews = mockStatic(NpcCrew.class); var types = mockStatic(FlansEntityTypes.class))
        {
            equipment.when(() -> NpcEquipment.enabled(attacker, NpcWeaponOptions.Feature.ADAPTIVE_VEHICLE_COMBAT)).thenReturn(true);
            crews.when(() -> NpcCrew.shieldingVehicle(crew)).thenReturn(Optional.of(tank));
            threats.when(() -> NpcVehicleThreats.groundVehicle(tank)).thenReturn(true);
            threats.when(() -> NpcVehicleThreats.platform(tank)).thenReturn(tank);
            threats.when(() -> NpcVehicleThreats.protection(eq(tank), any(Vec3.class), anyString())).thenReturn(Optional.of(new PartArmor(100F, 100F)));
            assertFalse(NpcVehicleCombat.mayFire(attacker, crew, Vec3.ZERO, mg, false), "an independent gun cannot bypass armour by choosing the protected crew");
            types.verifyNoInteractions();
            crews.when(() -> NpcCrew.shieldingVehicle(crew)).thenReturn(Optional.empty());
            assertTrue(NpcVehicleCombat.mayFire(attacker, crew, Vec3.ZERO, mg, false), "exposed crew remain eligible");
        }
    }

    @Test
    void casemateHullArmorStillStopsMgsWithoutInventingProtectionForAnUnknownTurret()
    {
        EntityNPCInterface attacker = mock(EntityNPCInterface.class);
        LivingEntity casemate = mock(LivingEntity.class, withSettings().extraInterfaces(IFlanPartTarget.class));
        when(casemate.position()).thenReturn(Vec3.ZERO);
        IPartBody body = mock(IPartBody.class);
        when(((IFlanPartTarget) casemate).flansmodultimatePartBody()).thenReturn(Optional.of(body));
        var mg = Optional.of(new AmmunitionArmor(0D, false, 12.8D));
        try (var equipment = mockStatic(NpcEquipment.class); var threats = mockStatic(NpcVehicleThreats.class); var types = mockStatic(FlansEntityTypes.class))
        {
            equipment.when(() -> NpcEquipment.enabled(attacker, NpcWeaponOptions.Feature.ADAPTIVE_VEHICLE_COMBAT)).thenReturn(true);
            threats.when(() -> NpcVehicleThreats.groundVehicle(casemate)).thenReturn(true);
            threats.when(() -> NpcVehicleThreats.platform(casemate)).thenReturn(casemate);
            threats.when(() -> NpcVehicleThreats.protection(casemate, Vec3.ZERO, "core")).thenReturn(Optional.of(new PartArmor(45F, 45F)));
            assertFalse(NpcVehicleCombat.mayFire(attacker, casemate, Vec3.ZERO, mg, false), "a turretless SU-85 offers only its known armoured hull");
            when(body.getPart("turret")).thenReturn(Optional.of(mock(PartState.class)));
            assertTrue(NpcVehicleCombat.mayFire(attacker, casemate, Vec3.ZERO, mg, false), "an existing turret with unknown protection remains eligible");
        }
    }

    @Test
    void realCasemateVehiclesUseTheKnownPlateAlongTheAimedRay()
    {
        EntityNPCInterface attacker = mock(EntityNPCInterface.class);
        LivingEntity casemate = mock(LivingEntity.class);
        var mg = Optional.of(new AmmunitionArmor(0D, false, 12.8D));
        try (var equipment = mockStatic(NpcEquipment.class);
            var threats = mockStatic(NpcVehicleThreats.class);
            var types = mockStatic(FlansEntityTypes.class);
            var states = mockStatic(NpcVehicleState.class))
        {
            equipment.when(() -> NpcEquipment.enabled(attacker, NpcWeaponOptions.Feature.ADAPTIVE_VEHICLE_COMBAT)).thenReturn(true);
            threats.when(() -> NpcVehicleThreats.groundVehicle(casemate)).thenReturn(true);
            threats.when(() -> NpcVehicleThreats.platform(casemate)).thenReturn(casemate);
            threats.when(() -> NpcVehicleThreats.protection(casemate, Vec3.ZERO, "core")).thenReturn(Optional.of(new PartArmor(45F, 45F)));
            states.when(() -> NpcVehicleState.aimPoint(casemate)).thenReturn(Vec3.ZERO);
            types.when(() -> FlansEntityTypes.getArmorAlongRay(casemate, Vec3.ZERO, Vec3.ZERO)).thenReturn(Optional.of(new PartArmor(45F, 45F)));
            assertFalse(NpcVehicleCombat.mayFire(attacker, casemate, Vec3.ZERO, mg, false));
            types.when(() -> FlansEntityTypes.getArmorAlongRay(casemate, Vec3.ZERO, Vec3.ZERO)).thenReturn(Optional.empty());
            assertTrue(NpcVehicleCombat.mayFire(attacker, casemate, Vec3.ZERO, mg, false), "an unknown ray must not fabricate protection");
        }
    }

    @Test
    void aRealVehiclesRiderIsProtectedOnlyWhenAKnownPlateActuallyBlocksTheShot()
    {
        EntityNPCInterface npc = mock(EntityNPCInterface.class);
        LivingEntity rider = mock(LivingEntity.class);
        Entity vehicle = mock(Entity.class);
        Vec3 origin = new Vec3(0D, 1D, -10D);
        Vec3 aim = new Vec3(0D, 1D, 0D);
        AABB riderBox = new AABB(-0.3D, 0D, -0.3D, 0.3D, 1.8D, 0.3D);
        Vec3 contact = riderBox.clip(origin, aim).orElseThrow();
        when(rider.getBoundingBox()).thenReturn(riderBox);
        var round = Optional.of(new AmmunitionArmor(20D, false, 12D));
        try (var equipment = mockStatic(NpcEquipment.class);
            var threats = mockStatic(NpcVehicleThreats.class);
            var states = mockStatic(NpcVehicleState.class);
            var types = mockStatic(FlansEntityTypes.class))
        {
            equipment.when(() -> NpcEquipment.enabled(npc, NpcWeaponOptions.Feature.ADAPTIVE_VEHICLE_COMBAT)).thenReturn(true);
            threats.when(() -> NpcVehicleThreats.groundVehicle(rider)).thenReturn(true);
            threats.when(() -> NpcVehicleThreats.platform(rider)).thenReturn(vehicle);
            states.when(() -> NpcVehicleState.aimPoint(rider)).thenReturn(aim);
            types.when(() -> FlansEntityTypes.getArmorAlongRay(vehicle, origin, contact)).thenReturn(Optional.of(new PartArmor(80F, 80F)));
            assertFalse(NpcVehicleCombat.mayFire(npc, rider, origin, round, false));
            types.when(() -> FlansEntityTypes.getArmorAlongRay(vehicle, origin, contact)).thenReturn(Optional.empty());
            assertTrue(NpcVehicleCombat.mayFire(npc, rider, origin, round, false), "exposed riders and unknown plates remain eligible");
            types.when(() -> FlansEntityTypes.getArmorAlongRay(vehicle, origin, contact)).thenReturn(Optional.of(new PartArmor(10F, 10F)));
            assertTrue(NpcVehicleCombat.mayFire(npc, rider, origin, round, false));
        }
    }

    @Test
    void independentMgChoosesInfantryWhileTheMainTargetStaysArmored()
    {
        EntityNPCInterface npc = mock(EntityNPCInterface.class, withSettings().extraInterfaces(NpcTacticState.Holder.class));
        ServerLevel level = mock(ServerLevel.class);
        LivingEntity tank = mock(LivingEntity.class);
        LivingEntity infantry = mock(LivingEntity.class);
        LivingEntity farther = mock(LivingEntity.class);
        ISeat seat = mock(ISeat.class);
        when(npc.level()).thenReturn(level);
        when(npc.getTarget()).thenReturn(tank);
        when(npc.getBoundingBox()).thenReturn(new AABB(-1D, 0D, -1D, 1D, 2D, 1D));
        when(((NpcTacticState.Holder) npc).wolffsmodnpcsTacticState()).thenReturn(new NpcTacticState());
        when(level.getGameTime()).thenReturn(100L);
        when(tank.isAlive()).thenReturn(true);
        when(infantry.isAlive()).thenReturn(true);
        when(infantry.getRootVehicle()).thenReturn(infantry);
        when(farther.isAlive()).thenReturn(true);
        when(farther.getRootVehicle()).thenReturn(farther);
        when(npc.distanceToSqr(infantry)).thenReturn(100D);
        when(npc.distanceToSqr(farther)).thenReturn(400D);
        when(seat.getGunArmor()).thenReturn(Optional.of(new AmmunitionArmor(20D, false, 12D)));
        when(level.getAllEntities()).thenReturn(List.of(farther, infantry));
        try (var equipment = mockStatic(NpcEquipment.class);
            var threats = mockStatic(NpcVehicleThreats.class);
            var sight = mockStatic(NpcSight.class);
            var vehicles = mockStatic(NpcVehicleState.class);
            var enemies = mockConstruction(NPCAttackSelector.class, (selector, context) -> when(selector.isEntityApplicable(any())).thenReturn(true)))
        {
            equipment.when(() -> NpcEquipment.enabled(npc, NpcWeaponOptions.Feature.ADAPTIVE_VEHICLE_COMBAT)).thenReturn(true);
            threats.when(() -> NpcVehicleThreats.groundVehicle(tank)).thenReturn(true);
            threats.when(() -> NpcVehicleThreats.platform(tank)).thenReturn(tank);
            threats.when(() -> NpcVehicleThreats.protection(eq(tank), any(Vec3.class), anyString())).thenReturn(Optional.of(new PartArmor(80F, 80F)));
            vehicles.when(() -> NpcVehicleState.aimPoint(infantry)).thenReturn(new Vec3(10D, 1D, 0D));
            sight.when(() -> NpcSight.clear(eq(level), any(Vec3.class), any(Vec3.class), eq(0), eq(npc))).thenReturn(true);
            assertFalse(NpcVehicleCombat.mayFire(npc, tank, Vec3.ZERO, seat.getGunArmor(), false));
            assertSame(infantry, NpcVehicleCombat.gunnerTarget(npc, seat, Vec3.ZERO, tank, 64D));
            assertSame(tank, npc.getTarget());
            // The independent target is reused between searches, and never replaces the cannon's target.
            assertSame(infantry, NpcVehicleCombat.gunnerTarget(npc, seat, Vec3.ZERO, tank, 64D));
            verify(npc, never()).setTarget(any());
            // The nearest enemy that passes ends the search, before anything is traced to those behind it.
            verify(enemies.constructed().get(0), never()).isEntityApplicable(farther);
            // Unknown ammunition and armour, cannon shells and explosives retain their normal firing path.
            assertTrue(NpcVehicleCombat.mayFire(npc, tank, Vec3.ZERO, Optional.empty(), false));
            assertTrue(NpcVehicleCombat.mayFire(npc, tank, Vec3.ZERO, Optional.of(new AmmunitionArmor(20D, false, 2000D)), false));
            assertTrue(NpcVehicleCombat.mayFire(npc, tank, Vec3.ZERO, seat.getGunArmor(), true));
            threats.when(() -> NpcVehicleThreats.protection(tank, Vec3.ZERO, "turret")).thenReturn(Optional.empty());
            assertTrue(NpcVehicleCombat.mayFire(npc, tank, Vec3.ZERO, seat.getGunArmor(), false));
            assertEquals(1, enemies.constructed().size());
        }
    }

    @Test
    void groundVehiclesTakeOnWhatCanHarmThemAndWhatTheyCanHurtFirst()
    {
        EntityNPCInterface npc = mock(EntityNPCInterface.class, withSettings().extraInterfaces(NpcTacticState.Holder.class));
        NpcTacticState state = mock(NpcTacticState.class);
        when(((NpcTacticState.Holder) npc).wolffsmodnpcsTacticState()).thenReturn(state);
        ServerLevel level = mock(ServerLevel.class);
        when(npc.level()).thenReturn(level);
        when(npc.position()).thenReturn(Vec3.ZERO);
        IDriveableType gunTank = mock(IDriveableType.class);
        IDriveableType machineGunCar = mock(IDriveableType.class);
        LivingEntity tank = enemy();
        LivingEntity heavyTank = enemy();
        LivingEntity car = enemy();
        LivingEntity rifleman = enemy();
        LivingEntity archer = enemy();
        LivingEntity rocketeer = enemy();
        ItemStack rifle = mock(ItemStack.class);
        ItemStack launcher = mock(ItemStack.class);
        when(rifleman.getMainHandItem()).thenReturn(rifle);
        when(rocketeer.getMainHandItem()).thenReturn(launcher);
        LivingEntity reloading = enemy();
        ItemStack emptyLauncher = mock(ItemStack.class);
        ItemStack rocket = mock(ItemStack.class);
        when(reloading.getMainHandItem()).thenReturn(emptyLauncher);
        try (var threats = mockStatic(NpcVehicleThreats.class);
            var armaments = mockStatic(NpcVehicleArmament.class);
            var equipment = mockStatic(FlansEquipment.class);
            var options = mockStatic(NpcEquipment.class);
            var ranges = mockStatic(NpcWeaponRange.class);
            var air = mockStatic(NpcAirCombat.class))
        {
            armaments.when(() -> NpcVehicleArmament.of(gunTank, 0L)).thenReturn(new NpcVehicleArmament(true, false, 90D, 0D));
            armaments.when(() -> NpcVehicleArmament.of(machineGunCar, 0L)).thenReturn(new NpcVehicleArmament(true, false, 12D, 0D));
            threats.when(() -> NpcVehicleThreats.platform(any())).thenAnswer(call -> call.getArgument(0));
            threats.when(() -> NpcVehicleThreats.weaponPlatform(any())).thenReturn(Optional.empty());
            threats.when(() -> NpcVehicleThreats.protection(any(), any(Vec3.class))).thenReturn(Optional.of(new PartArmor(60F, 60F)));
            threats.when(() -> NpcVehicleThreats.protection(heavyTank, Vec3.ZERO)).thenReturn(Optional.of(new PartArmor(150F, 150F)));
            for (LivingEntity vehicle : List.of(npc, tank, heavyTank, car))
            {
                threats.when(() -> NpcVehicleThreats.groundVehicle(vehicle)).thenReturn(true);
                threats.when(() -> NpcVehicleThreats.weaponPlatform(vehicle)).thenReturn(Optional.of(vehicle == car ? machineGunCar : gunTank));
            }
            equipment.when(() -> FlansEquipment.getArmorPenetration(rifle, ItemStack.EMPTY)).thenReturn(OptionalDouble.of(10D));
            equipment.when(() -> FlansEquipment.getArmorPenetration(launcher, ItemStack.EMPTY)).thenReturn(OptionalDouble.of(200D));
            equipment.when(() -> FlansEquipment.getArmorPenetration(emptyLauncher, ItemStack.EMPTY)).thenReturn(OptionalDouble.of(0D));
            equipment.when(() -> FlansEquipment.createDefaultAmmunition(emptyLauncher)).thenReturn(Optional.of(rocket));
            equipment.when(() -> FlansEquipment.getArmorPenetration(emptyLauncher, rocket)).thenReturn(OptionalDouble.of(200D));

            assertEquals(NpcVehicleCombat.DANGEROUS, NpcVehicleCombat.targetRank(npc, tank));
            assertEquals(NpcVehicleCombat.DANGEROUS, NpcVehicleCombat.targetRank(npc, rocketeer));
            assertEquals(NpcVehicleCombat.DANGEROUS, NpcVehicleCombat.targetRank(npc, reloading), "a launcher between two rockets is as dangerous");
            assertEquals(NpcVehicleCombat.DANGEROUS_ARMORED, NpcVehicleCombat.targetRank(npc, heavyTank), "its armour stops our shells");
            assertEquals(NpcVehicleCombat.OTHER, NpcVehicleCombat.targetRank(npc, car));
            assertEquals(NpcVehicleCombat.OTHER, NpcVehicleCombat.targetRank(npc, rifleman));

            when(state.threatenedBy(any(), anyLong())).thenReturn(true);
            assertEquals(NpcVehicleCombat.DANGEROUS_ATTACKER, NpcVehicleCombat.targetRank(npc, heavyTank));
            assertEquals(NpcVehicleCombat.HARMLESS_ATTACKER, NpcVehicleCombat.targetRank(npc, rifleman), "rifle fire does not turn the gun away from a tank");
            assertEquals(NpcVehicleCombat.HARMLESS_ATTACKER, NpcVehicleCombat.targetRank(npc, car));
            assertEquals(NpcVehicleCombat.DANGEROUS_ATTACKER, NpcVehicleCombat.targetRank(npc, archer), "an unknown weapon is not taken for harmless");

            options.when(() -> NpcEquipment.enabled(npc, NpcWeaponOptions.Feature.ADAPTIVE_VEHICLE_COMBAT)).thenReturn(true);
            when(npc.isInRange(any(), anyDouble())).thenReturn(true);
            assertTrue(NpcVehicleCombat.holdsTarget(npc, tank, rifleman));
            assertTrue(NpcVehicleCombat.holdsTarget(npc, reloading, rifleman), "a launcher is held while it reloads");
            assertTrue(NpcVehicleCombat.holdsTarget(npc, heavyTank, car), "a dangerous target is held even while its armour stops our shells");
            assertFalse(NpcVehicleCombat.holdsTarget(npc, tank, rocketeer), "a rocket may turn it");
            assertFalse(NpcVehicleCombat.holdsTarget(npc, tank, archer), "so may a weapon nothing is known of");
            assertFalse(NpcVehicleCombat.holdsTarget(npc, car, rifleman), "a harmless target is not worth holding");
            when(npc.isInRange(any(), anyDouble())).thenReturn(false);
            assertFalse(NpcVehicleCombat.holdsTarget(npc, tank, rifleman), "a target out of firing range is not held");
            when(npc.isInRange(any(), anyDouble())).thenReturn(true);
            options.when(() -> NpcEquipment.enabled(npc, NpcWeaponOptions.Feature.ADAPTIVE_VEHICLE_COMBAT)).thenReturn(false);
            assertFalse(NpcVehicleCombat.holdsTarget(npc, tank, rifleman), "the switch turns it off");
            options.when(() -> NpcEquipment.enabled(npc, NpcWeaponOptions.Feature.ADAPTIVE_VEHICLE_COMBAT)).thenReturn(true);

            threats.when(() -> NpcVehicleThreats.protection(npc, Vec3.ZERO)).thenReturn(Optional.empty());
            assertEquals(NpcVehicleCombat.DANGEROUS_ATTACKER, NpcVehicleCombat.targetRank(npc, rifleman), "our own armour is unknown");
            assertFalse(NpcVehicleCombat.holdsTarget(npc, tank, rifleman), "our own armour is unknown");
        }
    }

    private static LivingEntity enemy()
    {
        LivingEntity enemy = mock(LivingEntity.class);
        when(enemy.getMainHandItem()).thenReturn(ItemStack.EMPTY);
        when(enemy.position()).thenReturn(Vec3.ZERO);
        return enemy;
    }
}
