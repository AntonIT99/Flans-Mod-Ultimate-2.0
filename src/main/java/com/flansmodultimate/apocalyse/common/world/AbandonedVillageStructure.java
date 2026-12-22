package com.flansmodultimate.apocalyse.common.world;

import com.flansmodultimate.config.ModApocalypseConfig;
import com.mojang.serialization.MapCodec;
import org.jetbrains.annotations.NotNull;

import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;

import java.util.List;
import java.util.Optional;

/**
 * The 1.12.2 abandoned village of the canyon and the desert. Its structure set keeps the old spacing, separation and
 * salt, and its biome tag the old biomes.
 */
public class AbandonedVillageStructure extends Structure
{
    public static final MapCodec<AbandonedVillageStructure> CODEC = simpleCodec(AbandonedVillageStructure::new);
    public static final StructureType<AbandonedVillageStructure> STRUCTURE_TYPE = () -> CODEC;

    /** Any height will do: the Apocalypse biomes do not change with depth. */
    private static final int BIOME_SAMPLE_Y = 64;
    private static final int BIOME_MARGIN = 4;
    /** Leaves room for the well below the lowest ground a village may stand on. */
    private static final int MIN_GROUND_ABOVE_BOTTOM = 16;

    public AbandonedVillageStructure(StructureSettings settings)
    {
        super(settings);
    }

    @Override
    @NotNull
    public Optional<GenerationStub> findGenerationPoint(@NotNull GenerationContext context)
    {
        if (!ModApocalypseConfig.apocalypseWorldgenEnabled() || !ModApocalypseConfig.apocalypseDimensionEnabled() || !ModApocalypseConfig.apocalypseVillagesEnabled())
            return Optional.empty();

        ChunkPos chunk = context.chunkPos();
        BlockPos centre = new BlockPos(chunk.getMiddleBlockX(), BIOME_SAMPLE_Y, chunk.getMiddleBlockZ());
        if (!isVillageBiome(context, centre.getX(), centre.getZ()))
            return Optional.empty();

        List<AbandonedVillageLayout.Plot> plots = AbandonedVillageLayout.plan(context.random(), chunk.getMinBlockX() + 2, chunk.getMinBlockZ() + 2, box -> isVillageGround(context, box));
        if (plots.isEmpty())
            return Optional.empty();
        return Optional.of(new GenerationStub(centre, pieces -> addPieces(pieces, plots, context)));
    }

    private static void addPieces(StructurePiecesBuilder pieces, List<AbandonedVillageLayout.Plot> plots, GenerationContext context)
    {
        int lowest = context.heightAccessor().getMinBuildHeight() + MIN_GROUND_ABOVE_BOTTOM;
        for (AbandonedVillageLayout.Plot plot : plots)
        {
            int ground = Math.max(lowest, groundLevel(context, plot.box()));
            pieces.addPiece(new AbandonedVillagePiece(plot, ground, context.random()));
        }
    }

    /**
     * The average level of the first free block over a plot. 1.12.2 averaged whichever part of the plot generated
     * first; asking the terrain noise instead gives every chunk of a building the same answer.
     */
    private static int groundLevel(GenerationContext context, BoundingBox box)
    {
        int sum = 0;
        int samples = 0;
        for (int i = 0; i <= 2; i++)
        {
            for (int k = 0; k <= 2; k++)
            {
                int x = box.minX() + (box.getXSpan() - 1) * i / 2;
                int z = box.minZ() + (box.getZSpan() - 1) * k / 2;
                sum += context.chunkGenerator().getFirstFreeHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());
                samples++;
            }
        }
        return Math.floorDiv(sum, samples);
    }

    /** Whether nothing but village biomes surrounds a plot, so that no building spills over into other terrain. */
    private static boolean isVillageGround(GenerationContext context, BoundingBox box)
    {
        int reach = (Math.max(box.getXSpan(), box.getZSpan()) - 1) / 2 + BIOME_MARGIN;
        int centreX = (box.minX() + box.maxX()) / 2;
        int centreZ = (box.minZ() + box.maxZ()) / 2;
        for (int x = centreX - reach; x <= centreX + reach; x += QuartPos.SIZE)
        {
            for (int z = centreZ - reach; z <= centreZ + reach; z += QuartPos.SIZE)
            {
                if (!isVillageBiome(context, x, z))
                    return false;
            }
        }
        return true;
    }

    private static boolean isVillageBiome(GenerationContext context, int x, int z)
    {
        return context.validBiome().test(context.biomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(BIOME_SAMPLE_Y), QuartPos.fromBlock(z), context.randomState().sampler()));
    }

    @Override
    @NotNull
    public StructureType<?> type()
    {
        return STRUCTURE_TYPE;
    }
}
