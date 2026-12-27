package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.common.types.AbilityType;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** A pull along the line of sight: rings that close in on the hand, streaks that rush into it, and ribbons of light that reel in the targets. */
final class PullEffect extends ConeEffect
{
    private static final int RUN_TICKS = 9;
    private static final int RING_DELAY = 2;
    private static final int GRASP_TICKS = 14;
    private static final int LINGER_TICKS = 6;
    private static final int SEGMENTS = 24;
    private static final int RIBBON_POINTS = 14;
    /** Share of the range at which a ring has run into the hand. */
    private static final float NEAREST = 0.04F;

    private final int[] targets;
    private final int rings;
    private final List<Streak> streaks = new ArrayList<>();

    /** A line that rushes towards the hand: where it comes from, when it starts and how thick it is. */
    private record Streak(Vec3 direction, float start, float from, float width)
    {}

    PullEffect(ClientLevel world, int seed, AbilityType type, int level, Vec3 hand, Vec3 look, int[] targets, float power)
    {
        super(world, seed, type, level, hand, look, power);
        this.targets = targets;
        rings = 2 + level;
        for (int i = 0; i < 12 + level * 10; i++)
            streaks.add(new Streak(direction(angle * Math.sqrt(random.nextDouble()) * 1.1D, random.nextDouble() * Mth.TWO_PI), random.nextFloat() * rings * RING_DELAY, 0.55F + random.nextFloat() * 0.45F,
                0.02F + random.nextFloat() * 0.03F));
    }

    @Override
    int duration()
    {
        return Math.max(GRASP_TICKS, rings * RING_DELAY + RUN_TICKS) + LINGER_TICKS;
    }

    @Override
    Vec3 centre()
    {
        return origin.add(look.scale(range * 0.3D));
    }

    /** Share of the range something has left after this time: it starts slowly and falls into the hand. */
    private static float left(float time)
    {
        float run = Mth.clamp(time / RUN_TICKS, 0F, 1F);
        return 1F - run * run;
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        int segments = Math.max(12, Math.round(SEGMENTS * detail));
        for (int ring = 0; ring < rings; ring++)
        {
            float own = time - ring * RING_DELAY;
            float left = left(own);
            if (own <= 0F || left <= NEAREST)
                continue;
            float strength = power * rise(own, 0F, 3F) * (0.45F + 0.55F * (1F - left));
            shell(canvas, range * left, -time, segments, strength * 0.55F);
            rim(canvas, range * left, -time + ring * 17F, segments, strength * 0.8F);
        }
        for (Streak streak : streaks)
        {
            float own = time - streak.start;
            float head = left(own) * streak.from;
            float tail = left(own - 1.6F) * streak.from;
            if (own > 0F && tail > head)
                canvas.line(origin.add(streak.direction.scale(tail * range)), origin.add(streak.direction.scale(head * range)), streak.width * 0.3D, streak.width, colour.times(0F),
                    colour.whiter(0.5F).times(power * 0.85F));
        }
        for (int target : targets)
            ribbon(canvas, world.getEntity(target), time);
        hand(canvas, time);
    }

    /** The hand glows brighter with all that runs into it. */
    private void hand(GlowCanvas canvas, float time)
    {
        float strength = power * rise(time, 0F, RUN_TICKS) * fade(time, duration() - LINGER_TICKS - 3F, duration());
        double size = (0.2D + 0.06D * level) * (1D + 0.15D * Mth.sin(time * 1.9F));
        canvas.spot(origin, size * 2.2D, colour.times(0.7F * strength));
        canvas.spot(origin, size, colour.whiter(0.7F).times(strength));
    }

    /** Two twisted lines of light between the hand and a target, which tighten while it comes. */
    private void ribbon(GlowCanvas canvas, Entity target, float time)
    {
        float strength = power * rise(time, 0F, 2F) * fade(time, 4F, GRASP_TICKS);
        if (target == null || strength < 0.02F)
            return;
        Vec3 way = target.getBoundingBox().getCenter().subtract(origin);
        Vec3 aside = way.cross(new Vec3(0D, 1D, 0D));
        aside = aside.lengthSqr() < 1.0E-4D ? new Vec3(1D, 0D, 0D) : aside.normalize();
        Vec3 above = aside.cross(way).normalize();
        double wide = Math.min(0.6D, way.length() * 0.06D) * fade(time, 0F, GRASP_TICKS + 6F);
        for (int turn = -1; turn <= 1; turn += 2)
        {
            List<Vec3> line = new ArrayList<>(RIBBON_POINTS + 1);
            for (int i = 0; i <= RIBBON_POINTS; i++)
            {
                double share = (double) i / RIBBON_POINTS;
                double twist = share * 9D + time * 0.9D;
                double reach = wide * Math.sin(share * Math.PI) * turn;
                line.add(origin.add(way.scale(share)).add(aside.scale(Math.cos(twist) * reach)).add(above.scale(Math.sin(twist) * reach)));
            }
            canvas.taper(line, 0.16D, 0.3D, colour.times(strength * 0.7F), colour.times(strength * 0.35F));
            canvas.taper(line, 0.045D, 0.09D, colour.whiter(0.75F).times(strength), colour.whiter(0.4F).times(strength * 0.6F));
        }
        canvas.spot(target.getBoundingBox().getCenter(), target.getBbHeight() * 0.7D, colour.times(strength * 0.35F));
    }

    @Override
    void tick()
    {
        if (age > RUN_TICKS + rings * RING_DELAY)
            return;
        for (int i = 0; i < level * 2; i++)
        {
            Vec3 direction = direction(angle * Math.sqrt(random.nextDouble()), random.nextDouble() * Mth.TWO_PI);
            Vec3 at = origin.add(direction.scale(range * (0.2D + 0.8D * random.nextDouble())));
            AbilityGround.stir(world, at, look.multiply(1D, 0D, 1D).scale(-0.14D - 0.06D * level).add(0D, 0.1D, 0D), level, i % 2 == 0);
        }
    }

    @Override
    Glow glow()
    {
        return new Glow(origin, Math.round((7 + level) * fade(age, RUN_TICKS + 4F, duration())));
    }
}
