package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.common.abilities.AbilityPush;
import com.flansmodultimate.common.types.AbilityType;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** A push along the line of sight: a curved front of wisps with a glowing rim that runs away from the caster, echoes behind it and streaks around it. */
final class PushConeEffect extends ConeEffect
{
    private static final int LINGER_TICKS = 9;
    private static final int SEGMENTS = 28;
    private static final int FLARE_TICKS = 5;

    private final Vec3 hand;
    private final int runTicks;
    private final List<Streak> streaks = new ArrayList<>();

    /** A line drawn along with the front: its direction, when it starts, how fast it runs and how long it is. */
    private record Streak(Vec3 direction, float start, float speed, float length, float width)
    {}

    PushConeEffect(ClientLevel world, int seed, AbilityType type, int level, Vec3 origin, Vec3 look, Vec3 hand, float power)
    {
        super(world, seed, type, level, origin, look, power);
        this.hand = hand;
        runTicks = Mth.ceil(range / AbilityPush.WAVE_SPEED);
        for (int i = 0; i < 8 + level * 9; i++)
            streaks.add(new Streak(direction(angle * Math.sqrt(random.nextDouble()) * 1.05D, random.nextDouble() * Mth.TWO_PI), random.nextFloat() * 1.6F, 0.8F + random.nextFloat() * 0.35F,
                1F + random.nextFloat() * (0.8F + level * 0.35F), 0.02F + random.nextFloat() * 0.025F));
    }

    @Override
    int duration()
    {
        return runTicks + LINGER_TICKS;
    }

    @Override
    Vec3 centre()
    {
        return origin.add(look.scale(front(age) * 0.7D));
    }

    /** How far the front has run: at its speed to the end of the range, and then slowly a little further. */
    private float front(float time)
    {
        float run = time * AbilityPush.WAVE_SPEED;
        return run <= range ? run : range + 1.4F * (1F - (float) Math.exp((range - run) / 5F));
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        float front = front(time);
        float strength = power * fade(time, runTicks * 0.75F, duration());
        int segments = Math.max(12, Math.round(SEGMENTS * detail));
        int echoes = Math.min(3, level);
        for (int echo = 0; echo <= echoes; echo++)
        {
            float distance = front - echo * (0.55F + 0.12F * level);
            if (distance > 0.4F)
                shell(canvas, distance, time, segments, strength * (float) Math.pow(0.52D, echo));
        }
        rim(canvas, front, time, segments, strength);
        if (level >= 3)
            rim(canvas, front * 0.86F, time + 40F, segments, strength * 0.45F);
        streaks(canvas, time, strength);
        float flare = power * fade(time, 0F, FLARE_TICKS);
        double size = (0.22D + 0.07D * level) * (1D + time * 0.35D);
        canvas.spot(hand, size * 2D, colour.times(0.7F * flare));
        canvas.spot(hand, size, colour.whiter(0.7F).times(flare));
    }

    private void streaks(GlowCanvas canvas, float time, float strength)
    {
        for (Streak streak : streaks)
        {
            float run = front(Math.max(0F, time - streak.start)) * streak.speed;
            float tail = Math.max(0.6F, run - streak.length);
            if (run <= tail)
                continue;
            canvas.line(origin.add(streak.direction.scale(tail)), origin.add(streak.direction.scale(run)), streak.width * 0.4D, streak.width, colour.times(0F),
                colour.whiter(0.5F).times(strength * 0.8F));
        }
    }

    @Override
    void tick()
    {
        if (age > runTicks)
            return;
        float front = Math.min(range, age * AbilityPush.WAVE_SPEED);
        for (int i = 0; i < level * 2; i++)
        {
            Vec3 direction = direction(angle * Math.sqrt(random.nextDouble()), random.nextDouble() * Mth.TWO_PI);
            Vec3 at = origin.add(direction.scale(front * (0.7D + 0.3D * random.nextDouble())));
            AbilityGround.stir(world, at, look.multiply(1D, 0D, 1D).scale(0.12D + 0.06D * level).add(0D, 0.08D, 0D), level, i % 2 == 0);
        }
    }

    @Override
    Glow glow()
    {
        return new Glow(origin.add(look.scale(front(age) * 0.8D)), Math.round((7 + level) * fade(age, runTicks, duration())));
    }
}
