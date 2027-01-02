package com.flansmodultimate.common.world;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.core.BlockPos;

/**
 * Packed positions hold the height in twelve bits. Minecraft looks up light with them, so a place above {@link #TOP} would get the light of
 * one below the bedrock, which is none. Worlds end below that height, so the light up there is the same as at {@link #TOP}.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class LightHeights
{
    /** The greatest height a packed position can hold. */
    public static final int TOP = 2047;

    /** @return where to look up the light at a position, given what the position packs to */
    public static long packed(BlockPos pos, long packed)
    {
        return pos.getY() > TOP ? BlockPos.asLong(pos.getX(), TOP, pos.getZ()) : packed;
    }
}
