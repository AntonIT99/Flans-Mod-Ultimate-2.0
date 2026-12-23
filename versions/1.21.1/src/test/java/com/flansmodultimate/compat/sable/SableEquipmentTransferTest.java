package com.flansmodultimate.compat.sable;

import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

class SableEquipmentTransferTest
{
    @Test
    void directionsTurnWithTheBlocksTheyWereCapturedOn()
    {
        var block = new BlockPos(3, 5, -2);
        var direction = new Vec3(3, 5, -2);
        for (Rotation rotation : Rotation.values())
        {
            BlockPos turned = block.rotate(rotation);
            assertEquals(0D, SableEquipmentTransfer.turn(rotation, direction).distanceTo(new Vec3(turned.getX(), turned.getY(), turned.getZ())), 1e-12, rotation.name());
        }
    }
}
