package com.flansmodultimate.common.world;

import com.flansmodultimate.api.world.DayClock;
import org.jetbrains.annotations.Nullable;

import net.minecraft.server.level.ServerLevel;

/** Added to the data of every dimension but the Overworld, whose time the others share unless they have a clock of their own. */
public interface DayClockHolder
{
    void flansmodultimateSetDayClock(@Nullable DayClock clock);

    /** @param clock null for the time of the Overworld */
    static void set(ServerLevel level, @Nullable DayClock clock)
    {
        if (level.getLevelData() instanceof DayClockHolder holder)
            holder.flansmodultimateSetDayClock(clock);
    }
}
