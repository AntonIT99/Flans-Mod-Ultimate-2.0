package com.wolffsmod.npcs.gametest;

import com.flansmodultimate.api.equipment.FlansEquipment;
import com.flansmodultimate.common.driveables.DriveableData;
import com.flansmodultimate.common.driveables.EnumMechaSlotType;
import com.flansmodultimate.common.driveables.weapons.DriveableAmmoLoader;
import com.flansmodultimate.common.entity.AAGun;
import com.flansmodultimate.common.entity.Bullet;
import com.flansmodultimate.common.entity.DeployedGun;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.common.item.AAGunItem;
import com.flansmodultimate.common.item.DriveableItem;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.common.types.InfoType;
import com.wolffsmod.npcs.combat.NpcAmmunition;
import com.wolffsmod.npcs.combat.NpcPosture;
import com.wolffsmod.npcs.drivers.NpcDriver;
import com.wolffsmod.npcs.tactics.NpcCombatMovement;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import noppes.npcs.CustomEntities;
import noppes.npcs.api.constants.AnimationType;
import noppes.npcs.entity.EntityNPCInterface;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * NPCs at the wheel of a real driveable and at a real gun, placed, fuelled and armed the way a player would. Only content
 * bundled in this repository is used.
 */
@SuppressWarnings("java:S2187") // Minecraft discovers @GameTest methods; these are not JUnit tests.
@GameTestHolder("flansmodultimate")
@PrefixGameTestTemplate(false)
public class NpcDriverGameTests
{
    private static final int WANDERING = 1;
    /** Blocks of open ground round the driveable, wider than the wandering range leads it. */
    private static final int GROUND = 30;
    private static final int CENTRE = 6;
    /** Chunks round the test kept simulated while the driveable moves about. */
    private static final int SIMULATED_CHUNKS = 3;
    private static final int DRIVE_TICKS = 800;
    private static final int FIGHT_TICKS = 900;
    /** Chunks kept simulated round an aircraft, and how long it gets to take off and come round on its target. */
    private static final int FLIGHT_CHUNKS = 16;
    private static final int FLIGHT_TICKS = 2400;
    private static final int RUNWAY_WIDTH = 14;
    private static final int RUNWAY_LENGTH = 150;
    /** Heights between which earlier versions of the aircraft test left strips in the saved test world. */
    private static final int STALE_FROM = 95;
    private static final int STALE_TO = 204;

    /**
     * Custom NPCs' mounter and the ride command put a rider on whatever was clicked, which is the hull: it has to end up at
     * the wheel instead. A wandering NPC then has to wander with the driveable, which Custom NPCs lets no rider do.
     */
    @GameTest(template = "npc_empty", batch = "npc_driver_wander", timeoutTicks = DRIVE_TICKS + 100)
    public static void wanderingNpcPutOnAHullDrivesIt(GameTestHelper helper)
    {
        ground(helper);
        ServerLevel level = helper.getLevel();
        ChunkPos centre = new ChunkPos(helper.absolutePos(new BlockPos(CENTRE, 1, CENTRE)));
        Driveable vehicle = place(helper, "SdKfz251D", helper.absoluteVec(new Vec3(CENTRE + 0.5D, 1D, CENTRE + 0.5D)));
        if (vehicle == null)
            return;
        simulate(level, centre, SIMULATED_CHUNKS, true);
        EntityNPCInterface npc = helper.spawn(CustomEntities.entityCustomNpc, CENTRE, 1, CENTRE + 8);
        npc.ais.setMovingType(WANDERING);
        npc.ais.walkingRange = 24;
        npc.ais.movingPause = false;
        npc.ais.setStartPos(vehicle.blockPosition());
        npc.updateAI = true;
        Vec3[] start = {null};
        double[] farthest = {0D};
        int[] atTheWheel = {0};
        int[] navigating = {0};
        // The seats join the world with the driveable's first ticks.
        helper.runAfterDelay(10, () ->
        {
            npc.stopRiding();
            npc.startRiding(vehicle, true);
            if (!(npc.getVehicle() instanceof Seat seat) || !seat.isDriverSeat())
            {
                simulate(level, centre, SIMULATED_CHUNKS, false);
                helper.fail("An NPC put on the hull must sit at the wheel, but rides " + npc.getVehicle());
            }
            start[0] = vehicle.position();
        });
        helper.onEachTick(() ->
        {
            // No player stands in a GameTest; vanilla would otherwise stop idle strolling after 100 ticks without one.
            npc.setNoActionTime(0);
            if (start[0] == null)
                return;
            farthest[0] = Math.max(farthest[0], vehicle.position().subtract(start[0]).horizontalDistance());
            if (npc.getVehicle() instanceof Seat seat && seat.isDriverSeat())
                atTheWheel[0]++;
            if (!npc.getNavigation().isDone())
                navigating[0]++;
        });
        helper.runAfterDelay(DRIVE_TICKS, () ->
        {
            simulate(level, centre, SIMULATED_CHUNKS, false);
            String state = "farthest " + farthest[0] + " blocks, ticks at the wheel " + atTheWheel[0] + ", ticks with a path " + navigating[0] + ", fuel " + vehicle.getFuel() + ", rides "
                + npc.getVehicle() + ", driver " + NpcDriver.of(npc).describe().orElse("idle");
            System.out.println("[NpcDriver] " + state);
            helper.assertTrue(farthest[0] > 4D, "A wandering NPC at the wheel must drive off with its vehicle; " + state);
            helper.succeed();
        });
    }

