package com.flansmodultimate.common.world;

import org.jetbrains.annotations.Nullable;

import net.minecraft.server.level.ServerLevel;

/**
 * The time of day of a dimension that does not share that of the Overworld. Sleeping there and {@code /time} set it. Server thread.
 *
 * <p>
 * Minecraft gives every dimension but the Overworld the time of the Overworld, so there it can be replaced; that of the Overworld itself
 * cannot.
 * </p>
 */
public interface DayClock
{
    /** Added to the data of every dimension but the Overworld. */
    interface Holder
    {
        void flansmodultimateSetDayClock(@Nullable DayClock clock);
    }

    /** In ticks, of which a day always has 24000, however long it takes. */
    long dayTime();

    void setDayTime(long dayTime);

    /** @param clock null for the time of the Overworld */
    static void set(ServerLevel level, @Nullable DayClock clock)
    {
        if (level.getLevelData() instanceof Holder holder)
            holder.flansmodultimateSetDayClock(clock);
    }
}
