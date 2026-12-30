package com.flansmodultimate.common.driveables;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModelPivotsTest
{
    @Test
    void gunPivotsOfAFullSizeWarshipAreAccepted()
    {
        // The foremost and aftmost main turrets of the Prinz Eugen.
        assertTrue(ModelPivots.isPlausible(new Vec3(77D, 9D, 0D)));
        assertTrue(ModelPivots.isPlausible(new Vec3(-82D, 9D, 0D)));
    }

    @Test
    void pivotsOffAnyModelAreRefused()
    {
        assertFalse(ModelPivots.isPlausible(new Vec3(1000D, 0D, 0D)));
        assertFalse(ModelPivots.isPlausible(new Vec3(0D, -1000D, 0D)));
        assertFalse(ModelPivots.isPlausible(new Vec3(0D, 0D, Double.NaN)));
        assertFalse(ModelPivots.isPlausible(new Vec3(Double.POSITIVE_INFINITY, 0D, 0D)));
    }
}
