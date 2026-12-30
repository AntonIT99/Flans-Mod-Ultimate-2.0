/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.equipment;

import org.jetbrains.annotations.ApiStatus;

/**
 * Flan armor's additional absorption fractions and special protections, readable on either side. Vanilla attributes are separate.
 *
 * @param invisibility
 *            whether the armor makes its wearer invisible: the wearer's body is not drawn, while the armor itself stays visible
 * @param smokeProtection
 *            whether the armor keeps its wearer from breathing what is outside, as a gas mask or a sealed helmet does
 */
@ApiStatus.Experimental
public record EquippedArmorProperties(double defense, double bulletDefense, boolean negatesFallDamage, boolean waterBreathing, boolean fireResistance, boolean invisibility,
    boolean smokeProtection)
{}
