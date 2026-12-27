package com.wolffsmod.npcs.gametest;

import com.flansmodultimate.api.equipment.FlansEquipment;
import com.flansmodultimate.common.FlanDamageSources;
import com.flansmodultimate.common.types.InfoType;
import com.wolffsmod.npcs.combat.NpcWeaponOptions.Feature;
import com.wolffsmod.npcs.combat.NpcWeaponSettings;
import com.wolffsmod.npcs.model.FlanModelEntities;
import com.wolffsmod.npcs.model.FlanModelEntityType;
import com.wolffsmod.npcs.sim.NpcTuning;
import com.wolffsmod.npcs.sim.NpcVehicleState;
import com.wolffsmod.npcs.tactics.*;
import com.wolffsmod.npcs.teams.NpcDuties;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import noppes.npcs.CustomEntities;
import noppes.npcs.CustomNpcs;
import noppes.npcs.ai.selector.NPCAttackSelector;
import noppes.npcs.controllers.FactionController;
import noppes.npcs.entity.EntityCustomNpc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.io.File;

/** Runs against the real Custom NPCs lifecycle and entities, without any client classes. */
@SuppressWarnings("java:S2187") // Minecraft discovers @GameTest methods; these are not JUnit tests.
@GameTestHolder("flansmodultimate")
@PrefixGameTestTemplate(false)
public class NpcServerGameTests
{
    @GameTest(template = "npc_empty", batch = "npc_safety_retreat")
    public static void ordinaryNpcRetreatsDuringCombatWithoutForgettingItsEnemy(GameTestHelper helper)
    {
        var npc = helper.spawn(CustomEntities.entityCustomNpc, 1, 1, 1);
        var enemy = helper.spawn(CustomEntities.entityCustomNpc, 2, 1, 1);
        enemy.setNoAi(true);
        npc.ais.onAttack = 0;
        npc.ais.returnToStart = false;
        npc.ais.setStartPos(npc.blockPosition().offset(-8, 0, 0));
        npc.setTarget(enemy);
        npc.setHealth(npc.getMaxHealth() * 0.1F);
        npc.tickCount = Math.floorMod(-npc.getId(), 20);
        NpcDuties.tick(npc);
        helper.assertTrue(NpcDuties.retreating(npc), "A normal NPC must enter health-based retreat without a Teams battle");
        NpcSafetyGoal goal = new NpcSafetyGoal(npc);
        helper.assertTrue(goal.canUse(), "Safety must interrupt combat while an enemy remains targeted");
        goal.start();
        goal.tick();
        helper.assertTrue(NpcTacticState.of(npc).getSafety().getAction() == NpcSafetyState.Action.RETREAT, "Retreat movement must own navigation");
        helper.assertTrue(npc.getTarget() == enemy, "Withdrawing must preserve the remembered firing target");
        helper.succeed();
    }

    @GameTest(template = "npc_empty", batch = "npc_safety_cover")
    public static void ordinaryNpcTakesCoverFromASecondAttacker(GameTestHelper helper)
    {
        for (int x = -4; x <= 10; x++)
            for (int z = -4; z <= 6; z++)
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        var npc = helper.spawn(CustomEntities.entityCustomNpc, 1, 1, 1);
        var target = helper.spawn(CustomEntities.entityCustomNpc, 1, 1, 4);
        var attacker = helper.spawn(CustomEntities.entityCustomNpc, 8, 1, 1);
        target.setNoAi(true);
        attacker.setNoAi(true);
        npc.ais.onAttack = 0;
        npc.ais.returnToStart = false;
        npc.setTarget(target);
        for (int z = -2; z <= 4; z++)
        {
            helper.setBlock(new BlockPos(3, 1, z), Blocks.STONE);
            helper.setBlock(new BlockPos(3, 2, z), Blocks.STONE);
        }
        long now = helper.getLevel().getGameTime();
        NpcTacticState.of(npc).threat(attacker, target, now, now + 100L);
        NpcSafetyGoal goal = new NpcSafetyGoal(npc);
        // The cover search samples a bounded number of positions per tick, so the decision arrives a few ticks later.
        helper.succeedWhen(() ->
        {
            helper.assertTrue(goal.canUse(), "A second attacker's incoming fire must trigger cover inside ordinary firing range");
            helper.assertTrue(NpcTacticState.of(npc).getSafety().getAction() == NpcSafetyState.Action.HIDE, "The shared safety goal must choose cover");
            helper.assertTrue(npc.getTarget() == target, "Taking cover must not replace the current firing target");
        });
    }

