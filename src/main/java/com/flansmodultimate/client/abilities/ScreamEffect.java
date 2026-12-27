package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.abilities.AbilityScream;
import com.flansmodultimate.common.types.AbilityType;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Random;

/**
 * A scream one can see: waves of sound that leave the mouth one after the other, for as long as the breath lasts, with lightning between
 * them. High levels scream in all directions, so that domes and walls of light run over the place.
 */
final class ScreamEffect extends ConeEffect
{
    private static final float ALL_AROUND = 180F;
    private static final int SEGMENTS = 26;
    private static final int LINGER_TICKS = 14;
    /** Ticks between two waves of the same scream. */
    private static final float WAVE_TICKS = 2.6F;

    private final int waves;
    private final int runTicks;
    private final boolean allAround;
    private final double feet;
    private final Shapes.Ground ground;
    private final Light halo;
    private final Arcs arcs;
    private final int[] targets;
    @Nullable
    private final LivingEntity caster;

    // One argument per field of the message
    @SuppressWarnings("java:S107")
    ScreamEffect(ClientLevel world, int seed, AbilityType type, int level, Vec3 origin, Vec3 look, double feet, int[] targets, @Nullable LivingEntity caster, float power)
    {
        super(world, seed, type, level, origin, look, power);
        this.feet = feet;
        this.targets = targets;
        this.caster = caster;
        allAround = type.getAngle(level) >= ALL_AROUND;
        waves = 3 + level;
        runTicks = Mth.ceil(range / AbilityScream.WAVE_SPEED);
        ground = new Shapes.Ground(world, origin, feet);
        halo = Light.of(type.getGlowColour());
        arcs = new Arcs(type);
    }

    @Override
    int duration()
    {
        return runTicks + Math.round(waves * WAVE_TICKS) + LINGER_TICKS;
    }

    @Override
    Vec3 centre()
    {
        return allAround ? origin : origin.add(look.scale(Math.min(range, age * AbilityScream.WAVE_SPEED) * 0.6D));
    }

    /** How far a wave has run: to the end of the range at its speed, and fading out a little beyond it. */
    private float front(float time)
    {
        float run = Math.max(0F, time) * AbilityScream.WAVE_SPEED;
        return run <= range ? run : range + 1.5F * (1F - (float) Math.exp((range - run) / 5F));
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        int segments = Math.max(14, Math.round(SEGMENTS * detail));
        for (int wave = 0; wave < waves; wave++)
        {
            float own = time - wave * WAVE_TICKS;
            float front = front(own);
            // The first waves carry the most; every other one has the darker colour.
            float strength = power * fade(own, runTicks * 0.5F, runTicks + 7F) * (float) Math.pow(0.84D, wave);
            if (own <= 0F || front < 0.5F || strength < 0.01F)
                continue;
            // The air trembles, so no wave is quite round.
            float shaken = front * (1F + 0.025F * Mth.sin(own * 2.9F + wave * 1.7F));
            if (allAround)
                around(canvas, wave, shaken, time, segments, strength);
            else
            {
                if (wave % 2 == 0)
                    shell(canvas, shaken, time * 2F + wave * 17F, segments, strength * 0.8F);
                rim(canvas, shaken, time * 2F + wave * 17F, segments, strength);
            }
        }
        mouth(canvas, time);
        if (level >= 2)
            lightning(canvas, time, detail);
        for (int target : targets)
            struck(canvas, target, time, detail);
    }

    private void around(GlowCanvas canvas, int wave, float front, float time, int segments, float strength)
    {
        Light light = wave % 2 == 0 ? colour : halo;
        if (wave < 4)
            Shapes.dome(canvas, origin, light, front, time * 2F + wave * 23F, segments + 8, strength * 0.75F);
        if (wave < 5)
            ground.wall(canvas, light, front, time + wave * 31F, segments * 2, strength, 2.4F - 0.3F * wave);
    }

