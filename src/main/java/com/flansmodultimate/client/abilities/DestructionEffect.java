package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.abilities.AbilityDestruction;
import com.flansmodultimate.common.types.AbilityType;
import com.mojang.blaze3d.vertex.PoseStack;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * An orb so dark that it swallows the light behind it, in a burning ring. It grows between the hands, flies off with a tail of
 * lightning, swells where it stops while light, dust and stones spiral into it, and collapses into a burst.
 */
final class DestructionEffect extends AbilityEffect
{
    private static final int BURST_TICKS = 26;
    /** Ticks the orb takes to fall in on itself before the light breaks out. */
    private static final float COLLAPSE_TICKS = 2.5F;
    /** Ticks without a word of the server after which it is over. */
    private static final int LATE_TICKS = 60;
    private static final int RING_POINTS = 48;
    private static final int SPIRAL_POINTS = 12;

    private final AbilityType type;
    private final int level;
    private final float power;
    private final Vec3 origin;
    private final Vec3 look;
    @Nullable
    private final LivingEntity caster;
    private final Light colour;
    private final Light halo;
    private final Arcs arcs;
    private final FlyingRocks rocks;
    private final double radius;
    @Nullable
    private Vec3 stop;
    private int stoppedAt = -1;
    private int burstAt = -1;

    // One argument per field of the message
    @SuppressWarnings("java:S107")
    DestructionEffect(ClientLevel world, int seed, AbilityType type, int level, Vec3 origin, Vec3 look, @Nullable LivingEntity caster, float power)
    {
        super(world, seed);
        this.type = type;
        this.level = level;
        this.power = power;
        this.origin = origin;
        this.look = look;
        this.caster = caster;
        colour = Light.of(type.getColour());
        halo = Light.of(type.getGlowColour());
        arcs = new Arcs(type);
        rocks = new FlyingRocks(world);
        radius = type.getRadius(level);
    }

    boolean isFrom(@Nullable Entity other, AbilityType otherType)
    {
        return caster == other && type == otherType && burstAt < 0;
    }

    /** It hangs at the place from now on. */
    void stopAt(Vec3 at)
    {
        stop = at;
        stoppedAt = age;
    }

    void burst(Vec3 at)
    {
        if (stoppedAt < 0)
            stopAt(at);
        burstAt = age;
        rocks.letGo(age);
        for (int i = 0; i < 5 * level; i++)
        {
            Vec3 way = Shapes.onDome(Math.acos(random.nextDouble()), random.nextDouble() * Mth.TWO_PI);
            rocks.fling(random, onGround(at, way.x * 1.5D, way.z * 1.5D).add(0D, 0.2D, 0D), way.scale(0.3D + 0.09D * level).add(0D, 0.2D, 0D), 0.14F + 0.05F * level * random.nextFloat(), age);
        }
        AbilityEffects.shake(at, (float) radius * 1.8F, 0.5F + 0.32F * level);
    }

    @Override
    int duration()
    {
        if (burstAt >= 0)
            return burstAt + BURST_TICKS;
        return AbilityDestruction.FORM_TICKS + Mth.ceil(type.getRange(level) / AbilityDestruction.SPEED) + type.getDurationTicks(level) + LATE_TICKS;
    }

    @Override
    Vec3 centre()
    {
        return at(age);
    }

    private Vec3 at(float time)
    {
        if (stop != null)
        {
            // The word of the server comes a little late, so the last way is made up for softly.
            Vec3 there = flying(stoppedAt);
            return there.lerp(stop, rise(time, stoppedAt, stoppedAt + 3F));
        }
        return flying(time);
    }

    private Vec3 flying(float time)
    {
        double flown = Math.max(0F, time - AbilityDestruction.FORM_TICKS) * AbilityDestruction.SPEED;
        return origin.add(look.scale(Math.min(type.getRange(level), flown)));
    }

