package com.flansmodultimate.apocalyse.common.world;

import com.flansmodultimate.FlansModBlocks;
import com.flansmodultimate.apocalyse.common.util.ApocalypseLoot;
import com.flansmodultimate.common.block.entity.ItemHolderBlockEntity;
import org.jetbrains.annotations.NotNull;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;

/**
 * One building, field, lamp, well or road of an abandoned village, block for block as in 1.12.2
 * ({@code StructureAbandonedVillagePieces}).
 *
 * <p>
 * Coordinates are local to the piece: x runs along the road, z away from it and y up from the floor. Block states are
 * given as for a piece facing north, so {@link Direction#NORTH} leads into the building, and are turned with it. The
 * 1.12.2 pieces mixed up their stair and torch directions; here they point the way they were meant to.
 * </p>
 */
public class AbandonedVillagePiece extends StructurePiece
{
    public static final StructurePieceType PIECE_TYPE = (StructurePieceType.ContextlessType) AbandonedVillagePiece::new;

    private static final String NBT_KIND = "Kind";
    private static final String NBT_CROP = "Crop";
    /** The well reaches this far below the ground, the other pieces start on it. */
    private static final int WELL_DEPTH = 11;
    /** One in this many field rows still has a plant in it. */
    private static final int SURVIVING_CROP_RARITY = 50;

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState COBBLE = Blocks.COBBLESTONE.defaultBlockState();
    private static final BlockState PLANKS = Blocks.OAK_PLANKS.defaultBlockState();
    private static final BlockState LOG = Blocks.OAK_LOG.defaultBlockState();
    private static final BlockState FENCE = Blocks.OAK_FENCE.defaultBlockState();
    private static final BlockState DIRT = Blocks.DIRT.defaultBlockState();
    private static final BlockState FARMLAND = Blocks.FARMLAND.defaultBlockState();
    private static final BlockState GRAVEL = Blocks.GRAVEL.defaultBlockState();
    private static final BlockState SLAB = Blocks.SMOOTH_STONE_SLAB.defaultBlockState();
    private static final BlockState DOUBLE_SLAB = SLAB.setValue(SlabBlock.TYPE, SlabType.DOUBLE);

    /**
     * How many blocks have fallen off the top of each column, by z and then x. The count starts at the top of the
     * piece, so the first few of them are mostly air.
     */
    private static final int[][] CHURCH_DAMAGE = {{3, 3, 0, 0, 0}, {4, 0, 0, 0, 0}, {6, 3, 0, 0, 0}, {8, 9, 3, 0, 0}, {9, 9, 6, 0, 0}, {10, 9, 0, 0, 0}, {10, 9, 9, 0, 0}, {10, 9, 9, 0, 0},
        {10, 9, 9, 0, 0}};
    private static final int[][] SMITHY_DAMAGE = {{0, 0, 0, 0, 0, 0, 4, 4, 4, 4}, {0, 0, 0, 0, 0, 0, 0, 4, 4, 4}, {0, 0, 0, 0, 0, 0, 0, 0, 4, 4}};

    private final AbandonedVillageLayout.Kind kind;
    private final int crop;

    public AbandonedVillagePiece(AbandonedVillageLayout.Plot plot, int groundLevel, RandomSource random)
    {
        super(PIECE_TYPE, 0, onGround(plot, groundLevel));
        setOrientation(plot.facing());
        kind = plot.kind();
        crop = random.nextInt(5);
    }

    public AbandonedVillagePiece(CompoundTag tag)
    {
        super(PIECE_TYPE, tag);
        AbandonedVillageLayout.Kind[] kinds = AbandonedVillageLayout.Kind.values();
        kind = kinds[Mth.clamp(tag.getInt(NBT_KIND), 0, kinds.length - 1)];
        crop = tag.getInt(NBT_CROP);
    }

    @Override
    protected void addAdditionalSaveData(@NotNull StructurePieceSerializationContext context, @NotNull CompoundTag tag)
    {
        tag.putInt(NBT_KIND, kind.ordinal());
        tag.putInt(NBT_CROP, crop);
    }

