package com.wolffsmod.npcs.gametest;

import com.wolffsmod.npcs.model.FlanModelEntities;
import com.wolffsmod.npcs.model.FlanModelEntityType;
import com.wolffsmod.npcs.sim.NpcFlight;
import com.wolffsmod.npcs.sim.NpcTuning;
import com.wolffsmod.npcs.sim.NpcVehicleState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import noppes.npcs.CustomEntities;
import noppes.npcs.entity.EntityCustomNpc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;

/** Flies NPCs showing aircraft models through the real Custom NPCs movement. */
@SuppressWarnings("java:S2187") // Minecraft discovers @GameTest methods; these are not JUnit tests.
@GameTestHolder("flansmodultimate")
@PrefixGameTestTemplate(false)
public class NpcPlaneFlightGameTests
{
    /** Chunks round the test kept simulated, as a player's simulation distance keeps them; small enough that combat turns overrun it. */
    private static final int SIMULATED_CHUNKS = 6;
    private static final int FLIGHT_TICKS = 600;

    /**
     * A jet fighting a ground target speeds up into turns wider than the area the server simulates, beyond which it used to
     * stop dead in the air. It has to turn back in time instead, and keep flying.
     */
    @GameTest(template = "npc_empty", batch = "npc_plane_simulated_area", timeoutTicks = FLIGHT_TICKS + 100)
    public static void fastPlaneStaysWhereTheServerSimulatesIt(GameTestHelper helper)
    {
        FlanModelEntityType jet = FlanModelEntities.getEntityTypes().stream().filter(type -> type.getShortName().equalsIgnoreCase("modernwarfare_f22")).findFirst().orElse(null);
        helper.assertTrue(jet != null, "The Modern Warfare F-22 must be registered as an NPC model");
        ServerLevel level = helper.getLevel();
        ChunkPos centre = new ChunkPos(helper.absolutePos(BlockPos.ZERO));
        simulate(level, centre, true);
        // The test area lies below the surface of the test world, so the aircraft starts well above the ground there.
        var npc = helper.spawn(CustomEntities.entityCustomNpc, 1, 1, 1);
        ((EntityCustomNpc) npc).modelData.setEntity(BuiltInRegistries.ENTITY_TYPE.getKey(jet));
        npc.ais.movementType = 1;
        npc.updateAI = true;
        NpcTuning.of(npc).set(NpcTuning.Value.FLIGHT_TYPE, NpcTuning.Flight.PLANE.ordinal());
        npc.teleportTo(npc.getX(), surface(level, npc.getBlockX(), npc.getBlockZ()) + 40D, npc.getZ());
        npc.ais.setStartPos(npc.blockPosition());
        var enemy = helper.spawn(CustomEntities.entityCustomNpc, 1, 1, 1);
        enemy.setNoAi(true);
        enemy.setInvulnerable(true);
        enemy.teleportTo(enemy.getX(), surface(level, enemy.getBlockX(), enemy.getBlockZ()), enemy.getZ());
        double[] fastest = {0D};
        helper.onEachTick(() ->
        {
            if (!npc.isAlive())
                return;
            npc.setTarget(enemy);
            fastest[0] = Math.max(fastest[0], NpcVehicleState.of(npc).getFlight().getFlownSpeed());
            if (!level.isPositionEntityTicking(npc.blockPosition()))
            {
                simulate(level, centre, false);
                throw new GameTestAssertException("The plane left the simulated area at " + npc.blockPosition() + " in state " + NpcVehicleState.of(npc).getFlight().state(npc));
            }
        });
        helper.runAfterDelay(FLIGHT_TICKS, () ->
        {
            simulate(level, centre, false);
            helper.assertTrue(NpcFlight.type(npc) == NpcTuning.Flight.PLANE, "The NPC must fly as a plane");
            // Faster than the cruise its turns are slowed to, so the plane really made its combat turns.
            helper.assertTrue(fastest[0] > 1.5D, "The plane must speed up to fight, but flew at most " + fastest[0] + " blocks a tick");
            helper.succeed();
        });
    }

    private static double surface(ServerLevel level, int x, int z)
    {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
    }

    private static void simulate(ServerLevel level, ChunkPos centre, boolean forced)
    {
        for (int x = -SIMULATED_CHUNKS; x <= SIMULATED_CHUNKS; x++)
            for (int z = -SIMULATED_CHUNKS; z <= SIMULATED_CHUNKS; z++)
                level.setChunkForced(centre.x + x, centre.z + z, forced);
    }
}
