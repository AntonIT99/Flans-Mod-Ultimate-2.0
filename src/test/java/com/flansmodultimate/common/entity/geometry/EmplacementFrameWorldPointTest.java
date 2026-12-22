package com.flansmodultimate.common.entity.geometry;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

class EmplacementFrameWorldPointTest
{
    private static final Vec3 GRID_OFFSET = new Vec3(1000, 0, 1000);

    @Test
    void pointsInAStructureGridAreMovedToTheWorldAndTerrainPointsAreLeftAlone()
    {
        EmplacementFrame deck = new EmplacementFrame()
        {
            @Override
            public Vec3 worldPosition(Vec3 local) { return local.subtract(GRID_OFFSET); }
        };
        EmplacementFrame.Lookup.setResolver((level, pos) -> pos.getX() >= 1000 ? deck : EmplacementFrame.TERRAIN);
        try
        {
            assertEquals(new Vec3(4.5, 64, 8.5), EmplacementFrame.worldPoint(null, new Vec3(1004.5, 64, 1008.5)));
            Vec3 ground = new Vec3(4.5, 64, 8.5);
            assertSame(ground, EmplacementFrame.worldPoint(null, ground));
        }
        finally
        {
            EmplacementFrame.Lookup.setResolver((level, pos) -> EmplacementFrame.TERRAIN);
        }
    }
}