    private static BoundingBox onGround(AbandonedVillageLayout.Plot plot, int groundLevel)
    {
        int bottom = plot.kind() == AbandonedVillageLayout.Kind.WELL ? groundLevel - WELL_DEPTH : groundLevel;
        return plot.box().moved(0, bottom - plot.box().minY(), 0);
    }

    @Override
    public void postProcess(@NotNull WorldGenLevel level, @NotNull StructureManager structureManager, @NotNull ChunkGenerator generator, @NotNull RandomSource random,
        @NotNull BoundingBox chunkBox, @NotNull ChunkPos chunkPos, @NotNull BlockPos pos)
    {
        Site site = new Site(level, chunkBox);
        switch (kind)
        {
            case WELL -> buildWell(site);
            case ROAD -> buildRoad(site);
            case LAMP -> buildLamp(site);
            case GARDEN_HOUSE -> buildGardenHouse(site);
            case CHURCH -> buildChurch(site);
            case LIBRARY -> buildLibrary(site, random);
            case HUT -> buildHut(site);
            case HALL -> buildHall(site);
            case LARGE_FIELD, FIELD -> buildField(site, random);
            case SMITHY -> buildSmithy(site, random);
            case HOUSE -> buildHouse(site);
        }
    }

    // The well has run dry but for the last of the water at the bottom.
    private static void buildWell(Site site)
    {
        site.fill(1, 0, 1, 4, 12, 4, COBBLE);
        site.fill(2, 1, 2, 3, 12, 3, AIR);
        site.set(Blocks.WATER.defaultBlockState(), 2, 1, 2);
        site.set(FENCE, 1, 13, 1);
        site.fill(4, 13, 1, 4, 14, 1, FENCE);
        site.set(FENCE, 4, 13, 4);
        for (int z = 0; z <= 5; z++)
        {
            for (int x = 0; x <= 5; x++)
            {
                if (x != 0 && x != 5 && z != 0 && z != 5)
                    continue;
                site.set(GRAVEL, x, 11, z);
                site.clearUpwards(x, 12, z);
            }
        }
    }

