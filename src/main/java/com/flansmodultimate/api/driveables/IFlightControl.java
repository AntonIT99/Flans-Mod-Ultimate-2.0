/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.driveables;

import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * A steady hand on the controls of an aircraft: told each tick how the aircraft flies and how it should fly, it answers with
 * the controls a player would hold down to get there. For addons whose own pilots fly aircraft. It remembers how the aircraft
 * turned, so every pilot needs one of its own, from {@link FlansDriveables#createFlightControl()}. It touches no world and may
 * be used on either side, by one thread at a time.
 * <p>
 * Angles are in degrees: pitch is positive with the nose up, bank is positive to the right, and heading is Minecraft's yaw.
 */
@ApiStatus.Experimental
@ApiStatus.NonExtendable
public interface IFlightControl
{
    /**
     * Works out what to press this tick. Call it once a tick while the pilot flies.
     *
     * @param state
     *            how the aircraft flies now
     * @param command
     *            how it should fly
     * @return the controls to hold down until the next tick
     */
    Set<DriveControl> hold(State state, Command command);

    /** Starts afresh, for an aircraft the pilot has only just taken over. */
    void reset();

    /**
     * How an aircraft flies at the moment.
     *
     * @param pitch
     *            its pitch
     * @param bank
     *            its bank
     * @param heading
     *            its heading
     * @param throttle
     *            where its throttle lever stands, from -1 to 1
     */
    @ApiStatus.Experimental
    record State(float pitch, float bank, float heading, float throttle)
    {}

    /**
     * How a pilot wants the aircraft to fly.
     *
     * @param pitch
     *            the wanted pitch
     * @param bank
     *            the wanted bank
     * @param heading
     *            the wanted heading, or null to only keep the nose from swinging sideways
     * @param throttle
     *            the wanted place of the throttle lever, from -1 to 1
     * @param brake
     *            whether to hold the wheel brakes
     */
    @ApiStatus.Experimental
    record Command(float pitch, float bank, @Nullable Float heading, float throttle, boolean brake)
    {
        /**
         * A command with the wheel brakes off.
         *
         * @param pitch
         *            the wanted pitch
         * @param bank
         *            the wanted bank
         * @param heading
         *            the wanted heading, or null to only keep the nose from swinging sideways
         * @param throttle
         *            the wanted place of the throttle lever, from -1 to 1
         */
        public Command(float pitch, float bank, @Nullable Float heading, float throttle)
        {
            this(pitch, bank, heading, throttle, false);
        }
    }
}
