package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.abilities.AbilityPush;
import com.flansmodultimate.common.types.AbilityType;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * A push in all directions: a dome of light that bursts from the caster, walls of light that race over the ground below it, dust and
 * debris in front of them, and lightning that crackles on where the caster stands.
 */
final class PushBurstEffect extends AbilityEffect
{
    private static final int LINGER_TICKS = 22;
    private static final int FLASH_TICKS = 7;
    private static final int DOME_SEGMENTS = 36;
    private static final int GROUND_SEGMENTS = 64;
    private static final int STREAKS = 80;
    private static final int ECHO_DELAY = 5;
    private static final int CRACKLES = 9;

    private final Vec3 origin;
    private final float range;
    private final Light colour;
    private final float power;
    private final int runTicks;
    private final double feet;
    private final Shapes.Ground ground;
    private final List<Streak> streaks = new ArrayList<>();

    private record Streak(Vec3 direction, float start, float speed, float length, float width)
    {}

    PushBurstEffect(ClientLevel world, int seed, AbilityType type, int level, Vec3 origin, double feet, float power)
    {
        super(world, seed);
        this.origin = origin;
        this.feet = feet;
        ground = new Shapes.Ground(world, origin, feet);
        this.power = power;
        range = type.getRange(level);
        colour = Light.of(type.getColour());
        runTicks = Mth.ceil(range / AbilityPush.WAVE_SPEED);
        for (int i = 0; i < STREAKS; i++)
            streaks.add(new Streak(Shapes.onDome(Math.acos(1D - random.nextDouble() * 1.1D), random.nextDouble() * Mth.TWO_PI), random.nextFloat() * 2F, 0.75F + random.nextFloat() * 0.4F,
                1.5F + random.nextFloat() * 3F, 0.025F + random.nextFloat() * 0.035F));
    }

    @Override
    int duration()
    {
        return runTicks + LINGER_TICKS;
    }

    @Override
    Vec3 centre()
    {
        return origin;
    }

    /** How far the wave has run: at its speed at first, and slower and slower beyond the range. */
    private float front(float time)
    {
        float run = Math.max(0F, time) * AbilityPush.WAVE_SPEED;
        return run <= range ? run : range + 3F * (1F - (float) Math.exp((range - run) / 9F));
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        float front = front(time);
        float dome = power * fade(time, runTicks * 0.6F, runTicks + 9F);
        int segments = Math.max(16, Math.round(DOME_SEGMENTS * detail));
        Shapes.dome(canvas, origin, colour, front, time, segments, dome);
        Shapes.dome(canvas, origin, colour, front * 0.82F, time + 30F, segments, dome * 0.5F);
        Shapes.dome(canvas, origin, colour, front * 0.6F, time + 60F, segments, dome * 0.25F);

        int corners = Math.max(24, Math.round(GROUND_SEGMENTS * detail));
        ground.wall(canvas, colour, front, time, corners, power * fade(time, runTicks * 0.8F, runTicks + 10F), 2.6F);
        if (time > ECHO_DELAY)
            ground.wall(canvas, colour, front(time - ECHO_DELAY) * 0.9F, time + 50F, corners, power * 0.55F * fade(time - ECHO_DELAY, runTicks * 0.6F, runTicks + 8F), 1.3F);

        for (Streak streak : streaks)
        {
            float run = front(time - streak.start) * streak.speed;
            float tail = Math.max(0.8F, run - streak.length);
            if (run > tail)
                canvas.beam(origin.add(streak.direction.scale(tail)), origin.add(streak.direction.scale(run)), streak.width, colour.times(0F), colour.whiter(0.4F).times(dome * 0.9F));
        }
        flash(canvas, time);
        crackle(canvas, time);
    }

    private void flash(GlowCanvas canvas, float time)
    {
        float strength = power * fade(time, 0F, FLASH_TICKS);
        // Right at the camera it would be nothing but a white screen.
        float near = Mth.clamp((float) canvas.getCameraPosition().distanceTo(origin) / 3F, 0.12F, 1F);
        canvas.spot(origin, 3.5D + time * 1.1D, colour.times(strength * near));
        canvas.spot(origin, 1.6D + time * 0.4D, colour.whiter(0.8F).times(strength * near));
    }

    /** Short bolts that jump over the ground around the caster after the burst, others every two ticks. */
    private void crackle(GlowCanvas canvas, float time)
    {
        float strength = power * fade(time, 4F, duration());
        if (strength < 0.02F)
            return;
        Random chance = new Random(seed * 31L + (int) (time / 2F));
        for (int i = 0; i < CRACKLES; i++)
        {
            double around = chance.nextDouble() * Mth.TWO_PI;
            double from = 0.6D + chance.nextDouble() * 3.5D;
            double reach = 0.8D + chance.nextDouble() * 1.6D;
            Vec3 start = ground.at(Math.cos(around) * from, Math.sin(around) * from);
            double turned = around + (chance.nextDouble() - 0.5D) * 1.2D;
            Vec3 end = ground.at(Math.cos(turned) * (from + reach), Math.sin(turned) * (from + reach));
            if (start == null || end == null)
                continue;
            List<Vec3> bolt = GlowCanvas.bolt(chance, start, end.add(0D, chance.nextDouble() * 0.6D, 0D), 3, 0.22D);
            canvas.path(bolt, false, 0.11D, colour.times(strength * 0.8F));
            canvas.path(bolt, false, 0.035D, Light.WHITE.times(strength));
        }
    }

    @Override
    void tick()
    {
        if (age > runTicks + 1)
            return;
        float front = Math.min(range, age * AbilityPush.WAVE_SPEED);
        int places = Math.min(40, 10 + Math.round(front * 2F));
        double turn = random.nextDouble() * Mth.TWO_PI;
        for (int i = 0; i < places; i++)
        {
            double around = turn + (double) i / places * Mth.TWO_PI;
            Vec3 outwards = new Vec3(Math.cos(around), 0D, Math.sin(around));
            Vec3 at = new Vec3(origin.x, feet, origin.z).add(outwards.scale(front));
            AbilityGround.stir(world, at, outwards.scale(0.35D).add(0D, 0.22D, 0D), 4, true);
        }
    }

    @Override
    Glow glow()
    {
        return new Glow(origin, Math.round(15F * fade(age, runTicks, duration())));
    }
}