    /** Radius of the dark core. */
    private double core(float time)
    {
        double small = 0.16D + 0.045D * level;
        double size = small * rise(time, 0F, AbilityDestruction.FORM_TICKS);
        if (stoppedAt >= 0)
        {
            float grown = Mth.clamp((time - stoppedAt) / Math.max(1F, type.getDurationTicks(level)), 0F, 1F);
            double full = 0.34D + 0.17D * radius;
            size = Mth.lerp(1D - Math.pow(1D - grown, 2.2D), small, full) * (1D + 0.03D * Math.sin(time * 1.3D) * grown);
        }
        if (burstAt >= 0)
            size *= Math.max(0D, 1D - (time - burstAt) / COLLAPSE_TICKS);
        return size;
    }

    private float pulling(float time)
    {
        if (stoppedAt < 0)
            return 0F;
        return rise(time, stoppedAt, stoppedAt + 5F) * (burstAt < 0 ? 1F : fade(time, burstAt, burstAt + 4F));
    }

    @Override
    boolean hasSolids()
    {
        return !rocks.isEmpty() || burstAt < 0 || age <= burstAt + COLLAPSE_TICKS;
    }

    @Override
    void renderSolids(PoseStack poseStack, MultiBufferSource buffers, Camera camera, float time)
    {
        rocks.render(poseStack, buffers, camera, time);
        Shapes.darkness(poseStack, buffers, camera, at(time), core(time));
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        Vec3 at = at(time);
        double core = core(time);
        if (core > 0.01D)
        {
            corona(canvas, at, core, time);
            lightning(canvas, at, core, time, detail);
        }
        float pulling = power * pulling(time);
        if (pulling > 0.01F)
            spirals(canvas, at, core, time, pulling, detail);
        if (stoppedAt < 0 && time > AbilityDestruction.FORM_TICKS)
            tail(canvas, time, core);
        if (burstAt >= 0)
            burst(canvas, at, time - burstAt, detail);
    }

    /** The burning ring around the dark, as seen from wherever one looks, and a slanted disc that turns. */
    private void corona(GlowCanvas canvas, Vec3 at, double core, float time)
    {
        Vec3 seen = canvas.getCameraPosition().subtract(at);
        seen = seen.lengthSqr() < 1.0E-4D ? new Vec3(0D, 0D, 1D) : seen.normalize();
        Vec3 right = seen.cross(new Vec3(0D, 1D, 0D));
        right = right.lengthSqr() < 1.0E-4D ? new Vec3(1D, 0D, 0D) : right.normalize();
        Vec3 up = right.cross(seen);
        // Light in front of the dark would fill it, so the glow stays outside of the rim.
        List<Vec3> rim = new ArrayList<>(RING_POINTS);
        List<Vec3> flames = new ArrayList<>(RING_POINTS);
        for (int i = 0; i < RING_POINTS; i++)
        {
            double angle = (double) i / RING_POINTS * Mth.TWO_PI;
            Vec3 out = right.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
            double lick = 0.09D * Math.sin(angle * 5D + time * 0.9D) + 0.07D * Math.sin(angle * 9D - time * 1.4D + seed % 7);
            rim.add(at.add(out.scale(core * 1.03D)));
            flames.add(at.add(out.scale(core * (1.22D + lick))));
        }
        canvas.path(flames, true, core * 0.75D, halo.times(power * 0.55F));
        canvas.path(flames, true, core * 0.22D, colour.times(power * 0.7F));
        canvas.path(rim, true, core * 0.09D + 0.012D, colour.whiter(0.75F).times(power));
        double slant = 0.42D + 0.1D * Math.sin(time * 0.05D);
        for (int ring = 0; ring < 2 + level / 2; ring++)
        {
            double wide = core * (1.55D + 0.32D * ring);
            List<Vec3> disc = new ArrayList<>(RING_POINTS);
            for (int i = 0; i < RING_POINTS; i++)
            {
                double angle = (double) i / RING_POINTS * Mth.TWO_PI;
                double turned = angle + time * 0.05D;
                double out = wide * (1D + 0.04D * Math.sin(angle * 3D + time * 0.5D + ring));
                disc.add(at.add(Math.cos(angle) * out, Math.sin(turned) * slant * out * 0.6D, Math.sin(angle) * out));
            }
            float bright = power * (0.75F - 0.17F * ring);
            canvas.path(disc, true, core * 0.2D, halo.times(bright * 0.55F));
            canvas.path(disc, true, core * 0.045D + 0.008D, colour.whiter(0.45F).times(bright));
        }
    }