    /** A tank's driver lays and fires its main gun, as a player in that seat does. */
    @GameTest(template = "npc_empty", batch = "npc_driver_tank", timeoutTicks = FIGHT_TICKS + 100)
    public static void npcTankDriverFiresTheMainGun(GameTestHelper helper)
    {
        ground(helper);
        Driveable tank = place(helper, "Panzer4J", helper.absoluteVec(new Vec3(CENTRE + 0.5D, 1D, CENTRE + 0.5D)));
        if (tank == null)
            return;
        LivingEntity enemy = enemy(helper, helper.absoluteVec(new Vec3(CENTRE + 22.5D, 1D, CENTRE + 0.5D)));
        fight(helper, "tank", tank, enemy, SIMULATED_CHUNKS, FIGHT_TICKS, false, true);
    }

    /** A mecha's driver fires the gun in its hand, loaded from what the mecha carries. */
    @GameTest(template = "npc_empty", batch = "npc_driver_mecha_gun", timeoutTicks = FIGHT_TICKS + 100)
    public static void npcMechaDriverFiresTheGunInItsHand(GameTestHelper helper)
    {
        ground(helper);
        Driveable mecha = place(helper, "ProtoTitan", helper.absoluteVec(new Vec3(CENTRE + 0.5D, 1D, CENTRE + 0.5D)));
        InfoType gun = info("mg42");
        if (mecha == null)
            return;
        DriveableData data = mecha.getDriveableData();
        List<ItemStack> belts = gun == null ? List.of() : FlansEquipment.createDefaultAmmunitionChoices(gun);
        if (gun == null || data == null || belts.isEmpty())
        {
            helper.fail("Missing the bundled gun mg42 or its ammunition");
            return;
        }
        data.setMechaAddon(EnumMechaSlotType.LEFT_TOOL, new ItemStack(gun.getItem()));
        for (int slot = 0; slot < Math.min(4, data.getNumCargoSlots()); slot++)
            data.setItem(data.getCargoInventoryStart() + slot, belts.get(0).copy());
        LivingEntity enemy = enemy(helper, helper.absoluteVec(new Vec3(CENTRE + 16.5D, 1D, CENTRE + 0.5D)));
        fight(helper, "armed mecha", mecha, enemy, SIMULATED_CHUNKS, FIGHT_TICKS, false, true);
    }

