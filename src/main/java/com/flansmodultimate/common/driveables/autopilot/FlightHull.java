package com.flansmodultimate.common.driveables.autopilot;

import com.flansmodultimate.common.driveables.DriveablePosition;
import com.flansmodultimate.common.driveables.collision.DriveableCollisionProfile;
import com.flansmodultimate.common.types.DriveableType;

import java.util.ArrayList;
import java.util.List;

/**
 * The outline of an aircraft as its autopilot sees it: boxes for the hull and points for the legs, in blocks from the position of
 * the aircraft, with {@code ahead} towards the nose and {@code side} to the right of it.
 *
 * @param legs
 *            where it stands
 * @param legBottom
 *            height of the lowest leg, negative below the position of the aircraft
 */
public record FlightHull(List<Part> parts, List<Leg> legs, double legBottom)
{
    /** One box of the hull. */
    public record Part(double minAhead, double maxAhead, double minSide, double maxSide, double bottom, double top)
    {}

    /** One leg or wheel. */
    public record Leg(double ahead, double side)
    {}

    public FlightHull
    {
        parts = List.copyOf(parts);
        legs = List.copyOf(legs);
    }

    /** @return the outline of a type, or one without parts if its definition has no hull */
    public static FlightHull of(DriveableType type)
    {
        List<Part> parts = new ArrayList<>();
        double bottom = 0D;
        for (DriveableCollisionProfile.Shape shape : type.getCollisionProfile().getShapes())
        {
            // In the boxes of an aircraft Z runs to its nose and X to its right.
            parts.add(new Part(shape.getMinZ(), shape.getMaxZ(), shape.getMinX(), shape.getMaxX(), shape.getMinY(), shape.getMaxY()));
            bottom = Math.min(bottom, shape.getMinY());
        }
        List<Leg> legs = new ArrayList<>();
        double legBottom = Double.POSITIVE_INFINITY;
        for (DriveablePosition wheel : type.getWheelPositions())
        {
            if (wheel == null)
                continue;
            // A type file has X to the nose and Z to the right.
            legs.add(new Leg(wheel.getPosition().x * type.getModelScale(), wheel.getPosition().z * type.getModelScale()));
            legBottom = Math.min(legBottom, wheel.getPosition().y);
        }
        if (legs.isEmpty())
        {
            legBottom = bottom;
            for (Part part : parts)
            {
                if (part.bottom < bottom + 0.5D)
                {
                    legs.add(new Leg(part.minAhead, part.minSide));
                    legs.add(new Leg(part.minAhead, part.maxSide));
                    legs.add(new Leg(part.maxAhead, part.minSide));
                    legs.add(new Leg(part.maxAhead, part.maxSide));
                }
            }
        }
        return new FlightHull(parts, legs, Double.isFinite(legBottom) ? legBottom : bottom);
    }

    /** @return how far the hull reaches sideways from its position at most, whichever way it is turned */
    public double radius()
    {
        double reach = 1D;
        for (Part part : parts)
            reach = Math.max(reach, Math.hypot(Math.max(-part.minAhead, part.maxAhead), Math.max(-part.minSide, part.maxSide)));
        return reach;
    }

    /** @return half the length from bow to stern, or of the longer half */
    public double halfLength()
    {
        double reach = 1D;
        for (Part part : parts)
            reach = Math.max(reach, Math.max(-part.minAhead, part.maxAhead));
        return reach;
    }

    /** @return the lowest point of hull and legs below the position, as a positive number */
    public double depth()
    {
        double lowest = legBottom;
        for (Part part : parts)
            lowest = Math.min(lowest, part.bottom);
        return Math.max(0D, -lowest);
    }
}
