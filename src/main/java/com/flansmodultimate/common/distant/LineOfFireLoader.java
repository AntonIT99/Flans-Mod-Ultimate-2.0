package com.flansmodultimate.common.distant;

import com.flansmodultimate.config.ModCommonConfig;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/**
 * Keeps the chunks that the guns of one large hull fire from and through loaded and ticking. Such a ship is longer than the area
 * around the players aboard, where a round would otherwise vanish as soon as it leaves the muzzle, or on its way. The guns share
 * the chunks of their lines, so a broadside costs little more than one gun. Nothing is saved, and it all expires by itself.
 */
public final class LineOfFireLoader
{
    private static final int INTERVAL = 5;
    /** Outlasts the pause between two shots of a heavy gun. */
    private static final int TICKET_LIFESPAN = 60;
    /** The chunk of a muzzle and those around it tick their entities. */
    private static final int MUZZLE_DISTANCE = 3;
    /** Only the chunk itself does. */
    private static final int LINE_DISTANCE = 2;
    private static final double SAMPLE_SPACING = 8D;
    /** Bounds what one ship keeps loaded ahead of its guns. */
    static final int MAX_LINE_CHUNKS = 256;
    private static final TicketType<Integer> TICKET = TicketType.create("flansmodultimate_line_of_fire", Integer::compareTo, TICKET_LIFESPAN);

    private final LongSet muzzles = new LongOpenHashSet();
    private final LongLinkedOpenHashSet lines = new LongLinkedOpenHashSet();

    /** A gun somebody may fire any moment. */
    public void addMuzzle(Vec3 muzzle)
    {
        muzzles.add(ChunkPos.asLong(BlockPos.containing(muzzle)));
    }

    /** A gun fires, or is about to, along a line from its muzzle. */
    public void addLine(Vec3 muzzle, Vec3 end)
    {
        addMuzzle(muzzle);
        double length = muzzle.distanceTo(end);
        int steps = (int) Math.ceil(length / SAMPLE_SPACING);
        for (int i = 1; i <= steps && lines.size() < MAX_LINE_CHUNKS; i++)
            lines.add(ChunkPos.asLong(BlockPos.containing(muzzle.lerp(end, i / (double) steps))));
    }

    /** Whether the chunks are due to be renewed in this tick of the ship. */
    public static boolean isDue(int tickCount)
    {
        return tickCount % INTERVAL == 0;
    }

    /** Loads what was added since the last call. */
    public void load(@Nullable ServerLevel level, int shipId)
    {
        if (level != null && ModCommonConfig.projectileChunkLoading())
        {
            for (LongIterator chunks = muzzles.iterator(); chunks.hasNext();)
                level.getChunkSource().addRegionTicket(TICKET, new ChunkPos(chunks.nextLong()), MUZZLE_DISTANCE, shipId);
            for (LongIterator chunks = lines.iterator(); chunks.hasNext();)
                level.getChunkSource().addRegionTicket(TICKET, new ChunkPos(chunks.nextLong()), LINE_DISTANCE, shipId);
        }
        muzzles.clear();
        lines.clear();
    }

    LongSet muzzleChunks()
    {
        return muzzles;
    }

    LongSet lineChunks()
    {
        return lines;
    }
}
