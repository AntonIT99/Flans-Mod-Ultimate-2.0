package com.flansmodultimate.common.entity;

import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.flansmodultimate.util.ModUtils;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

class PlacedFlagTest
{
    private static final BlockPos BLOCK = new BlockPos(-3, 64, 7);

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void clothPointsToTheRightOfThePlacer()
    {
        // Looking south, west is to the right; looking north, east is
        assertEquals(Direction.WEST.toYRot(), PlacedFlag.standingYaw(new Vec3(0D, -0.5D, 1D)));
        assertEquals(Direction.EAST, Direction.fromYRot(PlacedFlag.standingYaw(new Vec3(0D, 0D, -1D))));
        assertEquals(0F, PlacedFlag.standingYaw(new Vec3(0.99D, 0D, 0.05D)), "Snaps to sixteenths of a turn");
    }

    @ParameterizedTest
    @EnumSource(value = Direction.class, names = {"NORTH", "EAST", "SOUTH", "WEST"})
    void wallFlagHangsFromTheClickedBlockAcrossReloadsAndTurns(Direction face)
    {
        try (EntityTestWorld world = new EntityTestWorld())
        {
            PlacedFlag flag = load(world, true, PlacedFlag.wallPosition(BLOCK, face), face.toYRot());
            assertEquals(BLOCK, flag.support());
            assertTrue(flag.isOnWall());
            assertEquals(1D, flag.getBoundingBox().getYsize(), 1.0E-5D);

            CompoundTag saved = new CompoundTag();
            flag.addAdditionalSaveData(saved);
            assertTrue(saved.getBoolean("wall"));

            Direction turned = Rotation.CLOCKWISE_90.rotate(face);
            flag.moveMount(PlacedFlag.wallPosition(BLOCK, turned), Rotation.CLOCKWISE_90);
            assertEquals(BLOCK, flag.support());
            assertEquals(turned, Direction.fromYRot(flag.getYRot()));
        }
    }

    @Test
    void standingFlagRestsOnTheBlockBelowAndIgnoresBullets()
    {
        try (EntityTestWorld world = new EntityTestWorld())
        {
            PlacedFlag flag = load(world, false, Vec3.atBottomCenterOf(BLOCK.above()), 22.5F);
            assertEquals(BLOCK, flag.support());
            assertEquals(PlacedFlag.POLE_HEIGHT, flag.getBoundingBox().getYsize(), 1.0E-5D);
            // A slab's top lies inside its own block
            assertEquals(BLOCK, load(world, false, Vec3.atBottomCenterOf(BLOCK).add(0D, 0.5D, 0D), 0F).support());
            assertFalse(ModUtils.canEntityBeHitByBullets(flag));
        }
    }

    private static PlacedFlag load(EntityTestWorld world, boolean onWall, Vec3 position, float yaw)
    {
        PlacedFlag flag = new PlacedFlag(EntityType.SNOWBALL, world.level);
        flag.setPos(position);
        flag.setYRot(yaw);
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("wall", onWall);
        flag.readAdditionalSaveData(tag);
        return flag;
    }
}
