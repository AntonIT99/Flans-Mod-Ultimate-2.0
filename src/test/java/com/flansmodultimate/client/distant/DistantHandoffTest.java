package com.flansmodultimate.client.distant;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

class DistantHandoffTest
{
    private static final int RANGE = 8;
    private static final int MIN_Y = -64;
    private static final int MAX_Y = 320;
    private static final Vec3 CAMERA = new Vec3(8D, 64D, 8D);
    /** The hand-off distance for a render distance of 8 chunks. */
    private static final double DISTANCE = RANGE * 16D - 16D;

    @Test
    void theVanillaTerrainReachesPastTheRenderDistanceTowardsItsCorners()
    {
        // 184 blocks away on the diagonal, past the render distance, but in the sections the vanilla renderer draws
        assertTrue(DistantHandoff.withinSections(new Vec3(138D, 64D, 138D), CAMERA, RANGE, MIN_Y, MAX_Y));
        assertTrue(handoff().near(new Vec3(138D, 64D, 138D), 0D));
        // One section further along an axis is past it
        assertFalse(DistantHandoff.withinSections(new Vec3(148D, 64D, 8D), CAMERA, RANGE, MIN_Y, MAX_Y));
        assertFalse(handoff().near(new Vec3(148D, 64D, 8D), 0D));
        assertTrue(DistantHandoff.withinSections(new Vec3(-120D, 64D, 8D), CAMERA, RANGE, MIN_Y, MAX_Y));
        assertFalse(DistantHandoff.withinSections(new Vec3(-130D, 64D, 8D), CAMERA, RANGE, MIN_Y, MAX_Y));
    }

    @Test
    void anAircraftIsNeverABoxWithFarTerrainWhereItIsAPictureWithout()
    {
        // Without far terrain the mod draws every aircraft in flight within range
        assertTrue(DistantHandoff.againstSky(true, false, false, false));
        // Far terrain that draws pictures hides and fogs them itself
        assertFalse(DistantHandoff.againstSky(true, true, true, true));
        // One that only takes boxes leaves the aircraft in plain sight to the mod, and keeps those its hills hide
        assertTrue(DistantHandoff.againstSky(true, true, false, true));
        assertFalse(DistantHandoff.againstSky(true, true, false, false));
        // What is on the ground, on the vanilla terrain or out of range is never drawn against the sky
        assertFalse(DistantHandoff.againstSky(false, false, false, true));
        assertFalse(DistantHandoff.againstSky(false, true, false, true));
    }

    @Test
    void sectionsAreCountedFromTheCamerasOwn()
    {
        Vec3 camera = new Vec3(-1D, 64D, -1D);
        assertTrue(DistantHandoff.withinSections(new Vec3(-130D, 64D, 0D), camera, RANGE, MIN_Y, MAX_Y));
        assertFalse(DistantHandoff.withinSections(new Vec3(-146D, 64D, 0D), camera, RANGE, MIN_Y, MAX_Y));
    }

    @Test
    void theVanillaTerrainEndsAsFarAboveAndBelowTheCamera()
    {
        // From a plane high above, the ground below is far terrain
        assertFalse(DistantHandoff.withinSections(new Vec3(8D, 64D, 8D), new Vec3(8D, 250D, 8D), RANGE, MIN_Y, MAX_Y));
        // Above the build height, the topmost sections stand for what lies behind
        assertTrue(DistantHandoff.withinSections(new Vec3(8D, 500D, 8D), new Vec3(8D, 330D, 8D), RANGE, MIN_Y, MAX_Y));
        assertFalse(DistantHandoff.withinSections(new Vec3(8D, 500D, 8D), new Vec3(8D, 64D, 8D), RANGE, MIN_Y, MAX_Y));
        assertFalse(DistantHandoff.withinSections(CAMERA, CAMERA, RANGE, 0, 0));
    }

    @Test
    void aShapeIsDrawnNearOnceItsNearestPointIsOnTheVanillaTerrain()
    {
        DistantHandoff handoff = handoff();
        assertTrue(handoff.near(new Vec3(100D, 64D, 8D), 0D));
        assertFalse(handoff.near(new Vec3(150D, 64D, 8D), 0D));
        assertTrue(handoff.near(new Vec3(150D, 64D, 8D), 10D));
        assertFalse(handoff.near(new Vec3(Double.NaN, 64D, 8D), 10D));
    }

    @Test
    void theNearestPointLiesTowardsTheCamera()
    {
        Vec3 camera = Vec3.ZERO;
        assertEquals(new Vec3(8D, 0D, 0D), DistantHandoff.nearestPoint(new Vec3(10D, 0D, 0D), 2D, camera));
        assertEquals(new Vec3(10D, 0D, 0D), DistantHandoff.nearestPoint(new Vec3(10D, 0D, 0D), 0D, camera));
        assertEquals(camera, DistantHandoff.nearestPoint(new Vec3(1D, 0D, 0D), 2D, camera));
        assertEquals(new Vec3(10D, 0D, 0D), DistantHandoff.nearestPoint(new Vec3(10D, 0D, 0D), Double.NaN, camera));
    }

    private static DistantHandoff handoff()
    {
        return new DistantHandoff(CAMERA, DISTANCE, RANGE, MIN_Y, MAX_Y, null);
    }
}
