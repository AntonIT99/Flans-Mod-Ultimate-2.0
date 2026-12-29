package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.common.species.Species;
import com.flansmodultimate.common.types.AbilityType;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Random;

/** Somebody who runs faster than the eye can follow: figures of light stay behind them, with streaks along the way they came. */
final class SpeedEffect extends SelfEffect
{
    private static final int FADE_TICKS = 14;
    private static final int RING_TICKS = 12;
    private static final int TRAIL_TICKS = 12;
    /** Blocks in a tick from which it counts as running. */
    private static final double RUNNING = 0.12D;
    private static final int VIEW_STREAKS = 26;
    private static final float AFTERIMAGE_LIGHT = 0.2F;

    private final Vec3 from;
    private final Shapes.Ground ground;
    private final Deque<Vec3> trail = new ArrayDeque<>();
    private final Deque<Left> left = new ArrayDeque<>();
    private Vec3 last;
    private float pace;

    /** A figure that was left behind at a time. */
    private record Left(Afterimage figure, int at)
    {}

    SpeedEffect(ClientLevel world, int seed, AbilityType type, int level, LivingEntity caster, float power)
    {
        super(world, seed, type, level, caster, FADE_TICKS, power);
        from = caster.position();
        last = from;
        ground = new Shapes.Ground(world, from.add(0D, 1D, 0D), from.y);
    }

    /** Ticks a figure can be seen for. */
    private int staying()
    {
        return 5 + 2 * level;
    }

    @Override
    void tick()
    {
        super.tick();
        trail.add(caster.position());
        if (trail.size() > TRAIL_TICKS || !isRunning())
            trail.pollFirst();
        left.removeIf(figure -> age - figure.at > staying());
        // The way that was really made, since a correction by the server moves the old position along.
        Vec3 way = caster.position().subtract(last);
        last = caster.position();
        double run = way.length();
        pace = Mth.lerp(0.35F, pace, isRunning() && run > RUNNING ? 1F : 0F);
        if (age <= 2)
            for (int i = 0; i < 6 + level * 2; i++)
            {
                double around = random.nextDouble() * Mth.TWO_PI;
                Vec3 outwards = new Vec3(Math.cos(around), 0D, Math.sin(around));
                AbilityGround.stir(world, from.add(outwards.scale(0.5D)), outwards.scale(0.15D).add(0D, 0.08D, 0D), 2, true);
            }
        if (!isRunning() || run <= RUNNING)
            return;
        if (caster.onGround())
            AbilityGround.stir(world, caster.position(), way.scale(-0.25D).add(0D, 0.06D, 0D), 1 + level / 2, age % 2 == 0);
        // Of oneself there is nothing to be seen from within.
        if (age % (level >= 4 ? 1 : 2) == 0 && !AbilityPoses.isOwnView(caster) && !Species.isUnseen(caster))
            left.add(new Left(Afterimage.of(caster, 1F), age));
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        float ring = power * fade(time, 1F, RING_TICKS);
        if (ring > 0.01F)
        {
            float radius = (2.2F + 0.6F * level) * (1F - (float) Math.exp(-time / 3F));
            ground.wall(canvas, colour, radius, time, Math.max(18, Math.round(36F * detail)), ring, 0.5F + 0.15F * level);
        }
        for (Left figure : left)
        {
            float life = (time - figure.at) / staying();
            // The newest one still coincides with the body.
            float strength = power * (1F - life) * (1F - life) * rise(life, 0F, 0.2F);
            figure.figure.render(canvas, Vec3.ZERO, colour.times(AFTERIMAGE_LIGHT * (0.6F + 0.12F * level) * strength));
        }
        float strength = strength(time, FADE_TICKS);
        if (AbilityPoses.isOwnView(caster))
            view(canvas, time, strength * pace);
        else
            streaks(canvas, time, strength);
    }

    /** Lines of light behind the body, at different heights. */
    private void streaks(GlowCanvas canvas, float time, float strength)
    {
        if (trail.size() < 3 || strength < 0.01F)
            return;
        List<Vec3> way = new ArrayList<>(trail);
        if (isRunning())
            way.add(caster.getPosition(partial(time)));
        Vec3 along = way.get(way.size() - 1).subtract(way.get(0));
        if (along.horizontalDistance() < 0.5D)
            return;
        Vec3 side = along.cross(new Vec3(0D, 1D, 0D)).normalize();
        int lines = 4 + 2 * level;
        for (int i = 0; i < lines; i++)
        {
            Random chance = new Random(Arcs.mix(seed, i, 3L));
            double tall = caster.getBbHeight() * (0.08D + 0.9D * chance.nextDouble());
            double aside = caster.getBbWidth() * (chance.nextDouble() - 0.5D) * 1.1D;
            List<Vec3> line = new ArrayList<>(way.size());
            for (int point = chance.nextInt(3); point < way.size(); point++)
                line.add(way.get(point).add(side.scale(aside)).add(0D, tall + 0.03D * Mth.sin(time + point + i), 0D));
            List<Vec3> smooth = Shapes.curve(line, 3);
            canvas.taper(smooth, 0.02D, 0.09D, halo.times(0F), halo.times(strength * 0.4F));
            canvas.taper(smooth, 0.005D, 0.022D, colour.times(0F), colour.whiter(0.5F).times(strength * 0.8F));
        }
        canvas.spot(way.get(way.size() - 1).add(0D, caster.getBbHeight() * 0.5D, 0D), caster.getBbHeight() * 0.75D, halo.times(strength * 0.25F));
    }

    /** In the own view the world rushes past at the edges. */
    private void view(GlowCanvas canvas, float time, float strength)
    {
        if (strength < 0.02F)
            return;
        Vec3 view = caster.getViewVector(partial(time));
        Vec3 right = view.cross(new Vec3(0D, 1D, 0D));
        right = right.lengthSqr() < 1.0E-4D ? new Vec3(1D, 0D, 0D) : right.normalize();
        Vec3 up = right.cross(view);
        Vec3 eye = caster.getEyePosition(partial(time));
        for (int i = 0; i < VIEW_STREAKS; i++)
        {
            Random chance = new Random(Arcs.mix(seed, i, 17L));
            float life = (time / (5F + 5F * chance.nextFloat()) + chance.nextFloat()) % 1F;
            double around = chance.nextDouble() * Mth.TWO_PI;
            Vec3 out = right.scale(Math.cos(around) * (2D + chance.nextDouble())).add(up.scale(Math.sin(around) * (1.3D + chance.nextDouble() * 0.7D)));
            double near = 4.5D - life * 4D;
            float bright = strength * 0.5F * Mth.sin(life * Mth.PI);
            canvas.line(eye.add(out).add(view.scale(near)), eye.add(out).add(view.scale(near + 0.8D + 0.25D * level)), 0.012D, 0.004D, colour.whiter(0.4F).times(bright), colour.times(0F));
        }
    }

    @Override
    Glow glow()
    {
        return new Glow(caster.position().add(0D, 1D, 0D), isRunning() ? 4 + level : 0);
    }
}
