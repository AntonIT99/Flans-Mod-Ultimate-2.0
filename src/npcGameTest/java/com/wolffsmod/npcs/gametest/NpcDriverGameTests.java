package com.wolffsmod.npcs.gametest;

import com.flansmodultimate.common.driveables.DriveableData;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.common.item.DriveableItem;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.common.types.InfoType;
import com.wolffsmod.npcs.drivers.NpcDriver;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import noppes.npcs.CustomEntities;
import noppes.npcs.entity.EntityNPCInterface;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** NPCs at the wheel of a real driveable, placed and fuelled the way its item does. Only driveables bundled in this repository are used. */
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
        Driveable vehicle = place(helper, "SdKfz251D");
        if (vehicle == null)
            return;
        simulate(level, centre, true);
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
                simulate(level, centre, false);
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
            simulate(level, centre, false);
            String state = "farthest " + farthest[0] + " blocks, ticks at the wheel " + atTheWheel[0] + ", ticks with a path " + navigating[0] + ", fuel " + vehicle.getFuel() + ", rides " + npc.getVehicle()
                + ", driver " + NpcDriver.of(npc).describe().orElse("idle");
            System.out.println("[NpcDriver] " + state);
            helper.assertTrue(farthest[0] > 4D, "A wandering NPC at the wheel must drive off with its vehicle; " + state);
            helper.succeed();
        });
    }

    /** @return the bundled driveable, placed at the centre of the ground with a full tank; null after failing the test without it */
    private static Driveable place(GameTestHelper helper, String shortName)
    {
        InfoType info = InfoType.getInfoTypes().values().stream().filter(candidate -> candidate.getShortName().equalsIgnoreCase(shortName)).findFirst().orElse(null);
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
        Vec3 spawn = helper.absoluteVec(new Vec3(CENTRE + 0.5D, 1D, CENTRE + 0.5D));
        Driveable driveable = item.spawnDriveable(helper.getLevel(), spawn.x, spawn.y + type.getYOffset(), spawn.z, 0F, null, stack);
        if (driveable == null)
            helper.fail("Could not place " + shortName);
        return driveable;
    }

    private static void ground(GameTestHelper helper)
    {
        // Batches share one test position below the surface of the test world, and the flotation tests leave a pool there.
        for (int x = CENTRE - GROUND; x <= CENTRE + GROUND; x++)
        {
            for (int z = CENTRE - GROUND; z <= CENTRE + GROUND; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
                for (int y = 1; y <= 12; y++)
                    helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
            }
        }
    }

    private static void simulate(ServerLevel level, ChunkPos centre, boolean forced)
    {
        for (int x = -SIMULATED_CHUNKS; x <= SIMULATED_CHUNKS; x++)
            for (int z = -SIMULATED_CHUNKS; z <= SIMULATED_CHUNKS; z++)
                level.setChunkForced(centre.x + x, centre.z + z, forced);
    }
}
