package com.flansmodultimate.client.distant;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DistantVoxelShapesTest
{
    private static final int RED = 0xFFC80000;
    private static final int BLUE = 0xFF0000C8;
    private static final DistantVoxelShapes.SkinColors ONE_COLOR = (u, v) -> RED;

    /** A quad in the plane of two axes at {@code level} along the third, showing the whole skin. */
    private static float[] quad(int axis, float level, float low, float high)
    {
        float[][] corners = {{low, low}, {high, low}, {high, high}, {low, high}};
        float[] quad = new float[DistantVoxelShapes.FLOATS_PER_QUAD];
        for (int corner = 0; corner < 4; corner++)
        {
            float[] position = new float[3];
            position[axis] = level;
            position[(axis + 1) % 3] = corners[corner][0];
            position[(axis + 2) % 3] = corners[corner][1];
            System.arraycopy(position, 0, quad, corner * 5, 3);
            quad[corner * 5 + 3] = corner == 1 || corner == 2 ? 1F : 0F;
            quad[corner * 5 + 4] = corner >= 2 ? 1F : 0F;
        }
        return quad;
    }

    /** The six faces of a cube reaching {@code half} blocks from the origin. */
    private static float[] cube(float half)
    {
        float[] quads = new float[6 * DistantVoxelShapes.FLOATS_PER_QUAD];
        for (int face = 0; face < 6; face++)
            System.arraycopy(quad(face / 2, face % 2 == 0 ? -half : half, -half, half), 0, quads, face * DistantVoxelShapes.FLOATS_PER_QUAD, DistantVoxelShapes.FLOATS_PER_QUAD);
        return quads;
    }

    private static List<DistantBox> unturned(DistantVoxelShapes.Model model, float tint, int override)
    {
        return DistantVoxelShapes.boxes(List.of(new DistantVoxelShapes.Placed(model.layers()[0], new Quaternionf(), new Vector3f())), model.voxel(), tint, override);
    }

    @Test
    void aCubeOfOneColourBecomesAFewBoxesThatKeepItsBounds()
    {
        DistantVoxelShapes.Model model = DistantVoxelShapes.model(new float[][]{cube(2F)}, ONE_COLOR);
        assertNotNull(model);
        assertEquals(DistantVoxelShapes.MIN_VOXEL, model.voxel(), 1.0E-6F);

        List<DistantBox> boxes = unturned(model, 1F, 0);
        assertNotNull(boxes);
        // A hollow shell of one colour merges into far fewer boxes than it has cubes
        assertTrue(boxes.size() <= 12, "boxes: " + boxes.size());
        float low = Float.POSITIVE_INFINITY;
        float high = Float.NEGATIVE_INFINITY;
        for (DistantBox box : boxes)
        {
            low = Math.min(low, Math.min(box.minX(), Math.min(box.minY(), box.minZ())));
            high = Math.max(high, Math.max(box.maxX(), Math.max(box.maxY(), box.maxZ())));
        }
        assertEquals(-2F, low, model.voxel() + 1.0E-4F);
        assertEquals(2F, high, model.voxel() + 1.0E-4F);
    }

    @Test
    void theSkinsPatternIsKeptAndHolesAreLeftOut()
    {
        float[][] plate = {quad(1, 0F, -2F, 2F)};
        DistantVoxelShapes.Model halves = DistantVoxelShapes.model(plate, (u, v) -> u < 0.5F ? RED : BLUE);
        assertNotNull(halves);
        Set<Integer> colors = new HashSet<>();
        for (DistantBox box : unturned(halves, 1F, 0))
            colors.add(box.argb());
        assertEquals(2, colors.size());

        // Half of the plate is a hole in the skin: its boxes stay on the other half. The corner order puts u along z.
        DistantVoxelShapes.Model holed = DistantVoxelShapes.model(plate, (u, v) -> u < 0.5F ? RED : 0);
        assertNotNull(holed);
        for (DistantBox box : unturned(holed, 1F, 0))
            assertTrue(box.maxZ() <= 1.0E-4F, "box reaches z " + box.maxZ());

        assertNull(DistantVoxelShapes.model(plate, (u, v) -> 0));
        assertNull(DistantVoxelShapes.model(new float[][]{new float[0]}, ONE_COLOR));
    }

    @Test
    void aTurnedLayerLiesWhereItIsTurnedAndMovedTo()
    {
        // A strip 8 blocks long along z, which a quarter turn about the vertical lays along x
        float[] strip = quad(1, 0F, -0.25F, 0.25F);
        for (int corner = 0; corner < 4; corner++)
            strip[corner * 5 + 2] *= 16F;
        DistantVoxelShapes.Model model = DistantVoxelShapes.model(new float[][]{strip}, ONE_COLOR);
        assertNotNull(model);
        List<DistantBox> turned = DistantVoxelShapes.boxes(
            List.of(new DistantVoxelShapes.Placed(model.layers()[0], new Quaternionf().rotateY((float) Math.toRadians(90D)), new Vector3f(0F, 10F, 0F))), model.voxel(), 1F, 0);
        assertNotNull(turned);
        float reachX = 0F;
        float reachZ = 0F;
        for (DistantBox box : turned)
        {
            reachX = Math.max(reachX, Math.max(Math.abs(box.minX()), Math.abs(box.maxX())));
            reachZ = Math.max(reachZ, Math.max(Math.abs(box.minZ()), Math.abs(box.maxZ())));
            assertTrue(box.minY() >= 10F - model.voxel() - 1.0E-3F && box.maxY() <= 10F + model.voxel() + 1.0E-3F, "box at y " + box.minY());
        }
        assertEquals(4F, reachX, model.voxel() + 1.0E-4F);
        assertTrue(reachZ <= 0.25F + model.voxel() + 1.0E-4F, "reach along z: " + reachZ);
    }

    @Test
    void anAerialOnAHullIsLeftOutButAShapeThinAllOverIsKept()
    {
        // A wire two hundredths of a block wide standing on a plate
        float[] wire = {0F, 0F, 0F, 0F, 0F, 0.02F, 0F, 0F, 1F, 0F, 0.02F, 3F, 0F, 1F, 1F, 0F, 3F, 0F, 0F, 1F};
        float[] plate = quad(1, 0F, -2F, 2F);
        float[] both = new float[plate.length + wire.length];
        System.arraycopy(plate, 0, both, 0, plate.length);
        System.arraycopy(wire, 0, both, plate.length, wire.length);

        DistantVoxelShapes.Model hull = DistantVoxelShapes.model(new float[][]{both}, ONE_COLOR);
        assertNotNull(hull);
        for (DistantBox box : unturned(hull, 1F, 0))
            assertTrue(box.maxY() <= hull.voxel() + 1.0E-4F, "box reaches y " + box.maxY());

        DistantVoxelShapes.Model alone = DistantVoxelShapes.model(new float[][]{wire}, ONE_COLOR);
        assertNotNull(alone);
        assertNotNull(unturned(alone, 1F, 0));
    }

    @Test
    void aBarrelAlongTheBorderOfTwoRowsOfCubesStaysWhole()
    {
        // Two strips side by side a block above a plate, on either side of the border between two rows of cubes: neither
        // holds enough for its row, and the left one holds more
        float[] left = {-0.09F, 1F, -2F, 0F, 0F, 0F, 1F, -2F, 1F, 0F, 0F, 1F, 2F, 1F, 1F, -0.09F, 1F, 2F, 0F, 1F};
        float[] right = {0F, 1F, -2F, 0F, 0F, 0.07F, 1F, -2F, 1F, 0F, 0.07F, 1F, 2F, 1F, 1F, 0F, 1F, 2F, 0F, 1F};
        float[] plate = quad(1, 0F, -2F, 2F);
        float[] both = new float[plate.length + left.length + right.length];
        System.arraycopy(plate, 0, both, 0, plate.length);
        System.arraycopy(left, 0, both, plate.length, left.length);
        System.arraycopy(right, 0, both, plate.length + left.length, right.length);

        DistantVoxelShapes.Model model = DistantVoxelShapes.model(new float[][]{both}, ONE_COLOR);
        assertNotNull(model);
        float from = Float.POSITIVE_INFINITY;
        float to = Float.NEGATIVE_INFINITY;
        float covered = 0F;
        for (DistantBox box : unturned(model, 1F, 0))
        {
            if (box.minY() < 0.5F)
                continue;
            from = Math.min(from, box.minZ());
            to = Math.max(to, box.maxZ());
            covered += box.maxZ() - box.minZ();
            // One row of cubes, not both
            assertEquals(model.voxel(), box.maxX() - box.minX(), 1.0E-4F);
        }
        assertEquals(-2F, from, model.voxel() + 1.0E-4F);
        assertEquals(2F, to, model.voxel() + 1.0E-4F);
        assertEquals(to - from, covered, 1.0E-3F);
    }

    @Test
    void aShapeCanBeOneColourOrDarkened()
    {
        DistantVoxelShapes.Model model = DistantVoxelShapes.model(new float[][]{cube(1F)}, (u, v) -> u < 0.5F ? RED : BLUE);
        assertNotNull(model);
        for (DistantBox box : unturned(model, 1F, 0xFFF2F2F2))
            assertEquals(0xFFF2F2F2, box.argb());
        for (DistantBox box : unturned(model, 0.3F, 0))
        {
            assertEquals(0xFF, box.argb() >>> 24);
            assertTrue((box.argb() >> 16 & 0xFF) < 0x50 && (box.argb() & 0xFF) < 0x50, Integer.toHexString(box.argb()));
        }
    }

    @Test
    void aShapeNeverHasMoreBoxesThanAllowed()
    {
        // Every sample another colour, so nothing merges until the cubes grow
        int[] next = {0};
        DistantVoxelShapes.Model model = DistantVoxelShapes.model(new float[][]{cube(4F)}, (u, v) -> 0xFF000000 | (next[0] += 0x1F3D5B) & 0xFFFFFF);
        assertNotNull(model);
        List<DistantBox> boxes = unturned(model, 1F, 0);
        assertTrue(boxes == null || boxes.size() <= DistantVoxelShapes.MAX_BOXES);
    }

    @Test
    void cubesGrowWithTheModelWithinLimits()
    {
        assertEquals(DistantVoxelShapes.MIN_VOXEL, DistantVoxelShapes.voxelSize(3F), 1.0E-6F);
        assertEquals(0.5F, DistantVoxelShapes.voxelSize(14F), 1.0E-6F);
        assertEquals(DistantVoxelShapes.MAX_VOXEL, DistantVoxelShapes.voxelSize(500F), 1.0E-6F);
    }

    @Test
    void channelsAreRoundedToTheMiddleOfTheirStep()
    {
        assertEquals(0x84, DistantVoxelShapes.channel(0x80, 1F, 5));
        assertEquals(0x84, DistantVoxelShapes.channel(0x87, 1F, 5));
        assertEquals(0x88, DistantVoxelShapes.channel(0x80, 1F, 4));
        assertEquals(0x28, DistantVoxelShapes.channel(0x80, 0.3F, 4));
        assertEquals(0xFF, DistantVoxelShapes.channel(0xFF, 1F, 8));
    }

    @Test
    void anglesAndDistancesAreRoundedToSteps()
    {
        assertEquals(0, DistantVoxelCache.step(0F));
        assertEquals(0, DistantVoxelCache.step(360F));
        assertEquals(DistantVoxelCache.ANGLE_STEPS / 2, DistantVoxelCache.step(180F));
        assertEquals(DistantVoxelCache.step(270F), DistantVoxelCache.step(-90F));
        assertEquals(1, DistantVoxelCache.step(360F / DistantVoxelCache.ANGLE_STEPS + 1F));

        assertEquals(0, DistantVoxelCache.level(0.25F, 0F));
        assertEquals(0, DistantVoxelCache.level(0.25F, 0.25F));
        assertEquals(1, DistantVoxelCache.level(0.25F, 0.3F));
        assertEquals(2, DistantVoxelCache.level(0.25F, 1F));
        assertEquals(DistantVoxelCache.MAX_LEVEL, DistantVoxelCache.level(0.25F, 1000F));
    }
}