    /** A mecha with nothing to shoot with does not stand off at firing range: it walks where its NPC goes, up to the enemy. */
    @GameTest(template = "npc_empty", batch = "npc_driver_mecha_tool", timeoutTicks = FIGHT_TICKS + 100)
    public static void npcMechaDriverWithoutAGunClosesIn(GameTestHelper helper)
    {
        ground(helper);
        Driveable mecha = place(helper, "ProtoTitan", helper.absoluteVec(new Vec3(CENTRE + 0.5D, 1D, CENTRE + 0.5D)));
        if (mecha == null)
            return;
        Item saw = item("diamondCircularSaw");
        if (saw == null || mecha.getDriveableData() == null)
        {
            helper.fail("Missing the bundled mecha tool diamondCircularSaw");
            return;
        }
        mecha.getDriveableData().setMechaAddon(EnumMechaSlotType.LEFT_TOOL, new ItemStack(saw));
        LivingEntity enemy = enemy(helper, helper.absoluteVec(new Vec3(CENTRE + 16.5D, 1D, CENTRE + 0.5D)));
        fight(helper, "mecha", mecha, enemy, SIMULATED_CHUNKS, FIGHT_TICKS, true, false);
    }

    /** A boat's helmsman brings its torpedo tubes to bear on a target across the water and fires. */
    @GameTest(template = "npc_empty", batch = "npc_driver_ship", timeoutTicks = FIGHT_TICKS + 600)
    public static void npcHelmsmanFiresTheShipsWeapons(GameTestHelper helper)
    {
        clear(helper);
        int surface = 8;
        for (int x = CENTRE - 30; x <= CENTRE + 90; x++)
        {
            for (int z = CENTRE - 30; z <= CENTRE + 30; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
                for (int y = 1; y <= surface + 10; y++)
                    helper.setBlock(new BlockPos(x, y, z), y <= surface ? Blocks.WATER : Blocks.AIR);
            }
        }
        InfoType info = info("S100");
        if (info == null || !(info.getItem() instanceof DriveableItem<?, ?> item))
        {
            helper.fail("Missing bundled driveable S100");
            return;
        }
        DriveableType type = item.getConfigType();
        // As DriveableItem places on a water block: one block above it, plus FloatOffset and YOffset.
        Driveable ship = place(helper, "S100", helper.absoluteVec(new Vec3(CENTRE + 0.5D, surface + 1D + type.getFloatOffset(), CENTRE + 0.5D)));
        if (ship == null)
            return;
        // A target standing on a rock that just breaks the surface.
        for (int y = 1; y <= surface; y++)
            for (int x = 0; x <= 1; x++)
                for (int z = 0; z <= 1; z++)
                    helper.setBlock(new BlockPos(CENTRE + 60 + x, y, CENTRE + z), Blocks.STONE);
        LivingEntity enemy = enemy(helper, helper.absoluteVec(new Vec3(CENTRE + 61D, surface + 1D, CENTRE + 1D)));
        fight(helper, "ship", ship, enemy, 8, FIGHT_TICKS + 500, false, true);
    }

