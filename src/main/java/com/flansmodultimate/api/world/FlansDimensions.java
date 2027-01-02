/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.world;

import com.flansmodultimate.common.world.DayClockHolder;
import com.flansmodultimate.common.world.LevelWeatherHolder;
import com.flansmodultimate.common.world.ProtectedBlocks;
import com.flansmodultimate.common.world.VoidChunks;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import java.util.function.Predicate;

/** Gives the dimensions of an addon a time of day, a weather and protected buildings of their own. */
@ApiStatus.Experimental
public final class FlansDimensions
{
    private FlansDimensions()
    {}

    /**
     * Gives a dimension a time of day of its own. Minecraft gives every dimension that of the Overworld, so there it can be
     * replaced; that of the Overworld itself cannot. It is not saved, so set it each time the server starts. Server thread.
     *
     * @param level
     *            any dimension but the Overworld, where nothing happens
     * @param clock
     *            its clock, or null for the time of the Overworld
     */
    public static void setDayClock(ServerLevel level, @Nullable DayClock clock)
    {
        DayClockHolder.set(level, clock);
    }

    /**
     * Gives a dimension a weather of its own, on the same terms as {@link #setDayClock}. Server thread.
     *
     * @param level
     *            any dimension but the Overworld, where nothing happens
     * @param weather
     *            its weather, or null for that of the Overworld
     */
    public static void setWeather(ServerLevel level, @Nullable LevelWeather weather)
    {
        LevelWeatherHolder.set(level, weather);
    }

    /**
     * Keeps weapons, vehicles and explosions of Flan's Mod from breaking blocks, such as those of a building. It is asked for
     * whole chunks, which is faster for a large crater than an event for every block. Players with tools and the explosions of
     * Minecraft are not concerned. Register it once while the mod loads.
     *
     * @param rule
     *            tells which blocks are protected
     */
    public static void addBlockProtection(BlockProtectionRule rule)
    {
        ProtectedBlocks.add(rule);
    }

    /** @return whether a rule given to {@link #addBlockProtection} protects the block at a place; server thread */
    public static boolean isBlockProtected(ServerLevel level, BlockPos pos)
    {
        return ProtectedBlocks.contains(level, pos);
    }

    /**
     * For looking at many places at once, since the rules are asked only once for each chunk. Use it at once and do not keep it.
     * Server thread.
     *
     * @param level
     *            a dimension
     * @return whether the block at a place in it is protected, as {@link #isBlockProtected} tells it
     */
    public static Predicate<BlockPos> protectedBlocks(ServerLevel level)
    {
        return ProtectedBlocks.in(level);
    }

    /**
     * Names dimensions whose generator makes nothing but void, such as an orbit. Their empty chunks are not written to the disk,
     * where every flight through them would leave some. Entities are saved as ever. Register it once while the mod loads.
     *
     * @param isVoid
     *            whether a dimension is generated without any block. One with asteroids or the like is not: cleared chunks would
     *            grow back. Keep it quick, it is asked for every chunk that is saved
     */
    public static void addVoidDimensions(Predicate<Level> isVoid)
    {
        VoidChunks.register(isVoid);
    }
}
