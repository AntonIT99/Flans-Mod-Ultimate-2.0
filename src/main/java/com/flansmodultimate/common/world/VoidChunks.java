package com.flansmodultimate.common.world;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.levelgen.structure.StructureStart;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/**
 * Knows the dimensions whose generator makes nothing but void, such as an orbit. Their empty chunks are not written to the disk, or
 * every flight through them would fill it: Minecraft saves each chunk it has made, and even an empty one takes 4 KB.
 *
 * <p>
 * Entities are not concerned, since Minecraft keeps them in files of their own.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class VoidChunks
{
    private static final List<Predicate<Level>> VOID_DIMENSIONS = new CopyOnWriteArrayList<>();

    /** @param isVoid whether a dimension is generated without any block. One with asteroids or the like is not: cleared chunks would grow back */
    public static void register(Predicate<Level> isVoid)
    {
        VOID_DIMENSIONS.add(Objects.requireNonNull(isVoid));
    }

    /** Whether the generator would make the same chunk again. A chunk that is on the disk already has to be saved nevertheless. */
    public static boolean isUntouched(Level level, ChunkAccess chunk)
    {
        return isEmpty(chunk) && VOID_DIMENSIONS.stream().anyMatch(isVoid -> isVoid.test(level));
    }

    private static boolean isEmpty(ChunkAccess chunk)
    {
        // The stand-in for a full chunk has empty sections of its own.
        ChunkAccess real = chunk instanceof ImposterProtoChunk standIn ? standIn.getWrapped() : chunk;
        for (int section = 0; section < real.getSectionsCount(); section++)
        {
            if (!real.getSection(section).hasOnlyAir())
                return false;
        }
        return real.getBlockEntitiesPos().isEmpty() && real.getAllStarts().values().stream().noneMatch(StructureStart::isValid);
    }
}
