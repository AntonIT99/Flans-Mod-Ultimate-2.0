package com.flansmodultimate.client.render.effects;

import com.flansmodultimate.client.render.CustomRenderType;
import com.flansmodultimate.client.render.WhiteTexture;
import com.flansmodultimate.common.types.BladeEffects;
import com.mojang.blaze3d.vertex.VertexConsumer;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Lightning around a blade or the tip of an electric weapon: arcs that wind along it and writhe from one shape into the
 * next, and short forks that leap off them. It follows the weapon and is made anew every frame from the time alone.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class BladeLightning
{
    /** Points of an arc and of a fork */
    private static final int ARC_POINTS = 9;
    private static final int FORK_POINTS = 4;
    /** Ticks in which an arc writhes into its next shape, and after which a fork leaps from another place */
    private static final float SHAPE_TICKS = 2.4F;
    private static final float FORK_TICKS = 1.6F;
    /** How far the arcs stay away from the middle of the blade, as a share of their reach */
    private static final float INNER_SHARE = 0.45F;
    /** How fast the arcs wander around the blade, in radians per tick */
    private static final float WANDER = 0.07F;
    /** Half the width of an arc, as a share of its reach */
    private static final float WIDTH_SHARE = 0.055F;
    /** The layers of an arc, from the wide halo to the white core: width, strength and share of white */
    private static final float[][] LAYERS = {{4.5F, 0.34F, 0F}, {1.5F, 0.85F, 0.15F}, {0.6F, 1F, 0.9F}};
    /** Distance in blocks beyond which only the arcs themselves are drawn */
    private static final float DETAIL_DISTANCE = 24F;
    /** After an hour the time starts over, which keeps it exact */
    private static final long TIME_CYCLE_MILLIS = 3_600_000L;
    private static final float MILLIS_PER_TICK = 50F;
    private static final float MIN_LENGTH = 1.0E-4F;

    /**
     * A bolt of lightning. Y runs along the blade from its base, X and Z lie across it, all in model units.
     *
     * @param end
     *            the strength at the last point, as a share of that at the first
     */
    record Bolt(List<Vector3f> points, float width, float strength, float end)
    {}

    /** Ticks with their fraction, for {@link #bolts}. */
    static float time(long millis)
    {
        return Math.floorMod(millis, TIME_CYCLE_MILLIS) / MILLIS_PER_TICK;
    }

    /** The bolts at this time around a blade of this length, the same ones for the same seed. */
    static List<Bolt> bolts(BladeEffects.Lightning lightning, float length, int seed, float time, boolean withForks)
    {
        List<Bolt> bolts = new ArrayList<>();
        float width = lightning.size() * WIDTH_SHARE;
        for (int arc = 0; arc < lightning.arcs(); arc++)
        {
            // Neighbours change their shapes at different times
            float shapes = time / SHAPE_TICKS + arc * 0.37F;
            int shape = Mth.floor(shapes);
            float share = shapes - shape;
            share = share * share * (3F - 2F * share);
            List<Vector3f> before = arc(lightning, length, seed, arc, shape, time);
            List<Vector3f> after = arc(lightning, length, seed, arc, shape + 1, time);
            for (int i = 0; i < before.size(); i++)
                before.get(i).lerp(after.get(i), share);
            bolts.add(new Bolt(before, width, 0.55F + 0.45F * chance(seed, 100 + arc, Mth.floor(time / 1.1F)).nextFloat(), 0.8F));
            if (withForks)
                bolts.add(fork(before, lightning.size(), width, chance(seed, 200 + arc, Mth.floor(time / FORK_TICKS + arc * 0.61F))));
        }
        return bolts;
    }

    private static List<Vector3f> arc(BladeEffects.Lightning lightning, float length, int seed, int arc, int shape, float time)
    {
        Random chance = chance(seed, arc, shape);
        float direction = arc % 2 == 0 ? 1F : -1F;
        float start = Mth.TWO_PI * arc / lightning.arcs() + direction * WANDER * time + (chance.nextFloat() - 0.5F);
        float turn = direction * (0.8F + 1.6F * chance.nextFloat());
        List<Vector3f> points = new ArrayList<>(ARC_POINTS);
        for (int i = 0; i < ARC_POINTS; i++)
        {
            boolean end = i == 0 || i == ARC_POINTS - 1;
            float share = (float) i / (ARC_POINTS - 1);
            float along = end ? share : share + (chance.nextFloat() - 0.5F) * 0.8F / (ARC_POINTS - 1);
            float angle = start + turn * share + (chance.nextFloat() - 0.5F) * 0.9F;
            float distance = lightning.size() * (end ? INNER_SHARE : Mth.lerp(chance.nextFloat(), INNER_SHARE, 1F));
            points.add(new Vector3f(Mth.cos(angle) * distance, along * length, Mth.sin(angle) * distance));
        }
        return points;
    }

    /** A short bolt that leaves an arc outwards and fades out. */
    private static Bolt fork(List<Vector3f> arc, float size, float width, Random chance)
    {
        Vector3f from = arc.get(1 + chance.nextInt(arc.size() - 2));
        Vector3f step = new Vector3f(from.x, (chance.nextFloat() - 0.5F) * 2F * size, from.z).normalize(size * (0.5F + 0.7F * chance.nextFloat()) / (FORK_POINTS - 1));
        List<Vector3f> points = new ArrayList<>(FORK_POINTS);
        for (int i = 0; i < FORK_POINTS; i++)
        {
            float aside = i == 0 ? 0F : step.length() * 0.9F;
            points.add(new Vector3f(step).mul(i).add(from).add((chance.nextFloat() - 0.5F) * aside, (chance.nextFloat() - 0.5F) * aside, (chance.nextFloat() - 0.5F) * aside));
        }
        return new Bolt(points, width * 0.7F, 0.5F + 0.5F * chance.nextFloat(), 0F);
    }

    private static Random chance(int seed, int index, int step)
    {
        return new Random(Mth.getSeed(seed, index, step));
    }

    /**
     * Draws the lightning around the blade between these ends, which are in blocks and in the space of the pose.
     *
     * @param strength
     *            brightness of all bolts, from 0 to 1
     */
    static void render(BladeEffects.Lightning lightning, Vector3f base, Vector3f tip, int seed, long millis, float strength, boolean perspective, Matrix4f pose, MultiBufferSource buffers)
    {
        Vector3f axis = new Vector3f(tip).sub(base);
        float length = axis.length();
        if (length < MIN_LENGTH || strength <= 0F)
            return;
        axis.div(length);
        // Fixed to the weapon, so the arcs turn with it
        Vector3f across = new Vector3f(axis).cross(Math.abs(axis.y) < 0.9F ? new Vector3f(0F, 1F, 0F) : new Vector3f(1F, 0F, 0F)).normalize();
        Vector3f other = new Vector3f(axis).cross(across);
        float modelUnit = (float) Math.cbrt(Math.abs(pose.determinant3x3())) / 16F;
        boolean detailed = !perspective || pose.transformPosition(new Vector3f(base)).length() < DETAIL_DISTANCE;

        VertexConsumer consumer = buffers.getBuffer(CustomRenderType.entityEmissiveAdditiveNoDepthWrite(WhiteTexture.get()));
        for (Bolt bolt : bolts(lightning, length * 16F, seed, time(millis), detailed))
        {
            List<Vector3f> points = new ArrayList<>(bolt.points().size());
            for (Vector3f point : bolt.points())
            {
                Vector3f place = new Vector3f(base).add(new Vector3f(across).mul(point.x / 16F)).add(new Vector3f(axis).mul(point.y / 16F)).add(new Vector3f(other).mul(point.z / 16F));
                points.add(pose.transformPosition(place));
            }
            List<Vector3f> sides = sides(points, perspective);
            for (int layer = detailed ? 0 : 1; layer < LAYERS.length; layer++)
                ribbon(consumer, lightning, bolt, points, sides, LAYERS[layer], modelUnit, strength);
        }
    }

    /** The direction across the bolt at each point, in the plane that faces the camera. */
    private static List<Vector3f> sides(List<Vector3f> points, boolean perspective)
    {
        List<Vector3f> sides = new ArrayList<>(points.size());
        for (int i = 0; i < points.size(); i++)
        {
            Vector3f along = new Vector3f(points.get(Math.min(i + 1, points.size() - 1))).sub(points.get(Math.max(i - 1, 0)));
            Vector3f view = perspective ? new Vector3f(points.get(i)) : new Vector3f(0F, 0F, 1F);
            Vector3f side = along.cross(view);
            // A bolt that points straight at the camera has no width there
            sides.add(side.lengthSquared() < 1.0E-12F ? new Vector3f() : side.normalize());
        }
        return sides;
    }

    /** One layer of a bolt, brightest in its middle and fading out to both sides. */
    @SuppressWarnings("java:S107") // One argument per part of the render state
    private static void ribbon(VertexConsumer consumer, BladeEffects.Lightning lightning, Bolt bolt, List<Vector3f> points, List<Vector3f> sides, float[] layer, float modelUnit, float strength)
    {
        float red = Mth.lerp(layer[2], lightning.red(), 1F);
        float green = Mth.lerp(layer[2], lightning.green(), 1F);
        float blue = Mth.lerp(layer[2], lightning.blue(), 1F);
        int last = points.size() - 1;
        for (int i = 0; i < last; i++)
        {
            float share = Mth.lerp((float) i / last, 1F, bolt.end());
            float nextShare = Mth.lerp((i + 1F) / last, 1F, bolt.end());
            float width = bolt.width() * layer[0] * modelUnit * (0.35F + 0.65F * share);
            float nextWidth = bolt.width() * layer[0] * modelUnit * (0.35F + 0.65F * nextShare);
            float bright = strength * bolt.strength() * layer[1] * share;
            float nextBright = strength * bolt.strength() * layer[1] * nextShare;
            for (int side = -1; side <= 1; side += 2)
            {
                BladeEffectRenderer.vertex(consumer, points.get(i), sides.get(i), 0F, red, green, blue, bright);
                BladeEffectRenderer.vertex(consumer, points.get(i), sides.get(i), side * width, red, green, blue, 0F);
                BladeEffectRenderer.vertex(consumer, points.get(i + 1), sides.get(i + 1), side * nextWidth, red, green, blue, 0F);
                BladeEffectRenderer.vertex(consumer, points.get(i + 1), sides.get(i + 1), 0F, red, green, blue, nextBright);
            }
        }
    }
}
