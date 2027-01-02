/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.world;

import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

import java.util.function.Predicate;

/** Says which blocks weapons, vehicles and explosions of Flan's Mod leave alone. Register it with {@link FlansDimensions#addBlockProtection}. */
@FunctionalInterface
@ApiStatus.Experimental
public interface BlockProtectionRule
{
    /**
     * Asked once for a chunk when something hits blocks in it, so look up there what counts for the whole chunk. Server thread.
     *
     * @param level
     *            the dimension
     * @param chunk
     *            a chunk of it
     * @return which places of the chunk are protected, or null if none is
     */
    @Nullable
    Predicate<BlockPos> in(ServerLevel level, ChunkPos chunk);
}