    @GameTest(template = "npc_empty", batch = "npc_safety_settings")
    public static void ordinaryNpcCombatDefaultsAndOptOutsSurviveCloning(GameTestHelper helper)
    {
        var npc = helper.spawn(CustomEntities.entityCustomNpc, 1, 1, 1);
        npc.setNoAi(true);
        var options = ((NpcWeaponSettings) npc.stats).wolffsmodnpcsWeaponOptions();
        helper.assertTrue(options.enabled(Feature.TACTICAL_COVER) && options.enabled(Feature.VEHICLE_EVASION), "Ordinary NPC safety defaults must be enabled");
        options.set(Feature.TACTICAL_COVER, false);
        NpcTuning.of(npc).set(NpcTuning.Value.COMBAT_MOVEMENT, NpcTuning.MovementFreedom.HOLD.ordinal());
        CompoundTag saved = npc.saveWithoutId(new CompoundTag());
        EntityCustomNpc restored = new EntityCustomNpc(CustomEntities.entityCustomNpc, helper.getLevel());
        restored.load(saved);
        helper.assertFalse(((NpcWeaponSettings) restored.stats).wolffsmodnpcsWeaponOptions().enabled(Feature.TACTICAL_COVER), "A clone must retain an explicit opt-out");
        helper.assertTrue(NpcTuning.of(restored).get(NpcTuning.Value.COMBAT_MOVEMENT) == NpcTuning.MovementFreedom.HOLD.ordinal(), "A clone must retain movement limits");
        helper.succeed();
    }

    @GameTest(template = "npc_empty")
    public static void saveDirectories(GameTestHelper helper)
    {
        helper.assertTrue(CustomNpcs.Server == helper.getLevel().getServer(), "Custom NPCs must own the running test server");
        helper.assertTrue(FactionController.instance != null && !FactionController.instance.factions.isEmpty(), "NPC factions must load during server startup");
        File world = helper.getLevel().getServer().getWorldPath(new LevelResource("customnpcs")).toFile();
        boolean externalSaving = CustomNpcs.EnableExternalSaving;
        try
        {
            CustomNpcs.EnableExternalSaving = false;
            helper.assertTrue(world.equals(CustomNpcs.getLevelSaveDirectory()), "NPC data must use the test world's directory");
            File nested = CustomNpcs.getLevelSaveDirectory("gametest/nested");
            helper.assertTrue(new File(world, "gametest/nested").equals(nested) && nested.isDirectory(), "NPC subdirectories must be created inside the test world");
            CustomNpcs.EnableExternalSaving = true;
            helper.assertTrue(CustomNpcs.Dir.equals(CustomNpcs.getLevelSaveDirectory()), "External saving must retain the configured NPC directory");
            helper.assertTrue(world.equals(CustomNpcs.getLevelSaveDirectory(null, true)), "World-specific saves must bypass external saving");
            helper.assertTrue(new File(world, "gametest/nested").equals(CustomNpcs.getLevelSaveDirectory("gametest/nested")), "Named saves must remain world-specific");
        }
        finally
        {
            CustomNpcs.EnableExternalSaving = externalSaving;
        }
        helper.succeed();
    }

    @GameTest(template = "npc_empty")
    public static void attackSelectorTakesTheNpcsRanges(GameTestHelper helper)
    {
        var npc = helper.spawn(CustomEntities.entityCustomNpc, 1, 1, 1);
        var other = helper.spawn(CustomEntities.entityCustomNpc, 2, 1, 1);
        npc.setNoAi(true);
        other.setNoAi(true);
        // Loading the selector applies its mixin, which fails the load when one of its targets is missing.
        NPCAttackSelector selector = new NPCAttackSelector(npc);
        helper.assertFalse(selector.isEntityApplicable(npc), "An NPC must never select itself");
        helper.assertTrue(NpcWeaponRange.aggro(npc) == npc.stats.aggroRange, "Without a weapon range the NPC's own aggro range applies");
        selector.isEntityApplicable(other);
        helper.succeed();
    }

