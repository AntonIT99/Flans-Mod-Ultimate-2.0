package com.flansmodultimate.common.world;

import org.jetbrains.annotations.Nullable;

import net.minecraft.server.level.ServerLevel;

/**
 * The weather of a dimension that does not share that of the Overworld. {@code /weather} sets it for whoever is there. Server thread.
 *
 * <p>
 * As with {@link DayClock}, that of the Overworld itself cannot be replaced. Minecraft fades rain and thunder in and out, and tells the players.
 * </p>
 */
public interface LevelWeather
{
    /** Added to the data of every dimension but the Overworld. */
    interface Holder
    {
        void flansmodultimateSetWeather(@Nullable LevelWeather weather);

        @Nullable
        LevelWeather flansmodultimateGetWeather();
    }

    boolean isRaining();

    /** Only counts while it rains. */
    boolean isThundering();

    /**
     * Somebody orders a weather.
     *
     * @param ticks
     *            how long it is to last, or less than 1 for as long as usual
     */
    void order(boolean raining, boolean thundering, int ticks);

    /** @param weather null for the weather of the Overworld */
    static void set(ServerLevel level, @Nullable LevelWeather weather)
    {
        if (level.getLevelData() instanceof Holder holder)
            holder.flansmodultimateSetWeather(weather);
    }

    /** The weather of its own a dimension has, or null. */
    @Nullable
    static LevelWeather of(ServerLevel level)
    {
        return level.getLevelData() instanceof Holder holder ? holder.flansmodultimateGetWeather() : null;
    }
}
