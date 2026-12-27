/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.driveables;

import com.flansmodultimate.common.guns.EmplacementSupport;
import org.jetbrains.annotations.ApiStatus;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;
import java.util.function.Predicate;

/** Server-thread placement of carried deployable guns by addon-controlled living entities. */
@ApiStatus.Experimental
public final class FlansEmplacements
{
    private FlansEmplacements()
    {}

    /**
     * Places one carried deployable gun on top of a block, open ground included, facing the horizontal direction.
     * Validates the surface, free space and the operator's position. Removes one item only after successful placement.
     *
     * @return the placed mount, or empty when placement fails; server thread only
     */
    public static Optional<IEmplacement> deploy(LivingEntity operator, ItemStack weapon, BlockPos support, Direction facing)
    {
        return EmplacementSupport.deploy(operator, weapon, support, facing, emplacement -> true);
    }

    /**
     * Places a carried deployable gun as {@link #deploy(LivingEntity, ItemStack, BlockPos, Direction)} does, but only when it
     * suits the caller there. The condition sees the gun at its final position before it enters the world, and can check
     * for example {@link IEmplacement#canEmplacementAimAt} against a target.
     *
     * @return the placed mount, or empty when placement fails or the condition refuses it; server thread only
     */
    public static Optional<IEmplacement> deploy(LivingEntity operator, ItemStack weapon, BlockPos support, Direction facing, Predicate<IEmplacement> condition)
    {
        return EmplacementSupport.deploy(operator, weapon, support, facing, condition);
    }
}
