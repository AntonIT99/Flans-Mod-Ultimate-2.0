package com.flansmodultimate.common.world;

import com.flansmodultimate.api.world.LevelWeather;
import org.jetbrains.annotations.Nullable;

import net.minecraft.server.level.ServerLevel;

/** Added to the data of every dimension but the Overworld, whose weather the others share unless they have one of their own. */
public interface LevelWeatherHolder
{
    void flansmodultimateSetWeather(@Nullable LevelWeather weather);

    @Nullable
    LevelWeather flansmodultimateGetWeather();

    /** @param weather null for the weather of the Overworld */
    static void set(ServerLevel level, @Nullable LevelWeather weather)
    {
        if (level.getLevelData() instanceof LevelWeatherHolder holder)
            holder.flansmodultimateSetWeather(weather);
    }

    /** The weather of its own a dimension has, or null. */
    @Nullable
    static LevelWeather of(ServerLevel level)
    {
        return level.getLevelData() instanceof LevelWeatherHolder holder ? holder.flansmodultimateGetWeather() : null;
    }
}
