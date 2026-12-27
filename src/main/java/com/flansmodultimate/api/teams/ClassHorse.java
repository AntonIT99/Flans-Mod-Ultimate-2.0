/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.teams;

import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.animal.horse.Markings;
import net.minecraft.world.entity.animal.horse.Variant;
import net.minecraft.world.item.ItemStack;

/**
 * The horse a mounted {@link IPlayerClass} rides: a tame, adult, saddled Minecraft horse with these properties. A
 * description only, not a living animal. Readable on either side.
 *
 * @param colour
 *            the coat, or null for a random one each time
 * @param markings
 *            the markings on the coat, or null for random ones each time
 * @param armour
 *            the horse armour it wears, empty for none; a stack the caller owns
 * @param health
 *            its health, in half hearts
 * @param speed
 *            how fast it gallops with a rider, in blocks per second
 * @param jumpHeight
 *            how high a fully charged jump takes it, in blocks
 */
@ApiStatus.Experimental
public record ClassHorse(@Nullable Variant colour, @Nullable Markings markings, ItemStack armour, double health, double speed, double jumpHeight)
{}
