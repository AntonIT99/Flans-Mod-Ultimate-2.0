package com.wolffsmod.npcs.client;

import com.wolffsmod.npcs.sim.NpcRoute;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/** Turns an NPC's path into the lines that draw it: the way between its points, arrows along it, and a post on each point. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class NpcRouteLines
{
    /** Blocks between two places at which the line follows the ground. */
    private static final double STEP = 1D;
    /** Most steps of the way between two points; a longer way takes longer steps. */
    static final int MAX_STEPS = 256;
    /** Steps between two arrows; the first comes half as far along. */
    static final int ARROW_SPACING = 8;
    private static final double ARROW_LENGTH = 0.45D;
    private static final double ARROW_WIDTH = 0.25D;
    private static final double POST = 0.6D;
    /** The first point's post stands out, as the NPC starts and respawns there. */
    private static final double FIRST_POST = 1.2D;

    /** A straight line in the world. */
    record Line(Vec3 from, Vec3 to)
    {}

    /**
     * @param ground
     *            puts a place of the way on the ground
     * @param near
     *            whether a place is close enough to draw; checked before the ground is looked up
     */
    static List<Line> of(NpcRoute route, UnaryOperator<Vec3> ground, Predicate<Vec3> near)
    {
        List<Line> lines = new ArrayList<>();
        List<Vec3> points = route.points();
        for (int index = 0; index < points.size(); index++)
        {
            Vec3 point = points.get(index);
            if (near.test(point))
            {
                Vec3 foot = ground.apply(point);
                lines.add(new Line(foot, foot.add(0D, index == 0 ? FIRST_POST : POST, 0D)));
            }
        }
        int ways = route.closed() && points.size() > 2 ? points.size() : points.size() - 1;
        for (int index = 0; index < ways; index++)
            way(lines, points.get(index), points.get((index + 1) % points.size()), ground, near);
        return lines;
    }

    private static void way(List<Line> lines, Vec3 start, Vec3 end, UnaryOperator<Vec3> ground, Predicate<Vec3> near)
    {
        double length = start.distanceTo(end);
        if (length < 1.0E-3D)
            return;
        int steps = (int) Math.max(1D, Math.min(MAX_STEPS, Math.ceil(length / STEP)));
        // A way shorter than the first arrow's place has its arrow in the middle.
        int firstArrow = Math.min(ARROW_SPACING / 2, (steps + 1) / 2);
        Vec3 previous = null;
        for (int step = 0; step <= steps; step++)
        {
            Vec3 place = start.lerp(end, (double) step / steps);
            Vec3 next = near.test(place) ? ground.apply(place) : null;
            if (previous != null && next != null)
            {
                lines.add(new Line(previous, next));
                if (step >= firstArrow && (step - firstArrow) % ARROW_SPACING == 0)
                    arrow(lines, previous, next);
            }
            previous = next;
        }
    }

    /** Two strokes back from the tip, flat beside the way; a way straight up or down has none. */
    private static void arrow(List<Line> lines, Vec3 from, Vec3 tip)
    {
        Vec3 way = tip.subtract(from).normalize();
        Vec3 side = new Vec3(-way.z, 0D, way.x);
        if (side.lengthSqr() < 1.0E-6D)
            return;
        Vec3 back = tip.subtract(way.scale(ARROW_LENGTH));
        Vec3 across = side.normalize().scale(ARROW_WIDTH);
        lines.add(new Line(tip, back.add(across)));
        lines.add(new Line(tip, back.subtract(across)));
    }
}
