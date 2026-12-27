package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Corner;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Shapes of light that several abilities draw around their caster. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class Shapes
{
    private static final int DOME_RINGS = 12;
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
