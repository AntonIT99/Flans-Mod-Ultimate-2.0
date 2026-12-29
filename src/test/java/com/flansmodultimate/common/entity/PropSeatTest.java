package com.flansmodultimate.common.entity;

import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PropSeatTest
{
    private static final BlockPos PROP = new BlockPos(10, 64, -5);
    /** A quarter of a block to the right of the middle and half a block towards the placer. */
    private static final float[] SEAT = {12F, 8F, 16F};

    @Test
    void theSeatTurnsWithTheProp()
    {
        assertEquals(new Vec3(10.75D, 64.5D, -4D), PropSeat.position(PROP, Direction.NORTH, SEAT));
        assertEquals(new Vec3(10D, 64.5D, -4.25D), PropSeat.position(PROP, Direction.EAST, SEAT));
        assertEquals(new Vec3(10.25D, 64.5D, -5D), PropSeat.position(PROP, Direction.SOUTH, SEAT));
        assertEquals(new Vec3(11D, 64.5D, -4.75D), PropSeat.position(PROP, Direction.WEST, SEAT));
    }
}