    /**
     * A fighter's pilot takes off, comes round on a target on the ground and fires its guns. Not required yet: the pilot
     * takes off, stays simulated, keeps clear of the ground and flies pass after pass over its target without wrecking
     * the aircraft, but its dives rarely line the guns up on a single small target long enough to fire.
     */
    @GameTest(template = "npc_empty", batch = "npc_driver_plane", timeoutTicks = FLIGHT_TICKS + 100, required = false)
    public static void npcPilotAttacksWithTheAircraftsGuns(GameTestHelper helper)
    {
        clear(helper);
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(CENTRE, 1, CENTRE));
        simulate(level, new ChunkPos(origin), FLIGHT_CHUNKS, true);
        // The test area lies below the surface of the test world, whose terrain is no runway: a strip is levelled on the
        // ground above it, at its highest point, long enough either way for the take-off run. A plane placed as these are heads east.
        int x = origin.getX();
        int z = origin.getZ();
        // Earlier versions of this test laid thin strips north to south, from the ground up into the sky, in the saved test
        // world: an aircraft flies into the edge of one. Nothing natural stands that high there.
        for (int dx = -RUNWAY_WIDTH; dx <= RUNWAY_WIDTH; dx++)
            for (int dz = -RUNWAY_LENGTH; dz <= RUNWAY_LENGTH; dz++)
                if (Math.abs(dz) > RUNWAY_WIDTH)
                    for (int y = STALE_FROM; y <= STALE_TO; y++)
                        if (!level.getBlockState(new BlockPos(x + dx, y, z + dz)).isAir())
                            level.setBlock(new BlockPos(x + dx, y, z + dz), Blocks.AIR.defaultBlockState(), 2);
        int deck = level.getMinBuildHeight();
        for (int dz = -RUNWAY_WIDTH; dz <= RUNWAY_WIDTH; dz += 2)
            for (int dx = -RUNWAY_LENGTH; dx <= RUNWAY_LENGTH; dx += 2)
                deck = Math.max(deck, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + dx, z + dz) - 1);
        for (int dz = -RUNWAY_WIDTH; dz <= RUNWAY_WIDTH; dz++)
        {
            for (int dx = -RUNWAY_LENGTH; dx <= RUNWAY_LENGTH; dx++)
            {
                // Solid down to the ground: an aircraft flies under a strip that only bridges the lower ground beside it.
                for (int y = deck; y > deck - 60 && (y == deck || !level.getBlockState(new BlockPos(x + dx, y, z + dz)).isSolid()); y--)
                    level.setBlock(new BlockPos(x + dx, y, z + dz), Blocks.STONE.defaultBlockState(), 2);
                for (int dy = 1; dy <= 12; dy++)
                    level.setBlock(new BlockPos(x + dx, deck + dy, z + dz), Blocks.AIR.defaultBlockState(), 2);
            }
        }
        Driveable plane = place(helper, "BF109", new Vec3(x + 0.5D, deck + 1D, z + 0.5D), false);
        System.out.println("[NpcDriver] plane placed " + plane + " over a surface at " + surface(level, x, z));
        if (plane == null)
        {
            simulate(level, new ChunkPos(origin), FLIGHT_CHUNKS, false);
            helper.fail("Could not place BF109");
            return;
        }
        // On a block of its own with room round it: whatever grows or flows where it lands would wear it down by itself.
        BlockPos stand = new BlockPos(x + 60, (int) surface(level, x + 60, z + 70), z + 70);
        for (BlockPos near : BlockPos.betweenClosed(stand.offset(-2, 1, -2), stand.offset(2, 5, 2)))
            level.setBlock(near, Blocks.AIR.defaultBlockState(), 2);
        for (BlockPos under : BlockPos.betweenClosed(stand.offset(-2, 0, -2), stand.offset(2, 0, 2)))
            level.setBlock(under, Blocks.STONE.defaultBlockState(), 2);
        LivingEntity enemy = enemy(helper, new Vec3(stand.getX() + 0.5D, stand.getY() + 1D, stand.getZ() + 0.5D));
        fight(helper, "plane", plane, enemy, FLIGHT_CHUNKS, FLIGHT_TICKS, false, true);
    }

    /** An NPC on foot with an enemy in sight mans a free anti-aircraft gun nearby and fires it. */
    @GameTest(template = "npc_empty", batch = "npc_emplacement_flak", timeoutTicks = FIGHT_TICKS + 100)
    public static void npcMansAndFiresAStaticFlakGun(GameTestHelper helper)
    {
        ground(helper);
        ServerLevel level = helper.getLevel();
        ChunkPos centre = new ChunkPos(helper.absolutePos(new BlockPos(CENTRE, 1, CENTRE)));
        InfoType info = info("LegacyFlakvierling");
        if (info == null || !(info.getItem() instanceof AAGunItem item))
        {
            helper.fail("Missing bundled AA gun LegacyFlakvierling");
            return;
        }
        Vec3 at = helper.absoluteVec(new Vec3(CENTRE + 0.5D, 1D, CENTRE + 0.5D));
        Entity gun = item.spawnAAGun(level, at.x, at.y, at.z, null);
        if (gun == null)
        {
            helper.fail("Could not place LegacyFlakvierling");
            return;
        }
        simulate(level, centre, SIMULATED_CHUNKS, true);
        EntityNPCInterface npc = helper.spawn(CustomEntities.entityCustomNpc, CENTRE, 1, CENTRE + 5);
        npc.ais.setStartPos(npc.blockPosition());
        npc.updateAI = true;
        // On a rise, where a gun built to fire upward can be laid on it.
        for (int y = 1; y <= 5; y++)
            helper.setBlock(new BlockPos(CENTRE + 24, y, CENTRE), Blocks.STONE);
        LivingEntity enemy = enemy(helper, helper.absoluteVec(new Vec3(CENTRE + 24.5D, 6D, CENTRE + 0.5D)));
        float health = enemy.getHealth();
        int[] manning = {0};
        int[] seen = {0};
        int[] rounds = {0};
        helper.onEachTick(() ->
        {
            npc.setNoActionTime(0);
            if (enemy.isAlive())
                npc.setTarget(enemy);
            if (npc.getVehicle() == gun)
                manning[0]++;
            rounds[0] = Math.max(rounds[0], rounds(level, gun));
            if (++seen[0] % 300 == 1 && gun instanceof AAGun aa)
                System.out.println("[NpcDriver] flak t=" + seen[0] + " npc " + brief(npc.position()) + " from gun " + String.format(Locale.ROOT, "%.1f", npc.distanceTo(gun)) + " rides " + (npc.getVehicle() != null) + " path "
                    + !npc.getNavigation().isDone() + " target " + (npc.getTarget() == enemy) + " type " + aa.getEmplacementType().isPresent() + " aims " + aa.canEmplacementAimAt(enemy.getBoundingBox().getCenter()) + " sight "
                    + level.clip(new ClipContext(aa.getEmplacementOrigin(), enemy.getBoundingBox().getCenter(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, npc)).getType() + " post " + aa.getEmplacementOperatorPosition(npc).map(point -> brief(point) + " permitted " + NpcCombatMovement.permits(npc, point)).orElse("none"));
        });
        helper.runAfterDelay(FIGHT_TICKS, () ->
        {
            simulate(level, centre, SIMULATED_CHUNKS, false);
            String state = String.format(Locale.ROOT, "ticks at the gun %d, most rounds in the air %d, enemy health %.1f of %.1f, rides %s, gun %s", manning[0], rounds[0],
                enemy.isAlive() ? enemy.getHealth() : 0F, health, npc.getVehicle(),
                gun instanceof AAGun aa
                    ? "ammunition " + aa.hasEmplacementAmmunition() + " aims " + aa.canEmplacementAimAt(enemy.getBoundingBox().getCenter()) + " rounds issued "
                        + aa.getEmplacementType().map(type -> !NpcAmmunition.emplacementTemplate(npc, type).isEmpty()).orElse(false) + " post "
                        + aa.getEmplacementOperatorPosition(npc).map(NpcDriverGameTests::brief).orElse("none") + " origin " + brief(aa.getEmplacementOrigin()) + " target " + npc.getTarget()
                        + " moves " + NpcCombatMovement.allowed(npc) + " onAttack " + npc.ais.onAttack
                    : gun);
            System.out.println("[NpcDriver] flak: " + state);
            helper.assertTrue(manning[0] > 0, "An NPC with an enemy in sight must man the gun beside it; " + state);
            helper.assertTrue(rounds[0] > 0 || !enemy.isAlive() || enemy.getHealth() < health, "An NPC at an anti-aircraft gun must fire it at its enemy; " + state);
            helper.succeed();
        });
    }

    /** An NPC that carries a deployable gun sets it up on the open ground, lies down behind it and fires it. */
    @GameTest(template = "npc_empty", batch = "npc_emplacement_ground", timeoutTicks = FIGHT_TICKS + 100)
    public static void npcLiesAtTheGunItSetsUpOnOpenGround(GameTestHelper helper)
    {
        ground(helper);
        ServerLevel level = helper.getLevel();
        ChunkPos centre = new ChunkPos(helper.absolutePos(new BlockPos(CENTRE, 1, CENTRE)));
        Item weapon = item("WW2_MG_MG42Lafette_1A");
        if (weapon == null)
        {
            helper.fail("Missing bundled deployable gun WW2_MG_MG42Lafette_1A");
            return;
        }
        simulate(level, centre, SIMULATED_CHUNKS, true);
        EntityNPCInterface npc = helper.spawn(CustomEntities.entityCustomNpc, CENTRE, 1, CENTRE);
        npc.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(weapon));
        npc.ais.setStartPos(npc.blockPosition());
        npc.updateAI = true;
        LivingEntity enemy = enemy(helper, helper.absoluteVec(new Vec3(CENTRE + 24.5D, 1D, CENTRE + 0.5D)));
        float health = enemy.getHealth();
        int[] manning = {0};
        int[] lying = {0};
        int[] rounds = {0};
        double[] height = {Double.NaN};
        helper.onEachTick(() ->
        {
            npc.setNoActionTime(0);
            if (enemy.isAlive())
                npc.setTarget(enemy);
            rounds[0] = Math.max(rounds[0], rounds(level, npc));
            if (!(npc.getVehicle() instanceof DeployedGun gun))
                return;
            manning[0]++;
            height[0] = gun.getY() - helper.absolutePos(new BlockPos(CENTRE, 1, CENTRE)).getY();
            if (NpcPosture.liesAtGun(npc) && npc.currentAnimation == AnimationType.CRAWL)
                lying[0]++;
        });
        helper.runAfterDelay(FIGHT_TICKS, () ->
        {
            simulate(level, centre, SIMULATED_CHUNKS, false);
            String state = String.format(Locale.ROOT, "ticks at the gun %d, lying %d, gun %.2f above the ground, most rounds in the air %d, enemy health %.1f of %.1f, npc %s", manning[0], lying[0], height[0],
                rounds[0], enemy.isAlive() ? enemy.getHealth() : 0F, health, brief(npc.position()));
            System.out.println("[NpcDriver] ground gun: " + state);
            helper.assertTrue(manning[0] > 0 && Math.abs(height[0]) < 0.01D, "An NPC must set its gun up on the ground and man it; " + state);
            helper.assertTrue(lying[0] >= manning[0] - 5, "An NPC must lie at a gun on the ground; " + state);
            helper.assertTrue(rounds[0] > 0 || !enemy.isAlive() || enemy.getHealth() < health, "An NPC must fire the gun it set up; " + state);
            helper.succeed();
        });
    }

    /**
     * Seats an NPC at the wheel of an armed driveable, gives it the enemy for a target and watches what it does with the
     * driveable's own controls.
     *
     * @param closes
     *            whether the driveable has to close in on the enemy
     * @param fights
     *            whether it has to spend rounds on the enemy or harm it
     */
    private static void fight(GameTestHelper helper, String name, Driveable driveable, LivingEntity enemy, int chunks, int ticks, boolean closes, boolean fights)
    {
        ServerLevel level = helper.getLevel();
        ChunkPos centre = new ChunkPos(helper.absolutePos(new BlockPos(CENTRE, 1, CENTRE)));
        simulate(level, centre, chunks, true);
        DriveableData data = driveable.getDriveableData();
        if (data != null && driveable.getConfigType() != null)
            DriveableAmmoLoader.load(driveable.getConfigType(), data, null);
        EntityNPCInterface npc = helper.spawn(CustomEntities.entityCustomNpc, CENTRE, 1, CENTRE);
        npc.teleportTo(driveable.getX(), driveable.getY() + 1D, driveable.getZ());
        npc.ais.setStartPos(npc.blockPosition());
        npc.stats.ranged.setRange(64);
        npc.stats.aggroRange = 64;
        npc.updateAI = true;
        float health = enemy.getHealth();
        Vec3[] start = {null};
        List<ItemStack> loaded = new ArrayList<>();
        double[] nearest = {Double.MAX_VALUE};
        double[] highest = {0D};
        int[] atTheWheel = {0};
        int[] rounds = {0};
        boolean[] fired = {false};
        String[] report = {"idle"};
        int[] navigating = {0};
        int[] targeting = {0};
        int[] observed = {0};
        boolean[] wrecked = {false};
        boolean[] left = {false};
        // The seats join the world with the driveable's first ticks.
        helper.runAfterDelay(10, () ->
        {
            npc.startRiding(driveable, true);
            start[0] = driveable.position();
            loaded.addAll(weapons(driveable));
        });
        helper.onEachTick(() ->
        {
            npc.setNoActionTime(0);
            if (start[0] == null)
                return;
            if (enemy.isAlive())
            {
                npc.setTarget(enemy);
                // What becomes of the driveable once the fight is won, such as a landing on rough ground, is not what is tested.
                wrecked[0] |= driveable.isWreck();
                left[0] |= !level.isPositionEntityTicking(driveable.blockPosition());
            }
            if (npc.getVehicle() instanceof Seat seat && seat.isDriverSeat())
                atTheWheel[0]++;
            nearest[0] = Math.min(nearest[0], driveable.position().subtract(enemy.position()).horizontalDistance());
            highest[0] = Math.max(highest[0], driveable.getY() - start[0].y);
            rounds[0] = Math.max(rounds[0], rounds(level, driveable));
            fired[0] |= !same(loaded, weapons(driveable));
            NpcDriver.of(npc).describe().ifPresent(described -> report[0] = described);
            if (!npc.getNavigation().isDone())
                navigating[0]++;
            if (npc.getTarget() == enemy)
                targeting[0]++;
            if (name.equals("plane") && observed[0] % 10 == 0 && !driveable.isWreck())
                System.out.println("[NpcTrace] t=" + observed[0] + " " + brief(driveable.position()) + " v " + brief(driveable.getDeltaMovement()) + " ground "
                    + level.getHeight(Heightmap.Types.MOTION_BLOCKING, driveable.getBlockX(), driveable.getBlockZ()) + " enemy " + (enemy.isAlive() ? String.format(Locale.ROOT, "%.0f", enemy.getHealth()) : "dead") + " "
                    + report[0]);
            if (++observed[0] % 300 == 0)
                System.out.println("[NpcDriver] " + name + " t=" + observed[0] + " ticking " + level.isPositionEntityTicking(driveable.blockPosition()) + " at " + brief(driveable.position()) + " path " + !npc.getNavigation().isDone() + " target "
                    + (npc.getTarget() == enemy) + " reach "
                    + (npc.getVehicle() instanceof Seat seat
                        ? seat.getDriverMeleeProperties(false).map(Object::toString).orElse("none") + "/" + seat.getDriverMeleeProperties(true).map(Object::toString).orElse("none")
                        : "-")
                    + " " + report[0]);
        });
        helper.runAfterDelay(ticks, () ->
        {
            simulate(level, centre, chunks, false);
            double from = start[0] == null ? 0D : start[0].subtract(enemy.position()).horizontalDistance();
            String state = String.format(Locale.ROOT,
                "ticks at the wheel %d, with a path %d, with the target %d, weapons loaded %d, rounds spent %s, most rounds in the air %d, enemy health %.1f of %.1f, came within %.1f of %.1f blocks, rose %.1f blocks, alive %s, wreck %s, fuel %.0f, rides %s, last %s",
                atTheWheel[0], navigating[0], targeting[0], loaded.stream().filter(stack -> !stack.isEmpty()).count(), fired[0], rounds[0], enemy.isAlive() ? enemy.getHealth() : 0F, health,
                nearest[0], from, highest[0], driveable.isAlive(), driveable.isWreck(), driveable.getFuel(), npc.getVehicle(), report[0]);
            System.out.println("[NpcDriver] " + name + ": " + state);
            helper.assertTrue(atTheWheel[0] > 0, "The NPC must sit at the wheel of the " + name + "; " + state);
            helper.assertTrue(!wrecked[0], "The NPC must not wreck the " + name + " while it fights; " + state);
            helper.assertTrue(!left[0], "The NPC must keep the " + name + " where the server simulates it; " + state);
            if (closes)
                helper.assertTrue(nearest[0] < from - 4D, "The NPC must close in on its enemy with the " + name + "; " + state);
            helper.assertTrue(!fights || fired[0] || !enemy.isAlive() || enemy.getHealth() < health, "The NPC must fight its enemy with the weapons of the " + name + "; " + state);
            helper.succeed();
        });
    }

    /** @return an enemy that stands where it is put and takes a good many hits */
    private static LivingEntity enemy(GameTestHelper helper, Vec3 at)
    {
        Mob golem = EntityType.IRON_GOLEM.create(helper.getLevel());
        if (golem == null)
            throw new IllegalStateException("Could not make the enemy");
        golem.setNoAi(true);
        golem.setPersistenceRequired();
        golem.moveTo(at.x, at.y, at.z, 0F, 0F);
        helper.getLevel().addFreshEntity(golem);
        return golem;
    }

    /** @return copies of what the driveable's weapons have loaded, slot by slot */
    private static List<ItemStack> weapons(Driveable driveable)
    {
        List<ItemStack> stacks = new ArrayList<>();
        DriveableData data = driveable.getDriveableData();
        if (data == null)
            return stacks;
        for (int slot = 0; slot < Math.min(data.getCargoInventoryStart(), data.getContainerSize()); slot++)
            stacks.add(data.getItem(slot).copy());
        return stacks;
    }

    private static boolean same(List<ItemStack> before, List<ItemStack> after)
    {
        if (before.size() != after.size())
            return false;
        for (int index = 0; index < before.size(); index++)
            if (!ItemStack.matches(before.get(index), after.get(index)))
                return false;
        return true;
    }

    /** @return rounds in the air round an entity */
    private static int rounds(ServerLevel level, Entity around)
    {
        return level.getEntitiesOfClass(Bullet.class, new AABB(around.blockPosition()).inflate(160D)).size();
    }

    private static String brief(Vec3 point)
    {
        return String.format(Locale.ROOT, "%.1f %.1f %.1f", point.x, point.y, point.z);
    }

    private static InfoType info(String shortName)
    {
        return InfoType.getInfoTypes().values().stream().filter(candidate -> candidate.getShortName().equalsIgnoreCase(shortName)).findFirst().orElse(null);
    }

    private static Item item(String shortName)
    {
        InfoType info = info(shortName);
        return info == null ? null : info.getItem();
    }

    /** @return the bundled driveable, placed with a full tank; null after failing the test without it */
    private static Driveable place(GameTestHelper helper, String shortName, Vec3 spawn)
    {
        return place(helper, shortName, spawn, true);
    }

    private static Driveable place(GameTestHelper helper, String shortName, Vec3 spawn, boolean required)
    {
        InfoType info = info(shortName);
        if (info == null || !(info.getItem() instanceof DriveableItem<?, ?> item))
        {
            helper.fail("Missing bundled driveable " + shortName);
            return null;
        }
        DriveableType type = item.getConfigType();
        // As the creative tab hands it out: a new driveable's tank is otherwise empty, and NPCs leave one without fuel alone.
        ItemStack stack = new ItemStack(item);
        DriveableData data = DriveableData.fromStack(type, stack, helper.getLevel().registryAccess());
        data.setFuelInTank(type.getFuelTankSize());
        stack = data.copyToStack(stack);
        Driveable driveable = item.spawnDriveable(helper.getLevel(), spawn.x, spawn.y + type.getYOffset(), spawn.z, 0F, null, stack);
        if (driveable == null && required)
            helper.fail("Could not place " + shortName);
        return driveable;
    }

    /** Removes what earlier batches left near the test: a free tank beside a gun is boarded first, and old rounds are still in the air. */
    private static void clear(GameTestHelper helper)
    {
        AABB area = new AABB(helper.absolutePos(new BlockPos(CENTRE, 1, CENTRE))).inflate(200D);
        for (Entity entity : helper.getLevel().getEntitiesOfClass(Entity.class, area, entity -> !(entity instanceof Player)))
            entity.discard();
    }

    private static void ground(GameTestHelper helper)
    {
        clear(helper);
        // Batches share one test position below the surface of the test world, and the water tests leave a pool there.
        for (int x = CENTRE - GROUND; x <= CENTRE + 90; x++)
        {
            for (int z = CENTRE - GROUND; z <= CENTRE + GROUND; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
                for (int y = 1; y <= 18; y++)
                    helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
            }
        }
    }

    private static double surface(ServerLevel level, int x, int z)
    {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
    }

    private static void simulate(ServerLevel level, ChunkPos centre, int chunks, boolean forced)
    {
        for (int x = -chunks; x <= chunks; x++)
            for (int z = -chunks; z <= chunks; z++)
                level.setChunkForced(centre.x + x, centre.z + z, forced);
    }
}
