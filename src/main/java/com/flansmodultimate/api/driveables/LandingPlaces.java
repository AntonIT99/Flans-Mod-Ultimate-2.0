/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.driveables;

import org.jetbrains.annotations.ApiStatus;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Which landing places there are besides open ground, and which are taken by an aircraft on its way. A reservation is not saved, and
 * lapses a minute after it was last renewed. Server thread.
 */
@ApiStatus.Experimental
public final class LandingPlaces
{
    private static final int LIFETIME = 1200;

    private static final List<Source> SOURCES = new ArrayList<>();
    private static final Map<UUID, Reservation> RESERVED = new HashMap<>();

    /** Knows landing places of a kind of its own, such as pads. They are asked for before open ground is looked at. */
    @ApiStatus.Experimental
    @FunctionalInterface
    public interface Source
    {
        /**
         * Finds the places of this kind an aircraft could land on.
         *
         * @param level
         *            the dimension to land in
         * @param aircraft
         *            the aircraft, which may still be in another dimension
         * @param goal
         *            where it wants to land; the height means nothing
         * @param radius
         *            how far from there a place may be, in blocks
         * @return the places, the best one first
         */
        List<LandingPlace> find(ServerLevel level, Entity aircraft, Vec3 goal, double radius);
    }

    private record Reservation(LandingPlace place, int tick)
    {}

    private LandingPlaces()
    {}

    /**
     * Adds a kind of landing places. Register once while the mod loads.
     *
     * @param source
     *            finds them
     */
    public static void addSource(Source source)
    {
        SOURCES.add(source);
    }

    /**
     * The free place an aircraft should land on, of all kinds but open ground.
     *
     * @param level
     *            the dimension to land in
     * @param aircraft
     *            the aircraft
     * @param goal
     *            where it wants to land
     * @param radius
     *            how far from there a place may be, in blocks
     * @return the first free place, or empty
     */
    public static Optional<LandingPlace> find(ServerLevel level, Entity aircraft, Vec3 goal, double radius)
    {
        for (Source source : SOURCES)
        {
            for (LandingPlace place : source.find(level, aircraft, goal, radius))
            {
                if (isFree(level, place, aircraft.getUUID()))
                    return Optional.of(place);
            }
        }
        return Optional.empty();
    }

    /**
     * Reserves a place for an aircraft, or renews its reservation. It gives up any other place it had.
     *
     * @param level
     *            any level of the server
     * @param aircraft
     *            id of the aircraft
     * @param place
     *            the place
     */
    public static void reserve(ServerLevel level, UUID aircraft, LandingPlace place)
    {
        RESERVED.put(aircraft, new Reservation(place, level.getServer().getTickCount()));
    }

    /**
     * Gives the place of an aircraft back.
     *
     * @param aircraft
     *            id of the aircraft
     */
    public static void release(UUID aircraft)
    {
        RESERVED.remove(aircraft);
    }

    /**
     * The place reserved for an aircraft.
     *
     * @param level
     *            the dimension the place has to be in
     * @param aircraft
     *            id of the aircraft
     * @return the place, or empty
     */
    public static Optional<LandingPlace> get(ServerLevel level, UUID aircraft)
    {
        expire(level);
        ResourceKey<Level> dimension = level.dimension();
        return Optional.ofNullable(RESERVED.get(aircraft)).map(Reservation::place).filter(place -> place.dimension() == dimension);
    }

    /**
     * Whether no other aircraft has reserved a place that this one would overlap.
     *
     * @param level
     *            any level of the server
     * @param place
     *            the place
     * @param aircraft
     *            id of the aircraft that asks, whose own reservation does not count
     * @return whether it is free
     */
    public static boolean isFree(ServerLevel level, LandingPlace place, UUID aircraft)
    {
        expire(level);
        for (Map.Entry<UUID, Reservation> entry : RESERVED.entrySet())
        {
            LandingPlace other = entry.getValue().place();
            if (!entry.getKey().equals(aircraft) && other.dimension() == place.dimension()
                && other.position().subtract(place.position()).horizontalDistance() < (other.size() + place.size()) / 2D)
                return false;
        }
        return true;
    }

    private static void expire(ServerLevel level)
    {
        // A reservation from later than now is one of another world, which was played before this one.
        int now = level.getServer().getTickCount();
        RESERVED.values().removeIf(reservation -> reservation.tick() > now || now - reservation.tick() > LIFETIME);
    }
}
