/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.driveables;

import org.jetbrains.annotations.ApiStatus;

import net.minecraft.world.entity.Entity;

/**
 * Tells when a pilot wants to fly an aircraft again that something else has steered: with a flight control pressed, or with a
 * clear movement of the mouse in mouse flight. What was held since before counts only once it was released. Looking,
 * shooting, doors, lights, seats and menus do not count. One for each flight, from {@link FlansDriveables#watchControls(Entity)}.
 */
@ApiStatus.Experimental
@ApiStatus.NonExtendable
public interface IControlTakeover
{
    /**
     * Call it once a tick on the server thread.
     *
     * @param aircraft
     *            the aircraft, which may be another entity than before if it has changed the dimension
     * @return whether its pilot takes over now; false for an entity that is no driveable
     */
    boolean isTakenOver(Entity aircraft);
}
