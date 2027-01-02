package com.flansmodultimate.client.render.effects;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DeflectorSurfaceTest
{
    private static final Vec3 UP = new Vec3(0D, 1D, 0D);

    @Test
    void coversAWideHullCompletely()
    {
        DeflectorSurface surface = new DeflectorSurface(List.of(new AABB(-50D, -5D, -50D, 50D, 0D, 50D)), Vec3.ZERO, UP, 4D);
        assertTrue(surface.edges().size() > 60);
        for (DeflectorSurface.Edge edge : surface.edges())
        {
            assertEquals(0.08D, edge.from().y, 1.0E-6D);
            assertTrue(edge.from().length() < 5D && edge.distance() <= 1F);
        }
        for (int spoke = 0; spoke < DeflectorSurface.SPOKES; spoke++)
        {
            Vec3 point = surface.ring(spoke, 0.5F);
            assertNotNull(point);
            assertEquals(2D, Math.hypot(point.x, point.z), 1.0E-6D);
        }
    }

    @Test
    void endsAtTheEdgeOfTheHull()
    {
        DeflectorSurface surface = new DeflectorSurface(List.of(new AABB(-50D, -5D, -50D, 0.5D, 0D, 50D)), Vec3.ZERO, UP, 4D);
        assertNull(surface.ring(onSide(surface, 1D), 1F));
        assertNotNull(surface.ring(onSide(surface, -1D), 1F));
        surface.edges().forEach(edge -> assertTrue(edge.from().x <= 0.51D && edge.to().x <= 0.51D));
    }

    @Test
    void climbsOntoHigherParts()
    {
        DeflectorSurface surface = new DeflectorSurface(List.of(new AABB(-50D, -5D, -50D, 50D, 0D, 50D), new AABB(1D, 0D, -50D, 50D, 2D, 50D)), Vec3.ZERO, UP, 4D);
        assertTrue(surface.edges().stream().anyMatch(edge -> edge.from().y > 2D));
    }

    /** A spoke that points to this side along x. */
    private static int onSide(DeflectorSurface surface, double side)
    {
        // The ring lies in the plane of the hull, so one of its four main directions runs along x.
        DeflectorSurface whole = new DeflectorSurface(List.of(new AABB(-50D, -5D, -50D, 50D, 0D, 50D)), Vec3.ZERO, UP, 4D);
        for (int spoke = 0; spoke < DeflectorSurface.SPOKES; spoke++)
        {
            Vec3 point = whole.ring(spoke, 1F);
            if (point != null && point.x * side > 3.9D)
                return spoke;
        }
        throw new AssertionError(surface.toString());
    }
}
