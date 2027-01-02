/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.world;

import org.jetbrains.annotations.ApiStatus;

/**
 * The weather of a dimension that does not share that of the Overworld. Give it to the dimension with
 * {@link FlansDimensions#setWeather}. Minecraft fades rain and thunder in and out, and tells the players. Called on the server thread.
 */
@ApiStatus.Experimental
public interface LevelWeather
{
    /** @return whether it rains or snows now */
    boolean isRaining();

    /** @return whether there is a thunderstorm now, which only counts while it rains */
    boolean isThundering();

    /**
     * Somebody in the dimension orders a weather with {@code /weather}.
     *
     * @param raining
     *            whether it is to rain
     * @param thundering
     *            whether it is to thunder as well
     * @param ticks
     *            how long it is to last, or less than 1 for as long as usual
     */
    void order(boolean raining, boolean thundering, int ticks);
}
