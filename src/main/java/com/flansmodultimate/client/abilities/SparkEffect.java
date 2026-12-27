package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** A small burst where something is turned back or hits a wall: a ring that opens across a direction, and sparks away along it. */
final class SparkEffect extends AbilityEffect
{
    private static final int DURATION = 9;
    private static final int RING_POINTS = 24;

    private final Vec3 at;
    private final Vec3 right;
    private final Vec3 up;
    private final Light colour;
    private final float size;
    private final float power;
    private final List<Vec3> sparks = new ArrayList<>();

    SparkEffect(ClientLevel world, int seed, int rgb, Vec3 at, Vec3 direction, float size, float power)
    {
        super(world, seed);
        this.at = at;
        this.size = size;
        this.power = power;
        colour = Light.of(rgb);
        Vec3 along = direction.lengthSqr() < 1.0E-6D ? new Vec3(0D, 1D, 0D) : direction.normalize();
        Vec3 side = along.cross(Math.abs(along.y) < 0.9D ? new Vec3(0D, 1D, 0D) : new Vec3(1D, 0D, 0D)).normalize();
        right = side;
        up = side.cross(along);
        for (int i = 0; i < 14; i++)
        {
            double around = random.nextDouble() * Mth.TWO_PI;
            double wide = random.nextDouble() * 0.9D;
            sparks.add(along.add(right.scale(Math.cos(around) * wide)).add(up.scale(Math.sin(around) * wide)).normalize().scale(0.6D + random.nextDouble()));
        }
    }

    @Override
    int duration()
    {
        return DURATION;
    }

    @Override
    Vec3 centre()
    {
        return at;
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        float strength = power * fade(time, 0F, DURATION);
        double radius = size * (0.25D + 1.1D * (1D - Math.exp(-time / 3D)));
        List<Vec3> ring = new ArrayList<>(RING_POINTS);
        for (int i = 0; i < RING_POINTS; i++)
        {
            double around = (double) i / RING_POINTS * Mth.TWO_PI;
            ring.add(at.add(right.scale(Math.cos(around) * radius)).add(up.scale(Math.sin(around) * radius)));
        }
        canvas.path(ring, true, size * 0.16D, colour.times(strength * 0.8F));
        canvas.path(ring, true, size * 0.05D, colour.whiter(0.7F).times(strength));
        for (Vec3 spark : sparks)
        {
            double run = size * 1.7D * (1D - Math.exp(-time / 3.5D));
            canvas.line(at.add(spark.scale(run * 0.55D)), at.add(spark.scale(run)), 0.01D, size * 0.035D, colour.times(0F), colour.whiter(0.5F).times(strength));
        }
        canvas.spot(at, size * 1.1D, colour.times(strength * 0.8F));
        canvas.spot(at, size * 0.5D, Light.WHITE.times(strength * strength));
    }

    @Override
    Glow glow()
    {
        return new Glow(at, Math.round(9F * fade(age, 0F, DURATION)));
    }
}