    // A road follows the ground instead of lying flat.
    private void buildRoad(Site site)
    {
        for (int x = Math.max(boundingBox.minX(), site.chunkBox.minX()); x <= Math.min(boundingBox.maxX(), site.chunkBox.maxX()); x++)
        {
            for (int z = Math.max(boundingBox.minZ(), site.chunkBox.minZ()); z <= Math.min(boundingBox.maxZ(), site.chunkBox.maxZ()); z++)
            {
                BlockPos surface = new BlockPos(x, site.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
                if (surface.getY() <= site.level.getMinBuildHeight() + 1)
                    continue;
                site.level.setBlock(surface, GRAVEL, Block.UPDATE_CLIENTS);
                site.level.setBlock(surface.below(), COBBLE, Block.UPDATE_CLIENTS);
            }
        }
    }

    private static void buildLamp(Site site)
    {
        site.fill(0, 0, 0, 2, 3, 1, AIR);
        site.fill(1, 0, 0, 1, 2, 0, FENCE);
        site.set(Blocks.BLACK_WOOL.defaultBlockState(), 1, 3, 0);
        site.set(torch(Direction.EAST), 2, 3, 0);
        site.set(torch(Direction.NORTH), 1, 3, 1);
        site.set(torch(Direction.WEST), 0, 3, 0);
        site.set(torch(Direction.SOUTH), 1, 3, -1);
    }

    // Only the lower courses of the walls are left.
    private static void buildGardenHouse(Site site)
    {
        site.fill(0, 0, 0, 4, 0, 4, COBBLE);
        site.fill(0, 1, 0, 0, 2, 0, COBBLE);
        site.fill(4, 1, 0, 4, 3, 0, COBBLE);
        site.set(COBBLE, 0, 1, 4);
        site.fill(4, 1, 4, 4, 2, 4, COBBLE);
        site.fill(0, 1, 1, 0, 1, 3, PLANKS);
        site.fill(4, 1, 1, 4, 1, 2, PLANKS);
        site.doorstep(2);
        site.fill(1, 1, 1, 3, 3, 3, AIR);
        site.settle(0, 4, 0, 4, 6, COBBLE);
    }

    private static void buildHut(Site site)
    {
        site.fill(1, 1, 1, 3, 5, 4, AIR);
        site.fill(0, 0, 0, 3, 0, 4, COBBLE);
        site.fill(1, 0, 1, 2, 0, 3, DIRT);
        site.set(LOG, 1, 1, 0);
        site.settle(0, 3, 0, 4, 6, COBBLE);
    }

    private void buildChurch(Site site)
    {
        site.fill(1, 1, 1, 3, 3, 7, AIR);
        site.fill(1, 5, 1, 3, 9, 3, AIR);
        site.fill(1, 0, 0, 3, 0, 8, COBBLE);
        site.fill(1, 1, 0, 3, 10, 0, COBBLE);
        site.fill(0, 1, 1, 0, 10, 3, COBBLE);
        site.fill(4, 1, 1, 4, 10, 3, COBBLE);
        site.fill(0, 0, 4, 0, 4, 7, COBBLE);
        site.fill(4, 0, 4, 4, 4, 7, COBBLE);
        site.fill(1, 1, 8, 3, 4, 8, COBBLE);
        site.fill(1, 5, 4, 3, 10, 4, COBBLE);
        site.fill(1, 5, 5, 3, 5, 7, COBBLE);
        site.fill(0, 9, 0, 4, 9, 4, COBBLE);
        site.fill(0, 4, 0, 4, 4, 4, COBBLE);
        site.set(COBBLE, 0, 11, 2);
        site.set(COBBLE, 4, 11, 2);
        site.set(COBBLE, 2, 11, 0);
        site.set(COBBLE, 2, 11, 4);
        // Windows, two high in the tower and single in the nave.
        for (int x = 0; x <= 4; x += 4)
        {
            site.fill(x, 2, 2, x, 3, 2, AIR);
            site.fill(x, 6, 2, x, 7, 2, AIR);
            site.set(AIR, x, 3, 6);
        }
        site.fill(2, 6, 0, 2, 7, 0, AIR);
        site.fill(2, 6, 4, 2, 7, 4, AIR);
        site.set(AIR, 2, 3, 8);
        // The altar.
        site.fill(1, 1, 7, 3, 1, 7, COBBLE);
        site.set(COBBLE, 1, 1, 6);
        site.set(COBBLE, 3, 1, 6);
        site.set(cobbleStairs(Direction.NORTH), 1, 1, 5);
        site.set(cobbleStairs(Direction.NORTH), 2, 1, 6);
        site.set(cobbleStairs(Direction.NORTH), 3, 1, 5);
        site.set(cobbleStairs(Direction.WEST), 1, 2, 7);
        site.set(cobbleStairs(Direction.EAST), 3, 2, 7);
        site.fill(2, 1, 0, 2, 2, 0, AIR);
        site.doorstep(2);
        site.settle(0, 4, 0, 8, 12, COBBLE);
        site.collapse(CHURCH_DAMAGE);
    }

    // Beds two wide, with a log or a ditch that has dried out between them.
    private void buildField(Site site, RandomSource random)
    {
        int maxX = kind.getWidth() - 1;
        site.fill(0, 1, 0, maxX, 4, 8, AIR);
        site.fill(0, 0, 0, maxX, 0, 8, LOG);
        for (int x = 1; x < maxX; x += 3)
            site.fill(x, 0, 1, x + 1, 0, 7, FARMLAND);
        for (int x = 3; x < maxX; x += 6)
            site.fill(x, 0, 1, x, 0, 7, AIR);
        for (int z = 1; z <= 7; z++)
        {
            if (random.nextInt(SURVIVING_CROP_RARITY) != 0)
                continue;
            int x = 1 + random.nextInt(maxX - 1);
            if (x % 3 != 0)
                site.set(survivingCrop().getStateForAge(Mth.nextInt(random, 2, 7)), x, 1, z);
        }
        site.settle(0, maxX, 0, 8, 4, DIRT);
    }

    private CropBlock survivingCrop()
    {
        return (CropBlock) switch (crop)
        {
            case 0 -> Blocks.CARROTS;
            case 1 -> Blocks.POTATOES;
            default -> Blocks.WHEAT;
        };
    }

    private static void buildHall(Site site)
    {
        site.fill(1, 1, 1, 7, 4, 4, AIR);
        site.fill(2, 1, 6, 8, 4, 10, AIR);
        // The yard behind the building.
        site.fill(2, 0, 6, 8, 0, 10, DIRT);
        site.set(COBBLE, 6, 0, 6);
        site.fill(2, 1, 6, 2, 1, 10, FENCE);
        site.fill(8, 1, 6, 8, 1, 10, FENCE);
        site.fill(3, 1, 10, 7, 1, 10, FENCE);
        site.fill(1, 0, 1, 7, 0, 4, PLANKS);
        site.fill(0, 0, 0, 0, 3, 5, COBBLE);
        site.fill(8, 0, 0, 8, 3, 5, COBBLE);
        site.fill(1, 0, 0, 7, 1, 0, COBBLE);
        site.fill(1, 0, 5, 7, 1, 5, COBBLE);
        site.fill(1, 2, 0, 7, 3, 0, PLANKS);
        site.fill(1, 2, 5, 7, 3, 5, PLANKS);
        site.fill(0, 4, 1, 8, 4, 1, PLANKS);
        site.fill(0, 4, 4, 8, 4, 4, PLANKS);
        site.fill(0, 5, 2, 8, 5, 3, PLANKS);
        gabledRoof(site, 4);
        for (int x = 0; x <= 8; x += 8)
        {
            site.fill(x, 4, 2, x, 4, 3, PLANKS);
            site.set(LOG, x, 2, 1);
            site.fill(x, 2, 2, x, 2, 3, AIR);
            site.set(LOG, x, 2, 4);
        }
        site.fill(2, 2, 5, 3, 2, 5, AIR);
        site.set(AIR, 5, 2, 0);
        tableAndBenches(site, 3);
        site.fill(5, 0, 1, 7, 0, 3, DOUBLE_SLAB);
        site.fill(6, 1, 1, 6, 1, 2, DOUBLE_SLAB);
        site.fill(2, 1, 0, 2, 2, 0, AIR);
        site.set(torch(Direction.NORTH), 2, 3, 1);
        site.doorstep(2);
        site.fill(6, 1, 5, 6, 2, 5, AIR);
        site.set(torch(Direction.SOUTH), 6, 3, 4);
        site.settle(0, 8, 0, 4, 7, COBBLE);
    }

    private static void buildLibrary(Site site, RandomSource random)
    {
        site.fill(1, 1, 1, 7, 5, 4, AIR);
        site.fill(0, 0, 0, 8, 0, 5, COBBLE);
        site.fill(0, 5, 0, 8, 5, 5, COBBLE);
        site.fill(0, 6, 1, 8, 6, 4, COBBLE);
        site.fill(0, 7, 2, 8, 7, 3, COBBLE);
        gabledRoof(site, 6);
        site.fill(0, 1, 0, 0, 1, 5, COBBLE);
        site.fill(1, 1, 5, 8, 1, 5, COBBLE);
        site.fill(8, 1, 0, 8, 1, 4, COBBLE);
        site.fill(2, 1, 0, 7, 1, 0, COBBLE);
        for (int x = 0; x <= 8; x += 8)
        {
            site.fill(x, 2, 0, x, 4, 0, COBBLE);
            site.fill(x, 2, 5, x, 4, 5, COBBLE);
            site.fill(x, 2, 1, x, 4, 4, PLANKS);
            site.fill(x, 2, 2, x, 3, 3, FENCE);
        }
        site.fill(1, 2, 5, 7, 4, 5, PLANKS);
        site.fill(1, 2, 0, 7, 4, 0, PLANKS);
        site.fill(4, 2, 0, 6, 3, 0, FENCE);
        site.fill(2, 2, 5, 3, 2, 5, FENCE);
        site.fill(5, 2, 5, 6, 2, 5, FENCE);
        site.fill(1, 4, 1, 7, 4, 1, PLANKS);
        site.fill(1, 4, 4, 7, 4, 4, PLANKS);
        site.fill(1, 3, 4, 2, 3, 4, Blocks.BOOKSHELF.defaultBlockState());
        site.set(PLANKS, 7, 1, 4);
        ApocalypseLoot.randomWeaponBox(random).ifPresent(box -> site.set(box.defaultBlockState(), 1, 1, 4));
        Block workbench = random.nextBoolean() ? FlansModBlocks.gunWorkbench.get() : FlansModBlocks.vehicleCraftingTable.get();
        site.set(workbench.defaultBlockState(), 7, 1, 3);
        site.set(Blocks.CRAFTING_TABLE.defaultBlockState(), 7, 1, 1);
        site.set(PLANKS, 3, 1, 4);
        site.chest(random, 2, 1, 4);
        site.skeleton(random, 5, 1, 4);
        site.fill(1, 1, 0, 1, 2, 0, AIR);
        site.doorstep(1);
        site.settle(0, 8, 0, 5, 9, COBBLE);
    }

    private static void buildSmithy(Site site, RandomSource random)
    {
        site.fill(0, 1, 0, 9, 4, 6, AIR);
        site.fill(0, 0, 0, 9, 0, 6, COBBLE);
        site.fill(0, 4, 0, 9, 4, 6, COBBLE);
        site.fill(0, 5, 0, 9, 5, 6, SLAB);
        site.fill(1, 5, 1, 8, 5, 5, AIR);
        site.fill(0, 1, 0, 0, 4, 0, LOG);
        site.set(PLANKS, 1, 1, 0);
        site.fill(3, 1, 0, 3, 4, 0, LOG);
        site.fill(0, 1, 6, 0, 4, 6, LOG);
        // What is left of the walls.
        site.fill(0, 1, 3, 0, 1, 5, PLANKS);
        site.set(PLANKS, 0, 2, 5);
        site.fill(1, 1, 6, 5, 1, 6, PLANKS);
        site.set(PLANKS, 1, 2, 6);
        site.set(PLANKS, 3, 2, 6);
        site.set(PLANKS, 1, 3, 6);
        site.fill(5, 1, 0, 5, 3, 0, FENCE);
        site.fill(9, 1, 0, 9, 3, 0, FENCE);
        // The forge, long since gone cold.
        site.fill(6, 1, 4, 9, 4, 6, COBBLE);
        site.fill(7, 1, 5, 8, 1, 5, AIR);
        site.fill(9, 2, 4, 9, 2, 5, Blocks.IRON_BARS.defaultBlockState());
        site.fill(7, 2, 4, 8, 2, 5, AIR);
        site.set(COBBLE, 6, 1, 3);
        site.fill(6, 2, 3, 6, 3, 3, Blocks.FURNACE.defaultBlockState().setValue(AbstractFurnaceBlock.FACING, Direction.SOUTH));
        site.set(DOUBLE_SLAB, 8, 1, 1);
        tableAndBenches(site, 4);
        site.chest(random, 5, 1, 5);
        for (int x = 6; x <= 8; x++)
            site.doorstep(x);
        site.settle(0, 9, 0, 6, 6, COBBLE);
        site.collapse(SMITHY_DAMAGE);
    }

    // An L-shaped house: a front wing along the road and a rear wing with its own roof.
    private static void buildHouse(Site site)
    {
        site.fill(1, 1, 1, 7, 4, 4, AIR);
        site.fill(2, 1, 6, 8, 4, 10, AIR);
        site.fill(2, 0, 5, 8, 0, 10, PLANKS);
        site.fill(1, 0, 1, 7, 0, 4, PLANKS);
        site.fill(0, 0, 0, 0, 3, 5, COBBLE);
        site.fill(8, 0, 0, 8, 3, 10, COBBLE);
        site.fill(1, 0, 0, 7, 2, 0, COBBLE);
        site.fill(1, 0, 5, 2, 1, 5, COBBLE);
        site.fill(2, 0, 6, 2, 3, 10, COBBLE);
        site.fill(3, 0, 10, 7, 3, 10, COBBLE);
        site.fill(1, 2, 0, 7, 3, 0, PLANKS);
        site.fill(1, 2, 5, 2, 3, 5, PLANKS);
        site.fill(0, 4, 1, 8, 4, 1, PLANKS);
        site.fill(0, 4, 4, 3, 4, 4, PLANKS);
        site.fill(0, 5, 2, 8, 5, 3, PLANKS);
        site.fill(0, 4, 2, 0, 4, 3, PLANKS);
        site.fill(8, 4, 2, 8, 4, 4, PLANKS);
        houseRoof(site);
        houseWindows(site);
        site.fill(2, 1, 0, 2, 2, 0, AIR);
        site.set(torch(Direction.NORTH), 2, 3, 1);
        site.fill(1, 0, -1, 3, 2, -1, AIR);
        site.doorstep(2);
        site.settle(0, 8, 0, 4, 7, COBBLE);
        site.settle(2, 8, 5, 10, 7, COBBLE);
    }

    private static void houseRoof(Site site)
    {
        for (int row = -1; row <= 2; row++)
        {
            for (int x = 0; x <= 8; x++)
            {
                site.set(oakStairs(Direction.NORTH), x, 4 + row, row);
                // The rear slope stops where the roof of the rear wing begins.
                if ((row > -1 || x <= 1) && (row > 0 || x <= 3) && (row > 1 || x <= 4 || x >= 6))
                    site.set(oakStairs(Direction.SOUTH), x, 4 + row, 5 - row);
            }
        }
        site.fill(3, 4, 5, 3, 4, 10, PLANKS);
        site.fill(7, 4, 2, 7, 4, 10, PLANKS);
        site.fill(4, 5, 4, 4, 5, 10, PLANKS);
        site.fill(6, 5, 4, 6, 5, 10, PLANKS);
        site.fill(5, 6, 3, 5, 6, 10, PLANKS);
        for (int x = 4; x >= 1; x--)
        {
            site.set(PLANKS, x, 2 + x, 7 - x);
            site.fill(x, 2 + x, 8 - x, x, 2 + x, 10, oakStairs(Direction.EAST));
        }
        site.set(PLANKS, 6, 6, 3);
        site.set(PLANKS, 7, 5, 4);
        site.set(oakStairs(Direction.WEST), 6, 6, 4);
        for (int x = 6; x <= 8; x++)
            site.fill(x, 12 - x, 5, x, 12 - x, 10, oakStairs(Direction.WEST));
    }

    private static void houseWindows(Site site)
    {
        site.set(LOG, 0, 2, 1);
        site.fill(0, 2, 2, 0, 2, 3, AIR);
        site.set(LOG, 0, 2, 4);
        site.set(LOG, 4, 2, 0);
        site.set(AIR, 5, 2, 0);
        site.set(LOG, 6, 2, 0);
        site.set(LOG, 8, 2, 1);
        site.fill(8, 2, 2, 8, 2, 3, AIR);
        site.set(LOG, 8, 2, 4);
        site.set(PLANKS, 8, 2, 5);
        for (int x = 2; x <= 8; x += 6)
        {
            site.set(LOG, x, 2, 6);
            site.fill(x, 2, 7, x, 2, 8, AIR);
            site.set(LOG, x, 2, 9);
        }
        site.set(LOG, 4, 4, 10);
        site.set(AIR, 5, 4, 10);
        site.set(LOG, 6, 4, 10);
        site.set(PLANKS, 5, 5, 10);
    }

    /** A roof nine wide that rises from the eaves over both long sides of a building six deep. */
    private static void gabledRoof(Site site, int eaves)
    {
        for (int row = -1; row <= 2; row++)
        {
            site.fill(0, eaves + row, row, 8, eaves + row, row, oakStairs(Direction.NORTH));
            site.fill(0, eaves + row, 5 - row, 8, eaves + row, 5 - row, oakStairs(Direction.SOUTH));
        }
    }

    private static void tableAndBenches(Site site, int z)
    {
        site.set(FENCE, 2, 1, z);
        site.set(Blocks.OAK_PRESSURE_PLATE.defaultBlockState(), 2, 2, z);
        site.set(PLANKS, 1, 1, z + 1);
        site.set(oakStairs(Direction.NORTH), 2, 1, z + 1);
        site.set(oakStairs(Direction.WEST), 1, 1, z);
    }

    private static BlockState oakStairs(Direction facing)
    {
        return Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, facing);
    }