    private void lightning(GlowCanvas canvas, Vec3 at, double core, float time, float detail)
    {
        int count = Math.round((1 + level) * detail);
        long beat = (long) (time / 1.7F);
        for (int i = 0; i < count; i++)
        {
            Random chance = new Random(Arcs.mix(seed, beat, i));
            Vec3 from = Shapes.onDome(Math.acos(chance.nextDouble() * 2D - 1D), chance.nextDouble() * Mth.TWO_PI);
            Vec3 to = from.add(Shapes.onDome(Math.acos(chance.nextDouble() * 2D - 1D), chance.nextDouble() * Mth.TWO_PI).scale(0.9D)).normalize();
            arcs.bolt(canvas, GlowCanvas.bolt(chance, at.add(from.scale(core * 1.05D)), at.add(to.scale(core * (1.5D + 1.2D * chance.nextDouble()))), 4, 0.24D), 0.018D + 0.03D * core, power * 0.9F, 0.3F, detail);
        }
    }

    /** Streaks from the edge of its reach that wind into the dark. */
    private void spirals(GlowCanvas canvas, Vec3 at, double core, float time, float strength, float detail)
    {
        int count = Math.round((14 + 13 * level) * detail);
        for (int i = 0; i < count; i++)
        {
            Random chance = new Random(Arcs.mix(seed, i, 21L));
            float span = 13F + 9F * chance.nextFloat();
            float life = (time / span + chance.nextFloat()) % 1F;
            double fromTop = Math.acos(Mth.clamp(chance.nextDouble() * 1.7D - 0.7D, -1D, 1D));
            double around = chance.nextDouble() * Mth.TWO_PI;
            double far = radius * (0.65D + 0.35D * chance.nextDouble());
            List<Vec3> points = new ArrayList<>(SPIRAL_POINTS);
            for (int p = 0; p < SPIRAL_POINTS; p++)
            {
                double then = Math.max(0D, life - (SPIRAL_POINTS - 1 - p) * 0.022D);
                double left = 1D - then * then;
                points.add(at.add(Shapes.onDome(Mth.lerp(then, fromTop, Math.PI * 0.5D), around + 4.2D * then * then).scale(core * 0.8D + far * left)));
            }
            float bright = strength * Mth.sin(life * Mth.PI) * 0.9F;
            canvas.taper(points, 0.01D, 0.035D + 0.008D * level, halo.times(0F), (i % 3 == 0 ? halo : colour).whiter(0.4F).times(bright));
        }
        // Rings over the ground that close in
        int rings = 2 + level / 2;
        for (int ring = 0; ring < rings; ring++)
        {
            float life = (time * 0.055F + (float) ring / rings) % 1F;
            double wide = radius * (1D - life * life);
            List<Vec3> points = new ArrayList<>(RING_POINTS);
            for (int i = 0; i < RING_POINTS; i++)
            {
                double angle = (double) i / RING_POINTS * Mth.TWO_PI;
                double out = wide * (1D + 0.03D * Math.sin(angle * 6D + time * 0.4D));
                points.add(at.add(Math.cos(angle) * out, 0D, Math.sin(angle) * out));
            }
            canvas.path(points, true, 0.12D + 0.03D * level, halo.times(strength * 0.4F * Mth.sin(life * Mth.PI)));
        }
    }

