package com.flansmodultimate.common.explosions;

import com.flansmodultimate.common.entity.geometry.EmplacementFrame;
import com.flansmodultimate.common.world.ProtectedBlocks;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ExplosionCraterStructureTest
{
    private static final Vec3 GRID_OFFSET = new Vec3(1000, 0, 1000);
    private static final Vec3 CENTER = new Vec3(10.5, 64.5, 10.5);
    /** A wall two blocks south of the blast, addressed in the structure's grid. */
    private static final BoundingBox WALL = new BoundingBox(1008, 62, 1012, 1012, 66, 1012);
    /** Terrain behind the wall, addressed in the world. */
    private static final BoundingBox GROUND = new BoundingBox(9, 63, 14, 11, 65, 14);
    private static final EmplacementFrame FRAME = new EmplacementFrame()
    {
        @Override
        public Vec3 worldPosition(Vec3 local) { return local.subtract(GRID_OFFSET); }

        @Override
        public Vec3 localPosition(Vec3 world) { return world.add(GRID_OFFSET); }
    };

    private final Map<BlockPos, Double> pushed = new HashMap<>();
    private Vec3 pushOrigin;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void wallBreaksInItsOwnGridAndIsPushedByTheBlocksItLoses()
    {
        ExplosionCrater crater = trace(Blocks.GLASS, true);
        List<BlockPos> broken = new ArrayList<>();
        crater.collectStructures(broken::add);

        assertFalse(broken.isEmpty());
        assertTrue(broken.stream().allMatch(WALL::isInside));
        assertTrue(broken.stream().allMatch(crater::inStructure));
        assertTrue(crater.firstHits().stream().noneMatch(WALL::isInside));

        List<BlockPos> allowed = new ArrayList<>(broken.subList(1, broken.size()));
        allowed.add(new BlockPos(10, 64, 14));
        crater.pushStructures(allowed);
        assertTrue(broken.subList(1, broken.size()).stream().allMatch(pos -> pushed.get(pos) == 1D));
        assertTrue(pushed.keySet().stream().allMatch(WALL::isInside));
        assertEquals(0D, pushOrigin.distanceTo(CENTER.add(GRID_OFFSET)), 1e-9);
    }

    @Test
    void toughWallSurvivesShieldsTheGroundBehindItAndIsStillPushed()
    {
        assertFalse(trace(Blocks.OBSIDIAN, false).firstHits().isEmpty());

        ExplosionCrater crater = trace(Blocks.OBSIDIAN, true);
        List<BlockPos> broken = new ArrayList<>();
        crater.collectStructures(broken::add);
        assertTrue(broken.isEmpty());
        assertTrue(crater.firstHits().isEmpty());
        crater.pushStructures(List.of());
        assertFalse(pushed.isEmpty());
        assertTrue(pushed.entrySet().stream().allMatch(entry -> WALL.isInside(entry.getKey()) && entry.getValue() > 0D && entry.getValue() <= 1D));
    }

    @Test
    void protectedBlocksAreLeftAlone()
    {
        BlockPos kept = trace(Blocks.AIR, false).firstHits().get(0);
        ServerLevel guarded = mock(ServerLevel.class);
        ProtectedBlocks.add((level, chunk) -> level == guarded ? kept::equals : null);

        assertTrue(ProtectedBlocks.contains(guarded, kept));
        assertFalse(ProtectedBlocks.contains(guarded, kept.above()));
        assertFalse(ProtectedBlocks.contains(mock(ServerLevel.class), kept));
        List<BlockPos> hits = trace(guarded, Blocks.AIR, false).firstHits();
        assertFalse(hits.isEmpty());
        assertFalse(hits.contains(kept));
    }

    private ExplosionCrater trace(Block wall, boolean present)
    {
        return trace(mock(ServerLevel.class), wall, present);
    }

    private ExplosionCrater trace(ServerLevel level, Block wall, boolean present)
    {
        doAnswer(call ->
        {
            BlockPos pos = call.getArgument(0);
            if (WALL.isInside(pos))
                return wall.defaultBlockState();
            return (GROUND.isInside(pos) ? Blocks.DIRT : Blocks.AIR).defaultBlockState();
        }).when(level).getBlockState(any());
        doAnswer(call -> ((BlockState) level.getBlockState(call.getArgument(0))).getFluidState()).when(level).getFluidState(any());
        List<CraterStructure> structures = present ? List.of(new CraterStructure(FRAME, WALL, this::push)) : List.of();
        return ExplosionCrater.trace(level, RandomSource.create(7L), mock(Explosion.class), new ExplosionDamageCalculator(), CENTER, 6F, 4F, structures);
    }

    private void push(Vec3 origin, Map<BlockPos, Double> borne)
    {
        pushOrigin = origin;
        pushed.putAll(borne);
    }
}
