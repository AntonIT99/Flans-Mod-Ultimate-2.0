/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.driveables;

import org.jetbrains.annotations.ApiStatus;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/**
 * Says who may use a driveable, before its lock, its keys and creative mode are looked at. Asked on the server thread, up
 * to several times a tick while a player has the inventory open, so it should answer quickly and change nothing.
 */
@FunctionalInterface
@ApiStatus.Experimental
public interface DriveableUseRule
{
    /** The answer to one question. */
    @ApiStatus.Experimental
    enum Answer
    {
        /** The player may, whatever the lock says. */
        ALLOW,
        /** The player may not, not even in creative mode. */
        DENY,
        /** The rule has no opinion, so the other rules and then the lock decide. */
        UNDECIDED
    }

    /**
     * @param driveable
     *            the driveable
     * @param player
     *            who wants to use it
     * @param use
     *            what for
     * @return the answer. If several rules disagree, {@link Answer#DENY} wins.
     */
    Answer ask(Entity driveable, Player player, DriveableUse use);
}
