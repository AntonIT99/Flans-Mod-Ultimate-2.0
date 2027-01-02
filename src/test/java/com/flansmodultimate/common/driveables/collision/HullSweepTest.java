package com.flansmodultimate.common.driveables.collision;

import com.flansmodultimate.common.driveables.EnumDriveablePart;
import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HullSweepTest
{
    private static final double EPSILON = 1.0E-6D;
    private static final double REACH = 50D;

    /** A box of 2 blocks around the place against one of 20 x 4 x 20 blocks around the origin. */
    private static HullSweep sweep(Vec3 place, float moverYaw, float moverPitch, float hullYaw)
    {
        return new HullSweep(box(2F, 2F, place, moverYaw, moverPitch), box(20F, 4F, Vec3.ZERO, hullYaw, 0F), part -> true, REACH);
    }

    private static DriveableHullGeometry box(float width, float height, Vec3 place, float yaw, float pitch)
    {
        CollisionBox box = CollisionBox.inWorldUnits(100F, -width / 2F, -height / 2F, -width / 2F, width, height, width, 0F, 0F);
        DriveableHullGeometry geometry = new DriveableHullGeometry(DriveableCollisionProfile.of(List.of(DriveableCollisionProfile.compilePartBox(EnumDriveablePart.CORE, box))));
        geometry.update(place.x, place.y, place.z, yaw, pitch, 0F, 0F, 0F, Vec3.ZERO, Vec3.ZERO, part -> true, false);
        return geometry;
    }

    @Test
    void fastMoverStopsAtTheHullInsteadOfPassingThrough()
    {
        HullSweep.Slide slide = sweep(new Vec3(-20D, 0D, 0D), 0F, 0F, 0F).slide(Vec3.ZERO, new Vec3(45D, 0D, 0D));

        assertEquals(9D - HullSweep.SKIN, slide.motion().x, 1.0E-4D);
        assertNotNull(slide.contact());
        assertEquals(45D, slide.contact().closing(), EPSILON);
        assertEquals(-1D, slide.contact().normal().x, EPSILON);
        assertFalse(slide.stands());
    }

    @Test
    void moverDescendsOntoTheDeckAndSlidesAlongIt()
    {
        HullSweep.Slide slide = sweep(new Vec3(0D, 5D, 0D), 33F, 0F, 70F).slide(Vec3.ZERO, new Vec3(1D, -4D, 0.5D));

        assertTrue(slide.stands());
        assertEquals(-2D + HullSweep.SKIN, slide.motion().y, 1.0E-4D);
        assertEquals(1D, slide.motion().x, 1.0E-4D);
        assertEquals(0.5D, slide.motion().z, 1.0E-4D);
        assertEquals(4D, slide.contact().closing(), EPSILON);
    }

    @Test
    void moverThatMissesKeepsItsMovement()
    {
        Vec3 past = new Vec3(0D, 0D, 30D);
        HullSweep.Slide slide = sweep(new Vec3(12D, 0D, -15D), 0F, 0F, 0F).slide(Vec3.ZERO, past);

        assertEquals(past, slide.motion());
        assertNull(slide.contact());
    }

    /** Turned by 45 degrees, the corner of the mover reaches further than its sides; only edges tell where they are. */
    @Test
    void turnedShapesMeetWhereTheirEdgesDo()
    {
        HullSweep.Slide slide = sweep(new Vec3(-20D, 0D, 0D), 45F, 0F, 0F).slide(Vec3.ZERO, new Vec3(20D, 0D, 0D));
        assertEquals(10D - Math.sqrt(2D) - HullSweep.SKIN, slide.motion().x, 1.0E-4D);

        HullSweep.Slide past = sweep(new Vec3(-12.5D, 0D, -12.5D), 45F, 0F, 0F).slide(Vec3.ZERO, new Vec3(3D, 0D, 0D));
        assertNull(past.contact());
    }

    @Test
    void moverInsideIsPushedOutTheShortestWayAndNoDeeper()
    {
        HullSweep sweep = sweep(new Vec3(0D, 2.6D, 0D), 20F, 0F, 0F);

        Vec3 way = sweep.push(Vec3.ZERO, 5D);
        assertEquals(0.4D + HullSweep.SKIN, way.y, 1.0E-4D);
        assertEquals(0D, way.horizontalDistance(), EPSILON);
        assertEquals(Vec3.ZERO, sweep.deepestWayOut(way));

        assertEquals(0.1D, sweep.push(Vec3.ZERO, 0.1D).length(), EPSILON);
        assertEquals(0D, sweep.slide(Vec3.ZERO, new Vec3(0D, -1D, 0D)).motion().y, EPSILON);
        assertEquals(1D, sweep.slide(Vec3.ZERO, new Vec3(0D, 1D, 0D)).motion().y, EPSILON);
    }

    @Test
    void cornerOfTwoWallsHoldsTheMover()
    {
        DriveableHullGeometry mover = box(2F, 2F, Vec3.ZERO, 0F, 0F);
        CollisionBox east = CollisionBox.inWorldUnits(100F, 3F, -5F, -10F, 2F, 10F, 20F, 0F, 0F);
        CollisionBox south = CollisionBox.inWorldUnits(100F, -10F, -5F, 3F, 20F, 10F, 2F, 0F, 0F);
        DriveableHullGeometry walls = new DriveableHullGeometry(DriveableCollisionProfile.of(
            List.of(DriveableCollisionProfile.compilePartBox(EnumDriveablePart.CORE, east), DriveableCollisionProfile.compilePartBox(EnumDriveablePart.NOSE, south))));
        walls.update(0D, 0D, 0D, 0F, 0F, 0F, 0F, 0F, Vec3.ZERO, Vec3.ZERO, part -> true, false);
        double[] bounds = walls.totalBounds();
        // Towards the corner, whichever way the axes of driveables run
        double x = bounds[3] > -bounds[0] ? 1D : -1D;
        double z = bounds[5] > -bounds[2] ? 1D : -1D;
        HullSweep sweep = new HullSweep(mover, walls, part -> true, REACH);

        double least = Double.POSITIVE_INFINITY;
        for (Vec3 way : List.of(new Vec3(x, 0D, z), new Vec3(-x, 0D, z), new Vec3(x, 0D, -z), new Vec3(-x, 0D, -z)))
        {
            Vec3 moved = sweep.slide(Vec3.ZERO, way.scale(8D)).motion();
            assertEquals(Vec3.ZERO, sweep.deepestWayOut(moved));
            least = Math.min(least, moved.horizontalDistance());
        }
        assertEquals(2D * Math.sqrt(2D), least, 0.01D);
    }

    @Test
    void unwantedPartsDoNotMeet()
    {
        DriveableHullGeometry mover = box(2F, 2F, Vec3.ZERO, 0F, 0F);
        assertTrue(new HullSweep(mover, box(20F, 4F, Vec3.ZERO, 0F, 0F), part -> false, REACH).isEmpty());
        assertTrue(new HullSweep(mover, box(20F, 4F, new Vec3(0D, 90D, 0D), 0F, 0F), part -> true, REACH).isEmpty());
    }

    @Test
    void hullTellsHowFarItMovedWhatStandsOnIt()
    {
        DriveableHullGeometry hull = box(20F, 4F, Vec3.ZERO, 0F, 0F);
        assertEquals(Vec3.ZERO, hull.hullStep(new Vec3(5D, 2D, 0D)));
        hull.update(1D, 0.5D, 0D, 90F, 0F, 0F, 0F, 0F, Vec3.ZERO, Vec3.ZERO, part -> true, true);

        assertEquals(new Vec3(1D, 0.5D, 0D).distanceTo(hull.hullStep(new Vec3(0D, 2D, 0D))), 0D, 1.0E-4D);
        Vec3 turned = hull.hullStep(new Vec3(5D, 2D, 0D)).add(4D, -0.5D, 0D);
        assertEquals(5D, turned.horizontalDistance(), 1.0E-4D);
        assertEquals(90F, Math.abs(hull.hullTurn()), 0.01F);
    }
}
