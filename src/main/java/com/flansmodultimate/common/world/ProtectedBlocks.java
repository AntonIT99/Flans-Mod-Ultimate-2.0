package com.flansmodultimate.common.world;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/**
 * Blocks that weapons, vehicles and explosions of this mod leave alone, such as those of a building that belongs to a planet. Server thread.
 *
 * <p>
 * Protection mods are asked through the events of the loader instead. Those name a single block or a list, which is too slow or too coarse
 * for a large crater.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ProtectedBlocks
{
    @FunctionalInterface
    public interface Rule
    {
        /** @return which places of a chunk are protected, or null if none is */
        @Nullable
        Predicate<BlockPos> in(ServerLevel level, ChunkPos chunk);
    }

    private static final List<Rule> RULES = new CopyOnWriteArrayList<>();

    public static void add(Rule rule)
    {
        RULES.add(rule);
    }

    public static boolean contains(ServerLevel level, BlockPos pos)
    {
        return !RULES.isEmpty() && of(level, new ChunkPos(pos)).test(pos);
    }

    /** Asks the rules once for each chunk, for looking at many places in a short time. */
    public static Predicate<BlockPos> in(ServerLevel level)
    {
        if (RULES.isEmpty())
            return pos -> false;
        Map<Long, Predicate<BlockPos>> chunks = new HashMap<>();
        return pos -> chunks.computeIfAbsent(ChunkPos.asLong(pos), chunk -> of(level, new ChunkPos(chunk))).test(pos);
    }

    private static Predicate<BlockPos> of(ServerLevel level, ChunkPos chunk)
    {
        Predicate<BlockPos> all = pos -> false;
        for (Rule rule : RULES)
        {
            Predicate<BlockPos> places = rule.in(level, chunk);
            if (places != null)
                all = all.or(places);
        }
        return all;
    }
}
