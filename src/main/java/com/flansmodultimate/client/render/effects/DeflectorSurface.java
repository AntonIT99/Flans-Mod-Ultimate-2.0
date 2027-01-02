package com.flansmodultimate.client.render.effects;

import org.jetbrains.annotations.Nullable;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * The patch of a hull around a hit on its deflector shield: the edges of a honeycomb and the spokes of a ring, laid onto the boxes of the
 * hull. Points beyond its edge are left out. All positions are in the frame of the boxes.
 */
final class DeflectorSurface
{
    static final int SPOKES = 24;
    private static final int STEPS = 3;
    private static final int CELL_RINGS = 3;
    /** Radius of a honeycomb cell as a share of the whole patch. */
    private static final double CELL_SIZE = 0.2D;
    /** How far the patch may rise above or fall below the plane of the hit, as a share of its radius. */
    private static final double DEPTH = 0.75D;
    private static final double LIFT = 0.04D;
    private static final double LIFT_PER_BLOCK = 0.01D;

    /** An edge of the honeycomb with its distance from the hit as a share of the radius. */
    record Edge(Vec3 from, Vec3 to, float distance)
    {}

    private final List<AABB> boxes;
    private final Vec3 centre;
    private final Vec3 normal;
    private final Vec3 right;
    private final Vec3 up;
    private final double radius;
    private final List<Edge> edges = new ArrayList<>();
    private final Vec3[][] spokes = new Vec3[SPOKES][STEPS + 1];

    DeflectorSurface(List<AABB> boxes, Vec3 centre, Vec3 normal, double radius)
    {
        this.boxes = boxes;
        this.centre = centre;
        this.normal = normal;
        this.radius = radius;
        right = normal.cross(Math.abs(normal.y) > 0.9D ? new Vec3(0D, 0D, 1D) : new Vec3(0D, 1D, 0D)).normalize();
        up = normal.cross(right);
        layHoneycomb();
        layRing();
    }

    List<Edge> edges()
    {
        return edges;
    }

    Vec3 centre()
    {
        return lift(centre);
    }

    /** @return the point of the ring on a spoke at this share of the radius, or null where the hull does not reach so far */
    @Nullable
    Vec3 ring(int spoke, float share)
    {
        float place = Math.min(1F, Math.max(0F, share)) * STEPS;
        int step = Math.min(STEPS - 1, (int) place);
        Vec3 inner = spokes[spoke][step];
        Vec3 outer = spokes[spoke][step + 1];
        return inner == null || outer == null ? null : inner.lerp(outer, place - step);
    }

    private void layRing()
    {
        for (int spoke = 0; spoke < SPOKES; spoke++)
        {
            double angle = 2D * Math.PI * spoke / SPOKES;
            spokes[spoke][0] = centre();
            for (int step = 1; step <= STEPS; step++)
                spokes[spoke][step] = onHull(Math.cos(angle) * step / STEPS, Math.sin(angle) * step / STEPS);
        }
    }

    private void layHoneycomb()
    {
        Map<Long, Optional<Vec3>> corners = new HashMap<>();
        Set<Long> laid = new HashSet<>();
        for (int column = -CELL_RINGS; column <= CELL_RINGS; column++)
            for (int row = Math.max(-CELL_RINGS, -column - CELL_RINGS); row <= Math.min(CELL_RINGS, CELL_RINGS - column); row++)
            {
                double x = CELL_SIZE * 1.5D * column;
                double y = CELL_SIZE * Math.sqrt(3D) * (row + column / 2D);
                for (int side = 0; side < 6; side++)
                    layEdge(corners, laid, x, y, side);
            }
    }

    private void layEdge(Map<Long, Optional<Vec3>> corners, Set<Long> laid, double x, double y, int side)
    {
        double[] from = corner(x, y, side);
        double[] to = corner(x, y, side + 1);
        double distance = Math.hypot((from[0] + to[0]) / 2D, (from[1] + to[1]) / 2D);
        // Neighbouring cells share the edge, which lies where its middle is.
        if (distance > 1D || !laid.add(key((from[0] + to[0]) / 2D, (from[1] + to[1]) / 2D)))
            return;
        Optional<Vec3> start = corners.computeIfAbsent(key(from[0], from[1]), key -> Optional.ofNullable(onHull(from[0], from[1])));
        Optional<Vec3> end = corners.computeIfAbsent(key(to[0], to[1]), key -> Optional.ofNullable(onHull(to[0], to[1])));
        if (start.isPresent() && end.isPresent())
            edges.add(new Edge(start.get(), end.get(), (float) distance));
    }

    private static double[] corner(double x, double y, int side)
    {
        double angle = Math.PI / 3D * side;
        return new double[]{x + CELL_SIZE * Math.cos(angle), y + CELL_SIZE * Math.sin(angle)};
    }

    private static long key(double x, double y)
    {
        return Math.round(x * 1000D) * 1_000_003L + Math.round(y * 1000D);
    }

    /** @return the point of the hull above or below this place of the patch, in shares of its radius */
    @Nullable
    private Vec3 onHull(double x, double y)
    {
        Vec3 place = centre.add(right.scale(x * radius)).add(up.scale(y * radius));
        Vec3 start = place.add(normal.scale(radius * DEPTH));
        Vec3 end = place.subtract(normal.scale(radius * DEPTH));
        Vec3 nearest = null;
        for (AABB box : boxes)
        {
            // A box that reaches above the patch is met from within, where the light is on its skin.
            Vec3 hit = box.contains(start) ? start : box.clip(start, end).orElse(null);
            if (hit != null && (nearest == null || hit.distanceToSqr(start) < nearest.distanceToSqr(start)))
                nearest = hit;
        }
        return nearest == null ? null : lift(nearest);
    }

    private Vec3 lift(Vec3 point)
    {
        return point.add(normal.scale(LIFT + LIFT_PER_BLOCK * radius));
    }
}
