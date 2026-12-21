package com.flansmodultimate.apocalyse.common.world;

import com.flansmodultimate.apocalyse.common.world.AbandonedVillageLayout.Kind;
import com.flansmodultimate.apocalyse.common.world.AbandonedVillageLayout.Plot;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.Fluids;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Builds village pieces on flat ground. The library is left out: it holds blocks only a loaded mod registers. */
class AbandonedVillagePieceTest
{
    private static final int GROUND = 64;
    private static final int X = 10;
    private static final int Z = 12;

    private final Map<BlockPos, BlockState> placed = new HashMap<>();

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    private BlockState blockAt(BlockPos pos)
    {
        return placed.getOrDefault(pos, (pos.getY() < GROUND ? Blocks.STONE : Blocks.AIR).defaultBlockState());
    }

    private WorldGenLevel flatLevel()
    {
        WorldGenLevel level = mock(WorldGenLevel.class, withSettings().stubOnly());
        ChunkAccess chunk = mock(ChunkAccess.class, withSettings().stubOnly());
        when(level.getMinBuildHeight()).thenReturn(0);
        when(level.getMaxBuildHeight()).thenReturn(256);
        when(level.getHeight(any(), anyInt(), anyInt())).thenReturn(GROUND);
        when(level.getChunk(any(BlockPos.class))).thenReturn(chunk);
        when(level.getFluidState(any())).thenReturn(Fluids.EMPTY.defaultFluidState());
        when(level.getBlockState(any())).thenAnswer(call -> blockAt(call.getArgument(0)));
        when(level.setBlock(any(), any(), anyInt())).thenAnswer(call ->
        {
            placed.put(call.<BlockPos>getArgument(0).immutable(), call.getArgument(1));
            return true;
        });
        return level;
    }

    private static AbandonedVillagePiece piece(Kind kind, Direction facing)
    {
        int depth = kind == Kind.ROAD ? 21 : kind.getDepth();
        BoundingBox box = BoundingBox.orientBox(X, 74, Z, 0, 0, 0, kind.getWidth(), kind.getHeight(), depth, facing);
        return new AbandonedVillagePiece(new Plot(kind, facing, box), GROUND, RandomSource.create(1L));
    }

    private void build(AbandonedVillagePiece piece, BoundingBox chunkBox)
    {
        piece.postProcess(flatLevel(), null, null, RandomSource.create(5L), chunkBox, new ChunkPos(0, 0), BlockPos.ZERO);
    }

    private static BoundingBox around(BoundingBox box)
    {
        return new BoundingBox(box.minX() - 2, 1, box.minZ() - 2, box.maxX() + 2, 255, box.maxZ() + 2);
    }

    @ParameterizedTest
    @EnumSource(value = Kind.class, mode = EnumSource.Mode.EXCLUDE, names = "LIBRARY")
    void piecesStandOnTheGroundAndKeepToTheirPlot(Kind kind)
    {
        for (Direction facing : Direction.Plane.HORIZONTAL)
        {
            placed.clear();
            AbandonedVillagePiece piece = piece(kind, facing);
            BoundingBox box = piece.getBoundingBox();
            build(piece, around(box));

            assertEquals(kind == Kind.WELL ? GROUND - 11 : GROUND, box.minY());
            assertTrue(placed.values().stream().anyMatch(state -> !state.isAir()));
            // Doorsteps, eaves and lamps reach one block out of the plot.
            for (BlockPos pos : placed.keySet())
                assertTrue(pos.getX() >= box.minX() - 1 && pos.getX() <= box.maxX() + 1 && pos.getZ() >= box.minZ() - 1 && pos.getZ() <= box.maxZ() + 1, facing + " " + pos);
        }
    }

    @ParameterizedTest
    @EnumSource(value = Kind.class, names = {"WELL", "ROAD", "LAMP", "GARDEN_HOUSE", "CHURCH", "HUT", "HALL", "HOUSE"})
    void aPieceCutByAChunkBorderComesOutTheSame(Kind kind)
    {
        AbandonedVillagePiece piece = piece(kind, Direction.EAST);
        BoundingBox whole = around(piece.getBoundingBox());
        build(piece, whole);
        Map<BlockPos, BlockState> expected = new HashMap<>(placed);
        placed.clear();

        int border = (whole.minX() + whole.maxX()) / 2;
        build(piece, new BoundingBox(border + 1, 1, whole.minZ(), whole.maxX(), 255, whole.maxZ()));
        build(piece, new BoundingBox(whole.minX(), 1, whole.minZ(), border, 255, whole.maxZ()));

        assertEquals(expected, placed);
    }

    @ParameterizedTest
    @EnumSource(value = Direction.class, names = {"NORTH", "SOUTH", "EAST", "WEST"})
    void theHouseHasAStepUpToItsOpenDoorAndRoofsThatRiseInwards(Direction facing)
    {
        AbandonedVillagePiece piece = piece(Kind.HOUSE, facing);
        BoundingBox box = piece.getBoundingBox();
        build(piece, around(box));

        // Where x = 2 of the front row lies in the world.
        boolean alongZ = facing.getAxis() == Direction.Axis.Z;
        BlockPos door = alongZ ? new BlockPos(box.minX() + 2, GROUND + 1, Z) : new BlockPos(X, GROUND + 1, box.minZ() + 2);
        BlockState step = blockAt(door.below().relative(facing.getOpposite()));
        BlockState roof = blockAt(door.above(3));

        assertTrue(blockAt(door).isAir());
        assertTrue(step.is(Blocks.COBBLESTONE_STAIRS));
        assertEquals(facing, step.getValue(StairBlock.FACING));
        assertTrue(roof.is(Blocks.OAK_STAIRS));
        assertEquals(facing, roof.getValue(StairBlock.FACING));
        BlockState torch = blockAt(door.above(2).relative(facing));
        assertTrue(torch.is(Blocks.WALL_TORCH));
        assertEquals(facing, torch.getValue(WallTorchBlock.FACING));
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void piecesSurviveBeingSaved(Kind kind)
    {
        AbandonedVillagePiece piece = piece(kind, Direction.WEST);
        CompoundTag tag = new CompoundTag();
        piece.addAdditionalSaveData(null, tag);
        tag.putInt("O", Direction.WEST.get2DDataValue());
        tag.putIntArray("BB", new int[]{piece.getBoundingBox().minX(), piece.getBoundingBox().minY(), piece.getBoundingBox().minZ(), piece.getBoundingBox().maxX(),
            piece.getBoundingBox().maxY(), piece.getBoundingBox().maxZ()});

        AbandonedVillagePiece loaded = new AbandonedVillagePiece(tag);
        CompoundTag again = new CompoundTag();
        loaded.addAdditionalSaveData(null, again);

        assertEquals(piece.getBoundingBox(), loaded.getBoundingBox());
        assertEquals(tag.getInt("Kind"), again.getInt("Kind"));
        assertEquals(tag.getInt("Crop"), again.getInt("Crop"));
    }
}