    private void tail(GlowCanvas canvas, float time, double core)
    {
        for (int strand = 0; strand < 2 + level / 2; strand++)
        {
            List<Vec3> points = new ArrayList<>(14);
            for (int i = 0; i < 14; i++)
            {
                float then = time - (13 - i) * 0.55F;
                double back = (13 - i) / 13D;
                Vec3 aside = Shapes.onDome(Math.PI * 0.5D, then * 0.9D + strand * 2.1D).scale(core * (0.6D + 0.9D * back));
                points.add(flying(then).add(aside.x, aside.z * 0.8D, 0D));
            }
            canvas.taper(points, core * 0.2D, core * 0.9D, halo.times(0F), halo.times(power * 0.35F));
            canvas.taper(points, 0.01D, core * 0.22D, colour.times(0F), colour.whiter(0.4F).times(power * 0.8F));
        }
    }

    private void burst(GlowCanvas canvas, Vec3 at, float passed, float detail)
    {
        float time = passed - COLLAPSE_TICKS;
        if (time <= 0F)
        {
            canvas.spot(at, radius * 0.5D * (1D + time / COLLAPSE_TICKS) + 0.4D, Light.WHITE.times(power * 0.8F));
            return;
        }
        float left = power * fade(time, 0F, BURST_TICKS - COLLAPSE_TICKS);
        int segments = Math.max(16, Math.round(32F * detail));
        for (int wave = 0; wave < 2 + level / 2; wave++)
        {
            float own = time - wave * 2.2F;
            if (own <= 0F)
                continue;
            float front = (float) (radius * (1.05D + 0.1D * wave) * (1D - Math.exp(-own / 4.5D)));
            float strength = power * fade(own, 1F, 15F) * (float) Math.pow(0.72D, wave);
            Shapes.dome(canvas, at, wave % 2 == 0 ? colour : halo, front, time * 2F + wave * 29F, segments, strength);
            new Shapes.Ground(world, at, onGround(at, 0D, 0D).y).wall(canvas, wave % 2 == 0 ? halo : colour, front, time + wave * 17F, segments * 2, strength, 1.4F + 0.35F * level);
        }
        canvas.spot(at, radius * (0.7D + 0.05D * time), halo.times(left * left * 0.8F));
        canvas.spot(at, radius * 0.35D, colour.whiter(0.7F).times(power * fade(time, 0F, 7F)));
        long beat = (long) (time / 2F);
        for (int i = 0; i < Math.round((4 + 3 * level) * detail); i++)
        {
            Random chance = new Random(Arcs.mix(seed, beat, 40L + i));
            Vec3 way = Shapes.onDome(Math.acos(chance.nextDouble() * 1.3D - 0.3D), chance.nextDouble() * Mth.TWO_PI);
            double reach = radius * (0.5D + 0.6D * chance.nextDouble()) * rise(time, 0F, 3F);
            arcs.bolt(canvas, GlowCanvas.bolt(chance, at, at.add(way.scale(reach)), 5, 0.18D), 0.03D + 0.012D * level, left, 0.25F, detail);
        }
    }

    @Override
    void tick()
    {
        rocks.tick(age);
        if (stoppedAt < 0 || burstAt >= 0 || stop == null)
            return;
        for (int i = 0; i < 2 + 2 * level; i++)
        {
            double around = random.nextDouble() * Mth.TWO_PI;
            double out = radius * (0.35D + 0.65D * random.nextDouble());
            Vec3 at = onGround(stop, Math.cos(around) * out, Math.sin(around) * out);
            Vec3 inwards = stop.subtract(at).normalize();
            AbilityGround.stir(world, at, inwards.scale(0.22D + 0.03D * level).add(-Math.sin(around) * 0.16D, 0.06D, Math.cos(around) * 0.16D), 1 + level / 2, i % 2 == 0);
        }
        if (level >= 2 && age % 3 == 0)
        {
            double around = random.nextDouble() * Mth.TWO_PI;
            double out = radius * (0.3D + 0.5D * random.nextDouble());
            rocks.lift(random, onGround(stop, Math.cos(around) * out, Math.sin(around) * out), 0.6D + random.nextDouble() * 2D, 0.1F + 0.045F * level * random.nextFloat(), age);
        }
    }

    @Override
    Glow glow()
    {
        int light = burstAt < 0 ? 4 + level : Math.round(15F * fade(age, burstAt, duration()));
        return new Glow(centre(), light);
    }
}
