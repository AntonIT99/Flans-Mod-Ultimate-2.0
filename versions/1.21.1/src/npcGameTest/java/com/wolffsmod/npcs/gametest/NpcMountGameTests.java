package com.wolffsmod.npcs.gametest;

import com.flansmodultimate.api.teams.ClassHorse;
import com.flansmodultimate.api.teams.FlansTeams;
import com.wolffsmod.npcs.combat.NpcEquipment;
import com.wolffsmod.npcs.mounts.NpcMounts;
import com.wolffsmod.npcs.soldier.FlanSoldierLoadout;
import com.wolffsmod.npcs.soldier.FlanSoldierSelection;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import noppes.npcs.CustomEntities;
import noppes.npcs.entity.EntityNPCInterface;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/** NPCs on class horses: getting one, riding it about, fighting from it and leaving it. */
@SuppressWarnings("java:S2187") // Minecraft discovers @GameTest methods; these are not JUnit tests.
@GameTestHolder("flansmodultimate")
@PrefixGameTestTemplate(false)
public class NpcMountGameTests
{
    private static final int SIZE = 48;
    private static final int MIDDLE = SIZE / 2;

    @GameTest(template = "npc_meadow", batch = "npc_mount_life", timeoutTicks = 300)
    public static void aRiderGoesWhereItIsSentAndItsHorseIsLeftWhenItDies(GameTestHelper helper)
    {
        meadow(helper);
        EntityNPCInterface npc = rider(helper, 4, MIDDLE);
        npc.ais.returnToStart = false;
        Vec3 goal = helper.absoluteVec(new Vec3(40.5, 1, MIDDLE + 0.5));
        AbstractHorse[] horse = {null};
        int[] started = {0};
        helper.onEachTick(() ->
        {
            // Nothing finds a path before it has come to stand on the ground.
            if (horse[0] == null && NpcMounts.mounted(npc) && npc.tickCount > 20)
            {
                horse[0] = NpcMounts.horse(npc);
                npc.getNavigation().moveTo(goal.x, goal.y, goal.z, 1D);
                started[0] = npc.tickCount;
            }
        });
        helper.succeedWhen(() ->
        {
            helper.assertTrue(horse[0] != null, "The NPC must sit on its horse soon after it was given one");
            double left = npc.position().subtract(goal).horizontalDistance();
            helper.assertTrue(left < 2.5D, "The rider must reach the point it was sent to, but is " + left + " blocks short");
            int ticks = npc.tickCount - started[0];
            helper.assertTrue(ticks < 180, "A trot takes far less than a walk, but took " + ticks + " ticks");
            helper.assertTrue(FlansTeams.getJudged(horse[0]) == npc, "The horse counts as its rider");
            npc.hurt(npc.damageSources().genericKill(), 10000F);
            helper.assertTrue(horse[0].isAlive() && !horse[0].isVehicle(), "The horse outlives its rider and is free");
            helper.assertTrue(FlansTeams.getJudged(horse[0]) == horse[0], "A horse without a rider has no side");
        });
    }

    @GameTest(template = "npc_meadow", batch = "npc_mount_post", timeoutTicks = 400)
    public static void aRiderReturnsToItsPost(GameTestHelper helper)
    {
        meadow(helper);
        EntityNPCInterface npc = rider(helper, 30, MIDDLE);
        npc.ais.returnToStart = true;
        npc.ais.setStartPos(helper.absolutePos(new BlockPos(10, 1, MIDDLE)));
        npc.updateAI = true;
        double[] moved = {0D};
        Vec3 from = npc.position();
        helper.onEachTick(() -> moved[0] = Math.max(moved[0], npc.position().distanceTo(from)));
        helper.succeedWhen(() -> helper.assertTrue(NpcMounts.mounted(npc) && NpcMounts.atPost(npc), "The rider must ride back to its post; it got " + moved[0] + " blocks, mounted "
            + NpcMounts.mounted(npc) + ", path " + npc.getNavigation().getPath()));
    }

    @GameTest(template = "npc_meadow", batch = "npc_mount_charge", timeoutTicks = 600)
    public static void aRiderWithASwordChargesThroughAndComesBack(GameTestHelper helper)
    {
        meadow(helper);
        EntityNPCInterface npc = rider(helper, 6, MIDDLE);
        npc.ais.returnToStart = false;
        npc.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        EntityNPCInterface enemy = enemy(helper);
        int[] passes = {0};
        int[] side = {0};
        double[] nearest = {100D};
        helper.onEachTick(() ->
        {
            fight(npc, enemy);
            double along = npc.position().subtract(enemy.position()).horizontalDistance();
            nearest[0] = Math.min(nearest[0], along);
            // A pass is a ride from well off to the target and well off again.
            if (along < 3.5D && side[0] == 0)
                side[0] = 1;
            else if (along > 8D && side[0] == 1)
            {
                side[0] = 0;
                passes[0]++;
            }
        });
        helper.succeedWhen(() -> helper.assertTrue(passes[0] >= 3 && hurt(enemy) >= 2F, "The rider must charge through its enemy again and again; passes " + passes[0] + ", damage "
            + hurt(enemy) + ", nearest " + nearest[0] + ", mounted " + NpcMounts.mounted(npc) + ", target " + npc.getTarget()));
    }

