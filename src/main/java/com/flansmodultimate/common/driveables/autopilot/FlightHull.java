package com.flansmodultimate.common.driveables.autopilot;

import com.flansmodultimate.common.driveables.DriveablePosition;
import com.flansmodultimate.common.driveables.collision.DriveableCollisionProfile;
import com.flansmodultimate.common.types.DriveableType;

import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;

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
    /** From the middle of a chunk to its corner, and the room a landing needs beside the hull. */
    private static final double CHUNK_MARGIN = 8D * Mth.SQRT_OF_TWO + 4D;
    /** Places looked at along and across the hull to find what most of its underside is like. */
    private static final int SAMPLES = 24;
    /**
     * Share of the underside that reaches into the ground before it bears the hull, so that the edges of one that slopes up to
     * them come down to the ground too, and the most that is crushed for that, as a share of the length.
     */
    private static final double BEARING_SHARE = 0.75D;
    private static final double MAX_CRUSHED = 0.06D;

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

    /** @return half the width from wingtip to wingtip, or of the wider half */
    public double halfWidth()
    {
        double reach = 1D;
        for (Part part : parts)
            reach = Math.max(reach, Math.max(-part.minSide, part.maxSide));
        return reach;
    }

    /** @return the chunks below the hull and right beside it, when it stands at a place with its nose to a heading */
    public List<ChunkPos> chunksBelow(double x, double z, float heading)
    {
        double aheadX = -Math.sin(heading * Mth.DEG_TO_RAD);
        double aheadZ = Math.cos(heading * Mth.DEG_TO_RAD);
        double length = halfLength() + CHUNK_MARGIN;
        double wide = halfWidth() + CHUNK_MARGIN;
        double reachX = length * Math.abs(aheadX) + wide * Math.abs(aheadZ);
        double reachZ = length * Math.abs(aheadZ) + wide * Math.abs(aheadX);
        List<ChunkPos> chunks = new ArrayList<>();
        for (int chunkX = Mth.floor(x - reachX) >> 4; chunkX <= Mth.floor(x + reachX) >> 4; chunkX++)
        {
            for (int chunkZ = Mth.floor(z - reachZ) >> 4; chunkZ <= Mth.floor(z + reachZ) >> 4; chunkZ++)
            {
                double fromX = chunkX * 16D + 8D - x;
                double fromZ = chunkZ * 16D + 8D - z;
                if (Math.abs(fromX * aheadX + fromZ * aheadZ) <= length && Math.abs(fromZ * aheadX - fromX * aheadZ) <= wide)
                    chunks.add(new ChunkPos(chunkX, chunkZ));
            }
        }
        return chunks;
    }

    /**
     * @return the height of the underside that the hull comes to rest on when it crashes: a belly, a keel or gear that reaches
     *         further down is crushed or digs itself in, so that the ship does not stand on it with both ends in the air
     */
    public double bearingHeight()
    {
        double stern = parts.stream().mapToDouble(Part::minAhead).min().orElse(0D);
        double bow = parts.stream().mapToDouble(Part::maxAhead).max().orElse(0D);
        double left = parts.stream().mapToDouble(Part::minSide).min().orElse(0D);
        double right = parts.stream().mapToDouble(Part::maxSide).max().orElse(0D);
        List<Double> underside = new ArrayList<>();
        for (int i = 0; i < SAMPLES; i++)
        {
            for (int j = 0; j < SAMPLES; j++)
            {
                double ahead = Mth.lerp((i + 0.5D) / SAMPLES, stern, bow);
                double side = Mth.lerp((j + 0.5D) / SAMPLES, left, right);
                parts.stream().filter(part -> ahead >= part.minAhead && ahead <= part.maxAhead && side >= part.minSide && side <= part.maxSide).mapToDouble(Part::bottom).min()
                    .ifPresent(underside::add);
            }
        }
        if (underside.isEmpty())
            return 0D;
        underside.sort(null);
        return Math.min(underside.get((int) (underside.size() * BEARING_SHARE)), underside.get(0) + MAX_CRUSHED * (bow - stern));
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
