package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.abilities.StoppedProjectiles;
import com.flansmodultimate.common.types.AbilityType;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** The air dented around a projectile that hangs still: rings across its way that tremble, and a streak where it came from. */
final class StoppedEffect extends AbilityEffect
{
    private static final int FADE_TICKS = 5;
    private static final int RING_POINTS = 20;

    private final Entity projectile;
    private final Vec3 at;
    private final Vec3 along;
    private final Vec3 right;
    private final Vec3 up;
    private final Light colour;
    private final Light halo;
    private final float power;
    private int overAt = -1;

    StoppedEffect(ClientLevel world, int seed, AbilityType type, Entity projectile, Vec3 at, Vec3 velocity, float power)
    {
        super(world, seed);
        this.projectile = projectile;
        this.at = at;
        this.power = power;
        along = velocity.lengthSqr() < 1.0E-8D ? new Vec3(0D, 0D, 1D) : velocity.normalize();
        right = along.cross(Math.abs(along.y) < 0.95D ? new Vec3(0D, 1D, 0D) : new Vec3(1D, 0D, 0D)).normalize();
        up = right.cross(along);
        colour = Light.of(type.getColour());
        halo = Light.of(type.getGlowColour());
    }

    @Override
    int duration()
    {
        return overAt < 0 ? Integer.MAX_VALUE : overAt + FADE_TICKS;
    }

    @Override
    Vec3 centre()
    {
        return at;
    }

    @Override
    void tick()
    {
        if (overAt < 0 && !StoppedProjectiles.isStopped(projectile))
            overAt = age;
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        float strength = power * rise(time, 0F, 1F) * (overAt < 0 ? 1F : fade(time, overAt, (float) overAt + FADE_TICKS));
        if (strength < 0.01F)
            return;
        float shock = fade(time, 0F, 9F);
        for (int ring = 0; ring < 3; ring++)
        {
            double out = 0.16D + 0.15D * ring + (1D - shock) * 0.08D * ring + 0.02D * Mth.sin(time * 0.8F + ring * 2F);
            Vec3 middle = at.add(along.scale(0.12D - 0.13D * ring));
            List<Vec3> points = new ArrayList<>(RING_POINTS);
            for (int i = 0; i < RING_POINTS; i++)
            {
                double angle = (double) i / RING_POINTS * Mth.TWO_PI;
                points.add(middle.add(right.scale(Math.cos(angle) * out)).add(up.scale(Math.sin(angle) * out)));
            }
            float bright = strength * (0.55F - 0.13F * ring + 0.45F * shock);
            canvas.path(points, true, 0.05D, halo.times(bright * 0.6F));
            canvas.path(points, true, 0.014D, colour.whiter(0.4F).times(bright));
        }
        canvas.spot(at, 0.42D + 0.5D * shock, colour.times(strength * (0.3F + 0.6F * shock)));
        canvas.line(at, at.subtract(along.scale(1.1D)), 0.06D, 0.02D, colour.times(strength * 0.45F), colour.times(0F));
    }
}
