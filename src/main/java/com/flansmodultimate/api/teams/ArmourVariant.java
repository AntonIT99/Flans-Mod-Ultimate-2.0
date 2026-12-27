/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.teams;

import org.jetbrains.annotations.ApiStatus;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.Locale;

/**
 * One uniform a player class can be worn in: the same kit under other armour, such as another camouflage pattern.
 * Readable on either side after content loading.
 *
 * @param name
 *            the variant's name, unique within its class and compared without regard to case
 * @param set
 *            the uniform set the variant belongs to, which a whole team can be issued; the name itself unless the
 *            definition groups several variants under one set
 */
@ApiStatus.Experimental
public record ArmourVariant(String name, String set)
{
    /**
     * @return the variant's name for display, from the optional key {@code uniform.flansmod.<name>}
     */
    public MutableComponent displayName()
    {
        return displayName(name);
    }

    /**
     * The display name of a variant or a set. Without a translation, a name such as {@code OakLeafSpring} reads
     * "Oak Leaf Spring".
     *
     * @param uniform
     *            the name of a variant or a set
     * @return a fresh, unstyled component
     */
    public static MutableComponent displayName(String uniform)
    {
        String readable = uniform.replace('_', ' ').replaceAll("(?<=[a-z0-9])(?=[A-Z])", " ");
        return Component.translatableWithFallback("uniform.flansmod." + uniform.toLowerCase(Locale.ROOT), readable);
    }
}
