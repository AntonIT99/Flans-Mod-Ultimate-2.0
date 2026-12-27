package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Corner;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Shapes of light that several abilities draw around their caster. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class Shapes
{
    private static final int DOME_RINGS = 12;
    private static final int VEIL_SEGMENTS = 36;
    /** From straight up to a little below the horizon. */
    private static final double DOME_ANGLE = Math.toRadians(102D);

    /** @param fromTop angle from straight up */
    static Vec3 onDome(double fromTop, double around)
    {
        double side = Math.sin(fromTop);
        return new Vec3(Math.cos(around) * side, Math.cos(fromTop), Math.sin(around) * side);
    }

    /** A dome of wisps, brightest at its outline. */
    static void dome(GlowCanvas canvas, Vec3 origin, Light colour, float radius, float time, int segments, float strength)
    {
        if (radius < 0.5F || strength < 0.01F)
            return;
        Corner[] upper = null;
        for (int ring = 0; ring <= DOME_RINGS; ring++)
        {
            float share = (float) ring / DOME_RINGS;
            Corner[] lower = new Corner[segments + 1];
            for (int i = 0; i <= segments; i++)
            {
                float around = (float) i / segments;
                Vec3 normal = onDome(DOME_ANGLE * share, around * Mth.TWO_PI);
                Vec3 at = origin.add(normal.scale(radius));
                // From the middle one looks straight at all of it, so some light is left there for the caster.
                float bright = strength * (0.16F + 0.24F * share * share + 0.9F * canvas.outline(at, normal)) * AbilityEffect.rise(radius, 0.5F, 3F);
                lower[i] = new Corner(at, around * 4F, share * 2F - time * 0.05F, colour.whiter(0.2F).times(bright));
            }
            if (upper != null)
                for (int i = 0; i < segments; i++)
                    canvas.wisps(upper[i], upper[i + 1], lower[i + 1], lower[i]);
            upper = lower;
        }
    }

    /** The points of a level ring, which rises and falls by the waves twice around and is turned by an angle. */
    static List<Vec3> ring(Vec3 middle, double radius, double waves, double turn, int points)
    {
        List<Vec3> ring = new ArrayList<>(points);
        for (int i = 0; i < points; i++)
        {
            double angle = (double) i / points * Mth.TWO_PI;
            ring.add(middle.add(Math.cos(angle) * radius, waves * Math.sin(angle * 2D + turn), Math.sin(angle) * radius));
        }
        return ring;
    }

    /** Light at the edges of what somebody sees, which only they are to see. */
    static void veil(GlowCanvas canvas, LivingEntity viewer, float partial, float drift, Light edge)
    {
        Vec3 view = viewer.getViewVector(partial);
        Vec3 right = view.cross(new Vec3(0D, 1D, 0D));
        right = right.lengthSqr() < 1.0E-4D ? new Vec3(1D, 0D, 0D) : right.normalize();
        Vec3 up = right.cross(view);
        Vec3 wide = right.scale(1.4D);
        Vec3 middle = viewer.getEyePosition(partial).add(view);
        Light clear = edge.times(0F);
        for (int i = 0; i < VEIL_SEGMENTS; i++)
        {
            double angle = (double) i / VEIL_SEGMENTS * Mth.TWO_PI;
            double next = (double) (i + 1) / VEIL_SEGMENTS * Mth.TWO_PI;
            Vec3 from = wide.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
            Vec3 to = wide.scale(Math.cos(next)).add(up.scale(Math.sin(next)));
            float u = (float) i / VEIL_SEGMENTS * 4F;
            float beside = u + 4F / VEIL_SEGMENTS;
            canvas.wisps(new Corner(middle.add(from.scale(0.95D)), u, drift, clear), new Corner(middle.add(to.scale(0.95D)), beside, drift, clear),
                new Corner(middle.add(to.scale(2.1D)), beside, drift + 1F, edge), new Corner(middle.add(from.scale(2.1D)), u, drift + 1F, edge));
        }
    }

    /** A smooth curve through all the points, with this many steps from each to the next. */
    static List<Vec3> curve(List<Vec3> points, int steps)
    {
        List<Vec3> curve = new ArrayList<>(points.size() * steps);
        for (int i = 0; i < points.size() - 1; i++)
        {
            Vec3 from = points.get(i);
            Vec3 to = points.get(i + 1);
            Vec3 before = points.get(Math.max(0, i - 1));
            Vec3 after = points.get(Math.min(points.size() - 1, i + 2));
            for (int step = 0; step < steps; step++)
            {
                double t = (double) step / steps;
                double square = t * t;
                double cube = square * t;
                // The curve of Catmull and Rom
                curve.add(before.scale(-0.5D * cube + square - 0.5D * t).add(from.scale(1.5D * cube - 2.5D * square + 1D)).add(to.scale(-1.5D * cube + 2D * square + 0.5D * t))
                    .add(after.scale(0.5D * cube - 0.5D * square)));
            }
        }
        if (!points.isEmpty())
            curve.add(points.get(points.size() - 1));
        return curve;
    }

    /** The ground around a place, over which walls and lines of light run. */
    record Ground(ClientLevel world, Vec3 origin, double feet)
    {
        /** A low wall of light that follows the ground, with the ground behind it glowing for a moment. */
        void wall(GlowCanvas canvas, Light colour, float radius, float time, int segments, float strength, float height)
        {
            if (radius < 0.6F || strength < 0.01F)
                return;
            Vec3[] foot = new Vec3[segments + 1];
            Vec3[] behind = new Vec3[segments + 1];
            float inner = Math.max(0.3F, radius - 3.5F);
            for (int i = 0; i <= segments; i++)
            {
                double around = (double) (i % segments) / segments * Mth.TWO_PI;
                foot[i] = at(Math.cos(around) * radius, Math.sin(around) * radius);
                behind[i] = at(Math.cos(around) * inner, Math.sin(around) * inner);
            }
            Light dark = colour.times(0F);
            Light lit = colour.whiter(0.15F).times(strength * 0.9F);
            Light floor = colour.times(strength * 0.55F);
            List<Vec3> line = new ArrayList<>();
            for (int i = 0; i <= segments; i++)
            {
                if (i < segments && foot[i] != null && foot[i + 1] != null && Math.abs(foot[i].y - foot[i + 1].y) < 2.5D)
                {
                    float u = (float) i / segments * 10F;
                    float next = (float) (i + 1) / segments * 10F;
                    float rise = height * (0.8F + 0.2F * Mth.sin(i * 1.7F + time * 0.9F));
                    canvas.wisps(new Corner(foot[i], u, time * 0.06F, lit), new Corner(foot[i + 1], next, time * 0.06F, lit), new Corner(foot[i + 1].add(0D, rise, 0D), next, 0.5F + time * 0.06F, dark),
                        new Corner(foot[i].add(0D, rise, 0D), u, 0.5F + time * 0.06F, dark));
                    if (behind[i] != null && behind[i + 1] != null)
                        canvas.wisps(new Corner(foot[i], u, 0F, floor), new Corner(foot[i + 1], next, 0F, floor), new Corner(behind[i + 1], next, 0.6F, dark), new Corner(behind[i], u, 0.6F, dark));
                    line.add(foot[i]);
                    continue;
                }
                // The line breaks off where the ground does.
                if (foot[i] != null)
                    line.add(foot[i]);
                edge(canvas, colour, line, strength);
                line.clear();
            }
        }

        private static void edge(GlowCanvas canvas, Light colour, List<Vec3> line, float strength)
        {
            canvas.path(line, false, 0.5D, colour.times(strength * 0.7F));
            canvas.path(line, false, 0.16D, colour.whiter(0.7F).times(strength));
        }

        /** @return the point on the ground at this offset from the caster, or null where there is none near their height */
        @Nullable
        Vec3 at(double x, double z)
        {
            double height = AbilityGround.height(world, origin.x + x, feet, origin.z + z, 4, 6);
            return Double.isNaN(height) ? null : new Vec3(origin.x + x, height + 0.07D, origin.z + z);
        }
    }
}
