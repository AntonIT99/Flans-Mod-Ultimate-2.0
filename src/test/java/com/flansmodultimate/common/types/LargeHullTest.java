package com.flansmodultimate.common.types;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.AABB;

import static org.junit.jupiter.api.Assertions.*;

class LargeHullTest
{
    @Test
    void theReachIsTheFarthestCornerOnEitherSide()
    {
        assertEquals(5D, DriveableType.farthestCorner(new AABB(-3D, 0D, 0D, 1D, 4D, 0D)), 1E-6D);
        assertEquals(7D, DriveableType.farthestCorner(new AABB(1D, -3D, 2D, 2D, 1D, 6D)), 1E-6D);
    }
}
