package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.types.AbilityType;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Lightning in the two colours of an ability: a white core, light around it, and a wide glow in the second colour. */
final class Arcs
{
    /** Ticks after which a small arc jumps to another place. */
    private static final float JUMP_TICKS = 1.6F;
    private static final int CRAWL_POINTS = 7;
    /** Detail below which only the bolts themselves are drawn. */
    private static final float SPARSE = 0.6F;

    private final Light colour;
    private final Light halo;

    Arcs(AbilityType type)
    {
        colour = Light.of(type.getColour());
        halo = Light.of(type.getGlowColour());
    }

    /** A seed made of others, none like its neighbours. */
    static long mix(long seed, long first, long second)
    {
        long mixed = seed * 0x9E3779B97F4A7C15L + first * 0xC2B2AE3D27D4EB4FL + second * 0x165667B19E3779F9L;
        mixed = (mixed ^ mixed >>> 32) * 0xD6E8FEB86659FD93L;
        return mixed ^ mixed >>> 32;
    }

    /** The brightness of something electric, which never rests. */
    static float flicker(long seed, float time)
    {
        return 0.72F + 0.28F * new Random(mix(seed, (long) (time / 1.3F), 7L)).nextFloat();
    }

    /** A bolt that writhes from one shape into the next after every period. */
    static List<Vec3> writhe(long seed, float time, float period, Vec3 from, Vec3 to, int bends, double spread)
    {
        long shape = (long) Math.floor(time / period);
        float share = time / period - shape;
        List<Vec3> before = GlowCanvas.bolt(new Random(mix(seed, shape, 1L)), from, to, bends, spread);
        List<Vec3> after = GlowCanvas.bolt(new Random(mix(seed, shape + 1L, 1L)), from, to, bends, spread);
        List<Vec3> points = new ArrayList<>(before.size());
        for (int i = 0; i < before.size(); i++)
            points.add(before.get(i).lerp(after.get(i), share * share * (3F - 2F * share)));
        return points;
    }

    /** Draws a bolt that ends in this share of the strength it begins with. */
    void bolt(GlowCanvas canvas, List<Vec3> points, double width, float strength, float end, float detail)
    {
        if (strength < 0.01F)
            return;
        double tip = width * (0.35D + 0.65D * end);
        if (detail > SPARSE)
            canvas.taper(points, width * 4.5D, tip * 4.5D, halo.times(strength * 0.3F), halo.times(strength * end * 0.3F));
        canvas.taper(points, width * 1.4D, tip * 1.4D, colour.times(strength * 0.8F), colour.times(strength * end * 0.8F));
        canvas.taper(points, width * 0.45D, tip * 0.45D, Light.WHITE.times(strength), colour.whiter(0.7F).times(strength * end));
    }

    /** Side arms that leave a bolt in its direction and fade out. */
    void branches(GlowCanvas canvas, long seed, float time, List<Vec3> trunk, int count, double reach, double width, float strength, float detail)
    {
        if (detail <= SPARSE)
            return;
        for (int i = 0; i < count; i++)
        {
            Random chance = jump(seed, i, time);
            int start = 1 + chance.nextInt(Math.max(1, trunk.size() - 2));
            Vec3 from = trunk.get(start);
            Vec3 along = trunk.get(trunk.size() - 1).subtract(trunk.get(0));
            double length = reach * (0.4D + 0.6D * chance.nextDouble());
            Vec3 to = from.add(along.normalize().add(aside(chance, 0.9D)).normalize().scale(length));
            bolt(canvas, GlowCanvas.bolt(chance, from, to, 3, 0.22D), width * 0.5D, strength * 0.8F, 0F, detail);
        }
    }

    /** Small arcs that crawl over an entity and down to the ground. */
    void crawl(GlowCanvas canvas, long seed, float time, Entity entity, int count, float strength, float detail)
    {
        float partial = time - (float) Math.floor(time);
        Vec3 feet = entity.getPosition(partial);
        AABB box = entity.getBoundingBox();
        double wide = box.getXsize() * 0.5D;
        double deep = box.getZsize() * 0.5D;
        double high = box.getYsize();
        int arcs = Math.max(1, Math.round(count * detail));
        for (int i = 0; i < arcs; i++)
        {
            Random chance = jump(seed, i, time);
            double around = chance.nextDouble() * Mth.TWO_PI;
            double turn = (chance.nextBoolean() ? 1D : -1D) * (0.8D + chance.nextDouble() * 1.4D);
            double from = chance.nextDouble();
            double to = Mth.clamp(from + (chance.nextDouble() - 0.5D) * 0.9D, 0.05D, 1.05D);
            List<Vec3> points = new ArrayList<>(CRAWL_POINTS);
            for (int point = 0; point < CRAWL_POINTS; point++)
            {
                double share = (double) point / (CRAWL_POINTS - 1);
                double angle = around + turn * share + (chance.nextDouble() - 0.5D) * 0.5D;
                double out = 1.12D + chance.nextDouble() * 0.4D;
                points.add(feet.add(Math.cos(angle) * wide * out, high * (Mth.lerp(share, from, to) + (chance.nextDouble() - 0.5D) * 0.14D), Math.sin(angle) * deep * out));
            }
            bolt(canvas, points, 0.035D, strength, 0.5F, detail);
        }
        canvas.spot(feet.add(0D, high * 0.55D, 0D), Math.max(high, wide * 2D) * 0.85D, halo.times(strength * 0.3F));
        for (int i = 0; i < 2 && entity.onGround() && detail > SPARSE; i++)
        {
            Random chance = jump(seed, 40L + i, time);
            double angle = chance.nextDouble() * Mth.TWO_PI;
            Vec3 start = feet.add(Math.cos(angle) * wide, high * 0.25D, Math.sin(angle) * deep);
            Vec3 end = feet.add(Math.cos(angle) * (wide + 0.9D), 0.05D, Math.sin(angle) * (deep + 0.9D));
            bolt(canvas, GlowCanvas.bolt(chance, start, end, 3, 0.25D), 0.03D, strength * 0.8F, 0.2F, detail);
        }
    }

    /** Short arcs in all directions from a point, such as where lightning meets a wall or a blade. */
    void burst(GlowCanvas canvas, long seed, float time, Vec3 at, int count, double reach, float strength, float detail)
    {
        for (int i = 0; i < count; i++)
        {
            Random chance = jump(seed, 60L + i, time);
            Vec3 to = at.add(aside(chance, 2D).normalize().scale(reach * (0.4D + 0.6D * chance.nextDouble())));
            bolt(canvas, GlowCanvas.bolt(chance, at, to, 3, 0.25D), 0.028D, strength, 0F, detail);
        }
        shine(canvas, at, reach * 0.6D, strength * flicker(seed, time));
    }

    /** A spot in both colours with a white middle. */
    void shine(GlowCanvas canvas, Vec3 at, double radius, float strength)
    {
        canvas.spot(at, radius * 1.8D, halo.times(strength * 0.45F));
        canvas.spot(at, radius, colour.times(strength * 0.75F));
        canvas.spot(at, radius * 0.4D, Light.WHITE.times(strength));
    }

    /** The chance of a small arc, which is another one after each jump, and not at the same time as its neighbours. */
    private static Random jump(long seed, long index, float time)
    {
        return new Random(mix(seed, index, (long) Math.floor(time / JUMP_TICKS + index * 0.37F)));
    }

    static Vec3 aside(Random chance, double reach)
    {
        return new Vec3((chance.nextDouble() - 0.5D) * reach, (chance.nextDouble() - 0.5D) * reach, (chance.nextDouble() - 0.5D) * reach);
    }
}