    @GameTest(template = "npc_empty", batch = "npc_vehicle_turret", timeoutTicks = 200)
    public static void vehicleNpcTurnsItsTurretOntoATargetBesideIt(GameTestHelper helper)
    {
        for (int x = -4; x <= 16; x++)
            for (int z = -4; z <= 6; z++)
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        FlanModelEntityType tank = FlanModelEntities.getEntityTypes().stream().filter(type -> type.getShortName().equalsIgnoreCase("44_PanzerIVF1")).findFirst().orElse(null);
        helper.assertTrue(tank != null, "The Warfare 44 Panzer IV F1 must be registered as an NPC model");
        var npc = helper.spawn(CustomEntities.entityCustomNpc, 1, 1, 1);
        var enemy = helper.spawn(CustomEntities.entityCustomNpc, 14, 1, 1);
        enemy.setNoAi(true);
        npc.ais.onAttack = 0;
        npc.ais.returnToStart = false;
        ((EntityCustomNpc) npc).modelData.setEntity(BuiltInRegistries.ENTITY_TYPE.getKey(tank));
        npc.setYRot(0F);
        npc.setYBodyRot(0F);
        // The target stands off the tank's side, so only a turning turret brings the gun onto it.
        helper.succeedWhen(() ->
        {
            npc.setTarget(enemy);
            NpcVehicleState state = NpcVehicleState.of(npc);
            helper.assertTrue(state.isActive(), "The NPC must take on the vehicle model's state");
            float yaw = state.turretAim().yaw();
            helper.assertTrue(Math.abs(yaw) > 30F, "The turret must turn toward a target beside the hull, but its yaw is " + yaw + " with target " + npc.getTarget());
            // Clients draw the turret's traverse from the head yaw, which Minecraft keeps in step with them.
            float published = Mth.wrapDegrees(npc.getYHeadRot() - state.getHullYaw() - yaw);
            helper.assertTrue(Math.abs(published) < 0.01F, "The head yaw must carry the turret's traverse, but is " + published + " degrees off");
        });
    }

