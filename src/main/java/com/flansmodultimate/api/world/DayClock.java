/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.world;

import org.jetbrains.annotations.ApiStatus;

/**
 * The time of day of a dimension that does not share that of the Overworld. Give it to the dimension with
 * {@link FlansDimensions#setDayClock}. Called on the server thread.
 */
@ApiStatus.Experimental
public interface DayClock
{
    /** @return the time in ticks, of which a day always has 24000, however long it takes */
    long dayTime();

    /**
     * Somebody sets the time, by sleeping in the dimension or with {@code /time}.
     *
     * @param dayTime
     *            the new time in ticks, counted like {@link #dayTime()}
     */
    void setDayTime(long dayTime);
}
