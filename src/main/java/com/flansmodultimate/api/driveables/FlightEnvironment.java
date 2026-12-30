/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.driveables;

import org.jetbrains.annotations.ApiStatus;

/**
 * What a dimension does to everything that flies in it. {@link FlansDriveables#addFlightEnvironment} registers who answers for
 * which dimension; one nobody answers for has the {@link #DEFAULT} environment.
 *
 * <p>
 * Immutable. Both sides must get the same answer, because the pilot's own game calculates the flight ahead of the server.
 * </p>
 *
 * @param gravityFactor
 *            multiplier for the gravity of driveables and shots, 1 as in the Overworld, 0 for none. A factor the server sets
 *            for the dimension itself comes first
 * @param dragFactor
 *            multiplier for everything the air slows down, with the same precedence
 * @param air
 *            whether wings carry an aircraft. Without air it flies where its nose points, at its speed in space
 * @param zeroHeight
 *            height the altitude counts from, as a y coordinate; {@link Double#NaN} for the sea level
 * @param kmhPerMglt
 *            speed in km/h of one MGLT, the unit of an aircraft's {@code SpaceSpeedMglt}
 * @param climbTop
 *            height, as a y coordinate, of the border to space, for the climb of aircraft that reach orbit; 0 or less for no help
 * @param climbStart
 *            share of {@code climbTop}, from 0 to below 1, from which on it is helped at all. It is helped fully half-way from there to
 *            the top
 * @param climbStrength
 *            how much of its speed in space, times its throttle, such an aircraft climbs with once it is helped fully
 */
@ApiStatus.Experimental
public record FlightEnvironment(double gravityFactor, double dragFactor, boolean air, double zeroHeight, double kmhPerMglt, double climbTop, double climbStart, double climbStrength)
{
    /** Flight as in the Overworld without any help for climbing. */
    public static final FlightEnvironment DEFAULT = new FlightEnvironment(1D, 1D, true, Double.NaN, 18D, 0D, 0.5D, 0D);

    /**
     * Space: no gravity, no wings, and the speeds of space.
     *
     * @param zeroHeight
     *            height the altitude counts from, as a y coordinate
     * @param kmhPerMglt
     *            speed in km/h of one MGLT
     * @return the environment
     */
    public static FlightEnvironment space(double zeroHeight, double kmhPerMglt)
    {
        return new FlightEnvironment(0D, 1D, false, zeroHeight, kmhPerMglt, 0D, 0D, 0D);
    }

    /**
     * An atmosphere that aircraft which reach orbit climb out of faster and faster.
     *
     * @param kmhPerMglt
     *            speed in km/h of one MGLT
     * @param climbTop
     *            height of the border to space, as a y coordinate
     * @param climbStart
     *            share of that height from which on it is helped at all. It is helped fully half-way from there to the top
     * @param climbStrength
     *            how much of their speed in space they climb with once they are helped fully
     * @return the environment
     */
    public static FlightEnvironment atmosphere(double kmhPerMglt, double climbTop, double climbStart, double climbStrength)
    {
        return new FlightEnvironment(1D, 1D, true, Double.NaN, kmhPerMglt, climbTop, climbStart, climbStrength);
    }
}
