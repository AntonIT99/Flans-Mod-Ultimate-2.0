/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.equipment;

import org.jetbrains.annotations.ApiStatus;

/**
 * How a Flan melee weapon that can block, such as a lightsaber or a sword, guards its holder while a block is raised. Readable on either
 * side after content loading.
 *
 * @param blockTime
 *            longest a raised block lasts, in ticks
 * @param holdToBlock
 *            whether a player's block lasts only while the key is held, rather than for its full time
 * @param moveSpeed
 *            movement speed multiplier of the holder while blocking, from 0 to 1
 * @param deflectChance
 *            chance, from 0 to 1, that a frontal projectile is sent back where the holder looks
 * @param maxBlockableMeleeDamage
 *            strongest frontal melee hit or thrown weapon, in damage points, the block still holds
 * @param damageReduction
 *            share, from 0 to 1, of the damage of such a melee hit the block takes away; 1 stops the hit outright
 * @param stopsProjectiles
 *            whether the block stops frontal arrows and thrown weapons
 * @param parryTime
 *            ticks after raising the block in which it stops a melee hit outright and staggers the attacker; 0 for no parry
 */
@ApiStatus.Experimental
public record EquippedBlockProperties(int blockTime, boolean holdToBlock, double moveSpeed, double deflectChance, double maxBlockableMeleeDamage, double damageReduction,
    boolean stopsProjectiles, int parryTime)
{}