    /** The light in front of the face, for as long as the scream lasts. */
    private void mouth(GlowCanvas canvas, float time)
    {
        float breath = waves * WAVE_TICKS;
        float strength = power * rise(time, 0F, 1F) * fade(time, breath * 0.6F, breath + 5F);
        if (strength < 0.01F || caster != null && AbilityPoses.isOwnView(caster))
            return;
        Vec3 at = origin.add(look.scale(0.35D)).subtract(0D, 0.12D, 0D);
        double size = 0.16D + 0.05D * level;
        float tremble = 0.8F + 0.2F * Mth.sin(time * 3.1F);
        canvas.spot(at, size * 4D, halo.times(strength * 0.5F * tremble));
        canvas.spot(at, size * 1.8D, colour.times(strength * 0.8F * tremble));
        canvas.spot(at, size * 0.7D, colour.whiter(0.8F).times(strength));
    }

    /** Bolts that shoot along with the waves. */
    private void lightning(GlowCanvas canvas, float time, float detail)
    {
        float strength = power * fade(time, 2F, runTicks + waves * WAVE_TICKS);
        if (strength < 0.03F)
            return;
        Random chance = new Random(Arcs.mix(seed, (long) (time / 1.8F), 3L));
        for (int i = 0; i < Math.round(level * 2.5F * detail); i++)
        {
            Vec3 way = allAround ? Shapes.onDome(Math.acos(1D - chance.nextDouble() * 1.15D), chance.nextDouble() * Mth.TWO_PI) : direction(angle * Math.sqrt(chance.nextDouble()), chance.nextDouble() * Mth.TWO_PI);
            double end = front(time) * (0.55D + 0.45D * chance.nextDouble());
            double start = Math.max(0.8D, end - 1.5D - 0.6D * level * chance.nextDouble());
            if (end <= start + 0.3D)
                continue;
            arcs.bolt(canvas, GlowCanvas.bolt(chance, origin.add(way.scale(start)), origin.add(way.scale(end)), 4, 0.14D), 0.03D + 0.006D * level, strength * 0.8F, 0.4F, detail);
        }
    }

    /** Whoever hears it: rings that shake around their head. */
    private void struck(GlowCanvas canvas, int id, float time, float detail)
    {
        if (!(world.getEntity(id) instanceof LivingEntity victim) || AbilityPoses.isOwnView(victim))
            return;
        float arrival = (float) Math.min(range, victim.position().distanceTo(origin)) / AbilityScream.WAVE_SPEED;
        float strength = power * rise(time, arrival, arrival + 1F) * fade(time, arrival + 3F, arrival + 18F);
        if (strength < 0.02F)
            return;
        float partial = Mth.clamp(time - age, 0F, 1F);
        Vec3 head = victim.getEyePosition(partial);
        arcs.crawl(canvas, Arcs.mix(seed, id, 2L), time, victim, 1 + level, strength * 0.7F, detail);
        for (int ring = 0; ring < 2; ring++)
        {
            float life = (time * 0.14F + ring * 0.5F) % 1F;
            canvas.path(Shapes.ring(head, victim.getBbWidth() * (0.6D + 0.9D * life), 0.12D * Mth.sin(time * 2.3F + ring), time * 0.4D, 30), true, 0.045D, colour.times(strength * Mth.sin(life * Mth.PI)));
        }
    }

    @Override
    void tick()
    {
        float front = age * AbilityScream.WAVE_SPEED;
        if (front > range + 1F)
            return;
        int places = allAround ? Math.min(34, 8 + Math.round(front * 2F)) : level * 3;
        for (int i = 0; i < places; i++)
        {
            Vec3 outwards;
            if (allAround)
            {
                double around = (i + random.nextDouble()) / places * Mth.TWO_PI;
                outwards = new Vec3(Math.cos(around), 0D, Math.sin(around));
            }
            else
                outwards = direction(angle * Math.sqrt(random.nextDouble()), random.nextDouble() * Mth.TWO_PI);
            Vec3 at = allAround ? new Vec3(origin.x, feet, origin.z).add(outwards.scale(front)) : origin.add(outwards.scale(front));
            AbilityGround.stir(world, at, outwards.multiply(1D, 0D, 1D).scale(0.2D + 0.04D * level).add(0D, 0.12D, 0D), 1 + level / 2, i % 2 == 0);
        }
    }

    @Override
    List<Glow> glows()
    {
        return List.of(new Glow(centre(), Math.round((8F + level) * fade(age, runTicks, duration()))));
    }
}