    @GameTest(template = "npc_meadow", batch = "npc_mount_skirmish", timeoutTicks = 800)
    public static void aNumidianHorsemanCirclesItsEnemyThrowingJavelins(GameTestHelper helper)
    {
        meadow(helper);
        Optional<FlanSoldierSelection> selection = FlanSoldierSelection.resolve("WolffRome_Carthage", "WolffRome_NumidianHorseman");
        helper.assertTrue(selection.isPresent(), "Wolff's Rome Pack must be loaded");
        Optional<ClassHorse> horse = selection.get().playerClass().getHorse();
        helper.assertTrue(horse.isPresent(), "The Numidian Horseman must be a mounted class");
        EntityNPCInterface npc = helper.spawn(CustomEntities.entityCustomNpc, 6, 1, MIDDLE);
        FlanSoldierLoadout.apply(npc, selection.get());
        NpcMounts.equip(npc, horse.get(), false);
        npc.ais.returnToStart = false;
        EntityNPCInterface enemy = enemy(helper);
        double[] turned = {0D};
        double[] last = {Double.NaN};
        double[] nearest = {100D};
        helper.onEachTick(() ->
        {
            fight(npc, enemy);
            Vec3 offset = npc.position().subtract(enemy.position());
            double angle = Math.atan2(offset.z, offset.x);
            if (!Double.isNaN(last[0]))
                turned[0] += Math.abs(Math.IEEEremainder(angle - last[0], 2D * Math.PI));
            last[0] = angle;
            nearest[0] = Math.min(nearest[0], offset.horizontalDistance());
        });
        helper.succeedWhen(() -> helper.assertTrue(turned[0] > Math.PI && hurt(enemy) > 0F, "The rider must go round its enemy and hit it; went round " + Math.toDegrees(turned[0])
            + " degrees, damage " + hurt(enemy) + ", nearest " + nearest[0] + ", mounted " + NpcMounts.mounted(npc) + ", holds " + npc.getMainHandItem() + ", has javelins " + NpcEquipment.ranged(npc) + ", target " + npc.getTarget()));
    }

    private static EntityNPCInterface rider(GameTestHelper helper, int x, int z)
    {
        EntityNPCInterface npc = helper.spawn(CustomEntities.entityCustomNpc, x, 1, z);
        NpcMounts.equip(npc, new ClassHorse(null, null, ItemStack.EMPTY, 24D, 10D, 2D), false);
        return npc;
    }

    /** An enemy in the middle of the meadow that stands still and lasts. */
    private static EntityNPCInterface enemy(GameTestHelper helper)
    {
        EntityNPCInterface enemy = helper.spawn(CustomEntities.entityCustomNpc, MIDDLE, 1, MIDDLE);
        enemy.setNoAi(true);
        // Friendly fire spares NPCs of the same faction, and Custom NPCs takes over a new one only while the NPC has its AI.
        enemy.setFaction(2);
        enemy.faction = enemy.getFaction();
        enemy.stats.setMaxHealth(500);
        enemy.setHealth(500F);
        return enemy;
    }

    private static void fight(EntityNPCInterface npc, LivingEntity enemy)
    {
        npc.setNoActionTime(0);
        if (npc.getTarget() == null)
            npc.setTarget(enemy);
    }

    private static float hurt(LivingEntity enemy)
    {
        return 500F - enemy.getHealth();
    }

    private static void meadow(GameTestHelper helper)
    {
        // Batches share one test position: what earlier tests left there goes first.
        AABB area = new AABB(helper.absolutePos(new BlockPos(MIDDLE, 4, MIDDLE))).inflate(60D, 20D, 60D);
        helper.getLevel().getEntitiesOfClass(LivingEntity.class, area).forEach(LivingEntity::discard);
        for (int x = -2; x <= SIZE + 1; x++)
            for (int z = -2; z <= SIZE + 1; z++)
                for (int y = 0; y <= 8; y++)
                    helper.setBlock(new BlockPos(x, y, z), y == 0 ? Blocks.STONE : Blocks.AIR);
    }
}
