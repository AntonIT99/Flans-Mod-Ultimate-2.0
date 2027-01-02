package com.flansmodultimate.common.driveables.collision;

import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PartBodyMovementTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void aSolidBodyWithNoRemainingPartsDoesNotFallBackToTheVanillaBox()
    {
        Entity owner = mock(Entity.class);
        when(owner.position()).thenReturn(Vec3.ZERO);
        PartBodyCollisionHelper helper = new PartBodyCollisionHelper(owner, () -> true);
        helper.tick(Map.of(), 0, Vec3.ZERO, 0F, 0F, 0F, 1F, 0F, 0F, Vec3.ZERO, Vec3.ZERO, part -> false);
        Vec3 motion = new Vec3(1D, -1D, 2D);
        assertEquals(motion, helper.collideMovement(motion));
    }

    private static DriveableHullGeometry hull(float yaw, boolean intact)
    {
        var boxes = Map.of(EnumDriveablePart.CORE, CollisionBox.inWorldUnits(100F, -1F, 0F, -2F, 2F, 1F, 4F, 0F, 0F));
        var hull = new DriveableHullGeometry(PartBodyCollisionHelper.profile(boxes, 1F));
        PartBodyCollisionHelper.pose(hull, Vec3.ZERO, yaw, 0F, 0F, 1F, 0F, 0F, Vec3.ZERO, Vec3.ZERO, part -> intact, false);
        return hull;
    }

    @Test
    void theNoseStopsAtAWallAndSlidesAlongIt()
    {
        Vec3 result = PartBodyMovement.collide(hull(0F, true), List.of(new AABB(-10D, -1D, 3D, 10D, 4D, 4D)), BlockShapes.NONE, Vec3.ZERO, new Vec3(0.5D, 0D, 2D), 0D, true);
        assertEquals(0.5D, result.x, 1.0E-6D);
        assertEquals(1D, result.z, 1.0E-6D);
    }

    @Test
    void contactUnderAnOuterPartSupportsTheWholeBody()
    {
        Vec3 result = PartBodyMovement.collide(hull(0F, true), List.of(new AABB(-0.5D, -2D, 1.5D, 0.5D, -0.5D, 2.5D)), BlockShapes.NONE, Vec3.ZERO, new Vec3(0D, -2D, 0D), 0D, false);
        assertEquals(-0.5D, result.y, 1.0E-6D);
    }

    @Test
    void yawAndRepeatedMovementOffsetsFollowThePartGeometry()
    {
        List<AABB> wall = List.of(new AABB(3D, -1D, -10D, 4D, 4D, 10D));
        assertEquals(1D, PartBodyMovement.collide(hull(90F, true), wall, BlockShapes.NONE, Vec3.ZERO, new Vec3(2D, 0D, 0D), 0D, true).x, 1.0E-6D);
        assertEquals(0.5D, PartBodyMovement.collide(hull(90F, true), wall, BlockShapes.NONE, new Vec3(0.5D, 0D, 0D), new Vec3(2D, 0D, 0D), 0D, true).x, 1.0E-6D);
        assertEquals(2D, PartBodyMovement.collide(hull(0F, true), wall, BlockShapes.NONE, Vec3.ZERO, new Vec3(2D, 0D, 0D), 0D, true).x, 1.0E-6D);
    }

    @Test
    void missingPartsLeaveNoCollisionAndEmptySpaceAroundTheHullStaysEmpty()
    {
        Vec3 motion = new Vec3(0D, 0D, 2D);
        assertEquals(motion, PartBodyMovement.collide(hull(0F, false), List.of(new AABB(-1D, 0D, 3D, 1D, 2D, 4D)), BlockShapes.NONE, Vec3.ZERO, motion, 0D, true));
        assertEquals(motion, PartBodyMovement.collide(hull(0F, true), List.of(new AABB(1.5D, 0D, 2D, 2.5D, 2D, 3D)), BlockShapes.NONE, Vec3.ZERO, motion, 0D, true));
    }

    @Test
    void aGroundedBodyStepsOntoALedgeButCannotStepThroughACeiling()
    {
        AABB ledge = new AABB(-10D, -1D, 2.5D, 10D, 0.5D, 5D);
        Vec3 motion = new Vec3(0D, -0.1D, 1D);
        Vec3 stepped = PartBodyMovement.collide(hull(0F, true), List.of(ledge), BlockShapes.NONE, Vec3.ZERO, motion, 0.6D, true);
        assertEquals(1D, stepped.z, 1.0E-6D);
        assertEquals(0.5D, stepped.y, 1.0E-6D);
        AABB ceiling = new AABB(-10D, 1.1D, -10D, 10D, 2D, 10D);
        Vec3 stopped = PartBodyMovement.collide(hull(0F, true), List.of(ledge, ceiling), BlockShapes.NONE, Vec3.ZERO, motion, 0.6D, true);
        assertEquals(0.5D, stopped.z, 1.0E-6D);
    }

    @Test
    void lookingUpOnlyTheBlocksAMoveCanTouchGivesTheSameResultAsAllBlocksAround()
    {
        VoxelShape stairs = Shapes.or(Shapes.box(0D, 0D, 0D, 1D, 0.5D, 1D), Shapes.box(0D, 0.5D, 0.5D, 1D, 1D, 1D));
        VoxelShape[] kinds = {Shapes.block(), Shapes.block(), Shapes.box(0D, 0D, 0D, 1D, 0.5D, 1D), Shapes.box(0.375D, 0D, 0.375D, 0.625D, 1.5D, 0.625D), stairs};
        long blocked = IntStream.range(0, 1500).parallel().filter(round ->
        {
            Random random = new Random(round);
            boolean straight = round % 5 == 0;
            DriveableHullGeometry hull = largeHull(1F, straight ? 90F * random.nextInt(4) : random.nextFloat() * 360F, straight ? 0F : random.nextFloat() * 60F - 30F,
                straight ? 0F : random.nextFloat() * 40F - 20F);
            Map<List<Integer>, VoxelShape> world = new HashMap<>();
            List<AABB> boxes = new ArrayList<>();
            // From a few scattered blocks to a hull that is half buried.
            double density = random.nextInt(3) == 0 ? 0.3D : 0.01D;
            int ground = random.nextInt(8) - 6;
            for (int x = -13; x <= 13; x++)
            {
                for (int y = -11; y <= 12; y++)
                {
                    for (int z = -13; z <= 13; z++)
                    {
                        if (y >= ground && random.nextDouble() >= density)
                            continue;
                        VoxelShape shape = y < ground ? Shapes.block() : kinds[random.nextInt(kinds.length)];
                        world.put(List.of(x, y, z), shape);
                        for (AABB box : shape.toAabbs())
                            boxes.add(box.move(x, y, z));
                    }
                }
            }
            BlockShapes blocks = (x, y, z, tallOnly) ->
            {
                VoxelShape shape = world.getOrDefault(List.of(x, y, z), Shapes.empty());
                return tallOnly && (shape.isEmpty() || shape.max(Direction.Axis.Y) <= 1D) ? Shapes.empty() : shape;
            };
            Vec3 offset = straight ? Vec3.ZERO : new Vec3(random.nextDouble() - 0.5D, random.nextDouble() - 0.5D, random.nextDouble() - 0.5D);
            Vec3 movement = new Vec3(random.nextDouble() * 3D - 1.5D, random.nextDouble() * 3D - 2D, random.nextDouble() * 3D - 1.5D);
            double step = random.nextBoolean() ? 1D : 0D;
            Vec3 expected = PartBodyMovement.collide(hull, boxes, BlockShapes.NONE, offset, movement, step, true);
            Vec3 actual = PartBodyMovement.collide(hull, List.of(), blocks, offset, movement, step, true);
            assertEquals(0D, expected.distanceTo(actual), 1.0E-6D, "round " + round + ": expected " + expected + " but got " + actual);
            return expected.distanceTo(movement) > 1.0E-6D;
        }).count();
        assertTrue(blocked > 700, "only " + blocked + " moves met a block");
    }

    @Test
    void aHugeHullSunkIntoTheGroundReadsItsSurfaceAndNotItsVolume()
    {
        // About the size of an aircraft carrier: its bounds hold over a million blocks.
        DriveableHullGeometry hull = largeHull(20F, 0F, 0F, 0F);
        AtomicInteger lookups = new AtomicInteger();
        BlockShapes ground = (x, y, z, tallOnly) ->
        {
            lookups.incrementAndGet();
            return y < 5 && !tallOnly ? Shapes.block() : Shapes.empty();
        };
        assertEquals(0D, PartBodyMovement.collide(hull, List.of(), ground, Vec3.ZERO, new Vec3(0D, -0.08D, 0D), 1D, true).y, 1.0E-6D);
        // The parts above the ground still look for blocks below their own undersides.
        assertTrue(lookups.get() < 60_000, "resting read " + lookups.get());
        lookups.set(0);
        PartBodyMovement.collide(hull, List.of(), ground, Vec3.ZERO, new Vec3(0.05D, -0.08D, 0.1D), 1D, true);
        assertTrue(lookups.get() < 400_000, "moving read " + lookups.get());
    }

    private static DriveableHullGeometry largeHull(float scale, float yaw, float pitch, float roll)
    {
        Map<EnumDriveablePart, CollisionBox> boxes = new EnumMap<>(EnumDriveablePart.class);
        boxes.put(EnumDriveablePart.CORE, CollisionBox.inWorldUnits(100F, -4F, 0F, -2F, 8F, 1.5F, 4F, 0F, 0F));
        boxes.put(EnumDriveablePart.TURRET, CollisionBox.inWorldUnits(100F, -1.3F, 1.2F, -1.1F, 2.4F, 1.9F, 2.7F, 0F, 0F));
        boxes.put(EnumDriveablePart.TAIL, CollisionBox.inWorldUnits(100F, -6.2F, 0.7F, -0.4F, 3.1F, 0.4F, 0.8F, 0F, 0F));
        var hull = new DriveableHullGeometry(PartBodyCollisionHelper.profile(boxes, scale));
        PartBodyCollisionHelper.pose(hull, Vec3.ZERO, yaw, pitch, roll, 1F, 0F, 0F, Vec3.ZERO, Vec3.ZERO, part -> true, false);
        return hull;
    }
}