    private static BlockState cobbleStairs(Direction facing)
    {
        return Blocks.COBBLESTONE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, facing);
    }

    private static BlockState torch(Direction facing)
    {
        return Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, facing);
    }

    /** The part of this piece that lies in the chunk being decorated. */
    private final class Site
    {
        private final WorldGenLevel level;
        private final BoundingBox chunkBox;

        private Site(WorldGenLevel level, BoundingBox chunkBox)
        {
            this.level = level;
            this.chunkBox = chunkBox;
        }

        private void set(BlockState state, int x, int y, int z)
        {
            placeBlock(level, state, x, y, z, chunkBox);
        }

        private void fill(int minX, int minY, int minZ, int maxX, int maxY, int maxZ, BlockState state)
        {
            generateBox(level, chunkBox, minX, minY, minZ, maxX, maxY, maxZ, state, state, false);
        }

        private void clearUpwards(int x, int y, int z)
        {
            BlockPos.MutableBlockPos pos = getWorldPos(x, y, z);
            if (!chunkBox.isInside(pos))
                return;
            while (pos.getY() < level.getMaxBuildHeight() && !level.getBlockState(pos).isAir())
            {
                level.setBlock(pos, AIR, Block.UPDATE_CLIENTS);
                pos.move(Direction.UP);
            }
        }

        /** Clears the terrain from {@code height} up and carries the floor down to the ground. */
        private void settle(int minX, int maxX, int minZ, int maxZ, int height, BlockState foundation)
        {
            for (int z = minZ; z <= maxZ; z++)
            {
                for (int x = minX; x <= maxX; x++)
                {
                    clearUpwards(x, height, z);
                    fillColumnDown(level, foundation, x, -1, z, chunkBox);
                }
            }
        }

        private void collapse(int[][] damage)
        {
            int top = boundingBox.getYSpan() - 1;
            for (int z = 0; z < damage.length; z++)
            {
                for (int x = 0; x < damage[z].length; x++)
                    fill(x, top - damage[z][x] + 1, z, x, top, z, AIR);
            }
        }

        /** A step up to a door, unless the ground outside is already level with the floor. */
        private void doorstep(int x)
        {
            if (getBlock(level, x, 0, -1, chunkBox).isAir() && !getBlock(level, x, -1, -1, chunkBox).isAir())
                set(cobbleStairs(Direction.NORTH), x, 0, -1);
        }

        private void chest(RandomSource random, int x, int y, int z)
        {
            set(Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.SOUTH), x, y, z);
            BlockPos pos = getWorldPos(x, y, z);
            if (chunkBox.isInside(pos) && level.getBlockEntity(pos) instanceof Container container)
                ApocalypseLoot.fillVillageChest(random, container);
        }

        /** A skeleton slumped against the back wall, still holding what it died with. */
        private void skeleton(RandomSource random, int x, int y, int z)
        {
            BlockPos pos = getWorldPos(x, y, z);
            if (!chunkBox.isInside(pos))
                return;
            // Item holders face the way their placer looked, here towards the wall, and do not turn with the piece.
            Direction wall = getRotation().rotate(getMirror().mirror(Direction.NORTH));
            ApocalypseWorldgen.flanBlock("flanskeleton2").ifPresent(block ->
            {
                level.setBlock(pos, block.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, wall), Block.UPDATE_CLIENTS);
                if (level.getBlockEntity(pos) instanceof ItemHolderBlockEntity holder)
                    holder.setStack(ApocalypseLoot.itemHolderLoot(random, false));
            });
        }
    }
}