    /**
     * A rifleman farther away than the tank's dangerous target hits the tank. Minecraft's own turn on the last attacker takes him
     * at any distance, so with the positioning off that goal must want him, which shows that the scene can fail.
     */
    @GameTest(template = "npc_empty", batch = "npc_vehicle_hold", timeoutTicks = 200)
    public static void tankKeepsADangerousTargetWhenARiflemanHitsIt(GameTestHelper helper)
    {
        for (int x = -4; x <= 16; x++)
            for (int z = -4; z <= 6; z++)
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        // Earlier batches leave their NPCs behind, and a stray enemy would mix into the tank's choice.
        helper.getLevel().getEntitiesOfClass(LivingEntity.class, new AABB(helper.absolutePos(new BlockPos(1, 1, 1))).inflate(48D)).forEach(Entity::discard);
        FlanModelEntityType tank = FlanModelEntities.getEntityTypes().stream().filter(type -> type.getShortName().equalsIgnoreCase("44_PanzerIVF1")).findFirst().orElse(null);
        helper.assertTrue(tank != null, "The Warfare 44 Panzer IV F1 must be registered as an NPC model");
        var npc = helper.spawn(CustomEntities.entityCustomNpc, 1, 1, 1);
        npc.ais.returnToStart = false;
        ((EntityCustomNpc) npc).modelData.setEntity(BuiltInRegistries.ENTITY_TYPE.getKey(tank));
        // The launcher stands empty, as it does between two rockets; the rifle is loaded.
        Mob rocketeer = armed(helper, "44_Panzerschreck", 8);
        Mob rifleman = armed(helper, "44_Kar98k", 14);
        ItemStack rifle = rifleman.getMainHandItem();
        helper.assertTrue(FlansEquipment.createDefaultAmmunition(rifle).filter(rounds -> FlansEquipment.loadMagazine(rifleman, rifle, rounds)).isPresent(), "The rifle must load");
        var options = ((NpcWeaponSettings) npc.stats).wolffsmodnpcsWeaponOptions();
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(NpcVehicleState.of(npc).isActive(), "The NPC must take on the vehicle model's state")).thenExecute(() ->
        {
            npc.setTarget(rocketeer);
            npc.setLastHurtByMob(rifleman);
            HurtByTargetGoal turn = new HurtByTargetGoal(npc);
            options.set(Feature.ADAPTIVE_VEHICLE_COMBAT, false);
            helper.assertTrue(turn.canUse(), "Without adaptive positioning Minecraft must turn the tank on the rifleman");
            options.set(Feature.ADAPTIVE_VEHICLE_COMBAT, true);
            helper.assertFalse(turn.canUse(), "A rifle hit must not turn the tank from a rocket launcher");
            npc.setTarget(rifleman);
            npc.setLastHurtByMob(rocketeer);
            helper.assertTrue(turn.canUse(), "A rocket launcher's hit must turn the tank from the rifleman");
            npc.setTarget(rocketeer);
        }).thenExecuteFor(40, () ->
        {
            // Real hits, with the NPC's own target goals running in between.
            npc.invulnerableTime = 0;
            npc.hurt(FlanDamageSources.createDamageSource(npc.level(), rifleman, FlanDamageSources.SHOOTABLE), 0.01F);
            helper.assertTrue(npc.getLastHurtByMob() == rifleman, "The rifleman's hits must land");
            helper.assertTrue(npc.getTarget() == rocketeer, "Rifle hits must leave the tank on the rocket launcher, but its target is " + npc.getTarget());
        }).thenSucceed();
    }

    private static Mob armed(GameTestHelper helper, String gun, int x)
    {
        InfoType type = InfoType.getInfoTypes().values().stream().filter(candidate -> candidate.getShortName().equalsIgnoreCase(gun)).findFirst().orElse(null);
        helper.assertTrue(type != null, "The bundled gun " + gun + " must be loaded");
        Mob mob = helper.spawn(EntityType.IRON_GOLEM, x, 1, 1);
        mob.setNoAi(true);
        mob.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(type.getItem()));
        return mob;
    }

    /**
     * An ordinary NPC in a fight is hit by others than its target while its own target goals run. Minecraft's turn on the last
     * attacker would take any of them, which the check without the mod's features shows.
     */
    @GameTest(template = "npc_empty", batch = "npc_retarget", timeoutTicks = 300)
    public static void ordinaryNpcTurnsOnAnotherAttackerOnlyAsItsSettingSays(GameTestHelper helper)
    {
        for (int x = -4; x <= 16; x++)
            for (int z = -4; z <= 6; z++)
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        // Earlier batches leave their NPCs behind, and a stray enemy would mix into the NPC's choice.
        helper.getLevel().getEntitiesOfClass(LivingEntity.class, new AABB(helper.absolutePos(new BlockPos(1, 1, 1))).inflate(48D)).forEach(Entity::discard);
        var npc = helper.spawn(CustomEntities.entityCustomNpc, 1, 1, 1);
        npc.ais.returnToStart = false;
        Vec3 post = npc.position();
        Mob near = bystander(helper, 4);
        Mob target = bystander(helper, 8);
        Mob far = bystander(helper, 13);
        npc.setTarget(target);
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(npc.isAttacking(), "The NPC must be in a fight")).thenExecuteFor(40, () ->
        {
            hit(npc, far, post);
            helper.assertTrue(npc.getLastHurtByMob() == far, "The far attacker's hits must land");
            helper.assertTrue(npc.getTarget() == target, "Nearer attacker must leave the NPC on its target, but it is on " + npc.getTarget());
        }).thenExecute(() ->
        {
            var options = ((NpcWeaponSettings) npc.stats).wolffsmodnpcsWeaponOptions();
            HurtByTargetGoal turn = new HurtByTargetGoal(npc);
            options.set(Feature.MOD_FEATURES, false);
            helper.assertTrue(turn.canUse(), "Without the mod's features Minecraft must turn the NPC on the far attacker");
            options.set(Feature.MOD_FEATURES, true);
            helper.assertFalse(turn.canUse(), "The setting must hold Minecraft's turn back");
            NpcTuning.of(npc).set(NpcTuning.Value.RETARGET, NpcTuning.Retarget.NEVER.ordinal());
        }).thenExecuteFor(40, () ->
        {
            hit(npc, near, post);
            helper.assertTrue(npc.getLastHurtByMob() == near, "The near attacker's hits must land");
            helper.assertTrue(npc.getTarget() == target, "Keep target must leave the NPC on its target, but it is on " + npc.getTarget());
        }).thenExecute(() ->
        {
            NpcTuning.of(npc).set(NpcTuning.Value.RETARGET, NpcTuning.Retarget.NEAREST.ordinal());
            hit(npc, near, post);
            helper.assertTrue(npc.getTarget() == near, "Nearer attacker must turn the NPC on a nearer one, but it is on " + npc.getTarget());
            NpcTuning.of(npc).set(NpcTuning.Value.RETARGET, NpcTuning.Retarget.NEVER.ordinal());
            near.discard();
        }).thenWaitUntil(() ->
        {
            hit(npc, far, post);
            helper.assertTrue(npc.getTarget() == far, "Once its target is gone the NPC must take on whoever hits it, but it is on " + npc.getTarget());
        }).thenSucceed();
    }

    private static Mob bystander(GameTestHelper helper, int x)
    {
        Mob mob = helper.spawn(EntityType.IRON_GOLEM, x, 1, 1);
        mob.setNoAi(true);
        return mob;
    }

    /** The NPC is put back first, so that neither its approach nor the knockback changes who is nearer. */
    private static void hit(LivingEntity npc, LivingEntity attacker, Vec3 post)
    {
        npc.setPos(post);
        npc.invulnerableTime = 0;
        npc.hurt(npc.damageSources().mobAttack(attacker), 0.01F);
    }

    @GameTest(template = "npc_empty", batch = "npc_vehicle_idle_turret", timeoutTicks = 200)
    public static void idleVehicleNpcTurnsItsTurretWhereItLooks(GameTestHelper helper)
    {
        for (int x = -4; x <= 16; x++)
            for (int z = -4; z <= 6; z++)
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        FlanModelEntityType tank = FlanModelEntities.getEntityTypes().stream().filter(type -> type.getShortName().equalsIgnoreCase("44_PanzerIVF1")).findFirst().orElse(null);
        helper.assertTrue(tank != null, "The Warfare 44 Panzer IV F1 must be registered as an NPC model");
        var npc = helper.spawn(CustomEntities.entityCustomNpc, 1, 1, 1);
        var watched = helper.spawn(CustomEntities.entityCustomNpc, 14, 1, 1);
        watched.setNoAi(true);
        ((EntityCustomNpc) npc).modelData.setEntity(BuiltInRegistries.ENTITY_TYPE.getKey(tank));
        npc.setYRot(0F);
        npc.setYBodyRot(0F);
        // Without a target, an idle look goal such as watching a nearby player turns the turret instead of leaving it at rest.
        helper.succeedWhen(() ->
        {
            npc.setTarget(null);
            npc.getLookControl().setLookAt(watched);
            NpcVehicleState state = NpcVehicleState.of(npc);
            helper.assertTrue(state.isActive(), "The NPC must take on the vehicle model's state");
            float yaw = state.turretAim().yaw();
            helper.assertTrue(Math.abs(yaw) > 30F, "An idle turret must turn toward what the NPC looks at, but its yaw is " + yaw);
        });
    }

    @GameTest(template = "npc_empty")
    public static void npcTicksAndSaves(GameTestHelper helper)
    {
        var npc = helper.spawn(CustomEntities.entityCustomNpc, 1, 1, 1);
        npc.setNoAi(true);
        npc.setHealth(10.0F);
        helper.runAfterDelay(5, () ->
        {
            helper.assertTrue(npc.isAlive() && npc.tickCount > 0, "A real NPC must survive server ticks");
            CompoundTag saved = npc.saveWithoutId(new CompoundTag());
            EntityCustomNpc restored = new EntityCustomNpc(CustomEntities.entityCustomNpc, helper.getLevel());
            restored.load(saved);
            helper.assertTrue(restored.getHealth() == npc.getHealth(), "NPC health must survive an NBT round trip");
            helper.succeed();
        });
    }
}
