package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.species.Species;
import com.flansmodultimate.common.types.AbilityType;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Somebody returns to their mark: the body falls apart into streaks of light that shoot over to it and close to a body again. */
final class PhaseWalkEffect extends AbilityEffect
{
    /** The level from which a rift opens at both ends. */
    static final int RIFT_FROM = 5;
    private static final int DURATION = 34;
    private static final float DISSOLVE_TICKS = 12F;
    private static final float FLIGHT_TICKS = 9F;
    private static final int STREAK_POINTS = 14;
    private static final int RIFT_POINTS = 18;

    private final int level;
    private final Vec3 from;
    private final Vec3 to;
    @Nullable
    private final LivingEntity caster;
    @Nullable
    private final Afterimage left;
    private final Light colour;
    private final Light halo;
    private final float power;
    private final float radius;
    private final double tall;
    private final Shapes.Ground start;
    private final Shapes.Ground end;

    // One argument per field of the message
    @SuppressWarnings("java:S107")
    PhaseWalkEffect(ClientLevel world, int seed, AbilityType type, int level, Vec3 from, Vec3 to, @Nullable LivingEntity caster, float power)
    {
        super(world, seed);
        this.level = level;
        this.from = from;
        this.to = to;
        this.caster = caster;
        this.power = power;
        radius = type.getRadius(level);
        colour = Light.of(type.getColour());
        halo = Light.of(type.getGlowColour());
        tall = caster == null ? 1.8D : caster.getBbHeight();
        left = caster == null || AbilityPoses.isOwnView(caster) ? null : Afterimage.of(caster, from, 1F);
        start = new Shapes.Ground(world, from.add(0D, 1D, 0D), from.y);
        end = new Shapes.Ground(world, to.add(0D, 1D, 0D), to.y);
    }

    @Override
    int duration()
    {
        return DURATION;
    }

    /** It is drawn as long as one of its ends is near, so the nearer one counts. */
    @Override
    Vec3 centre()
    {
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        return from.distanceToSqr(eye) < to.distanceToSqr(eye) ? from : to;
    }

    @Override
    void tick()
    {
        if (age > 3)
            return;
        for (int i = 0; i < 3 + level; i++)
        {
            double around = random.nextDouble() * Mth.TWO_PI;
            Vec3 outwards = new Vec3(Math.cos(around), 0D, Math.sin(around));
            AbilityGround.stir(world, to.add(outwards.scale(0.6D)), outwards.scale(0.12D + 0.03D * level).add(0D, 0.1D, 0D), 2, true);
        }
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        if (left != null && time < DISSOLVE_TICKS)
        {
            left.scatter(canvas, from, tall, time / DISSOLVE_TICKS, colour.whiter(0.3F).times(power * 0.8F));
            left.render(canvas, Vec3.ZERO, colour.whiter(0.5F).times(power * fade(time, 0F, 5F) * 0.6F));
        }
        flash(canvas, from, start, time, 0F, 0.7F, detail);
        flash(canvas, to, end, time, 3F, 1F, detail);
        streaks(canvas, time);
        if (level >= RIFT_FROM)
        {
            rift(canvas, from, time, 0F);
            rift(canvas, to, time, 2F);
            float strength = power * fade(time, 5F, 26F) * rise(time, 2F, 4F);
            float reach = radius * 1.3F * (1F - (float) Math.exp(-(time - 2F) / 5F));
            end.wall(canvas, colour, reach, time, Math.max(24, Math.round(56F * detail)), strength, 1.8F);
            Shapes.dome(canvas, to.add(0D, 0.5D, 0D), halo, reach * 0.85F, time, Math.max(16, Math.round(30F * detail)), strength * 0.6F);
        }
        arrive(canvas, time);
    }

    private void flash(GlowCanvas canvas, Vec3 feet, Shapes.Ground ground, float time, float at, float share, float detail)
    {
        float strength = power * share * rise(time, at, at + 1F) * fade(time, at + 1F, at + 12F);
        if (strength < 0.01F)
            return;
        Vec3 middle = feet.add(0D, tall * 0.5D, 0D);
        canvas.spot(middle, 1.1D + 0.3D * level, halo.times(strength * 0.7F));
        canvas.spot(middle, 0.4D + 0.12D * level, colour.whiter(0.6F).times(strength));
        float run = (1.4F + 0.35F * level) * (1F - (float) Math.exp(-(time - at) / 3F));
        ground.wall(canvas, colour, run, time, Math.max(18, Math.round(32F * detail)), strength, 0.4F + 0.12F * level);
    }

    /** Streaks that leave each part of the body and shoot over to the same part at the mark. */
    private void streaks(GlowCanvas canvas, float time)
    {
        Vec3 way = to.subtract(from);
        double length = way.length();
        Vec3 side = way.cross(new Vec3(0D, 1D, 0D));
        side = side.lengthSqr() < 1.0E-4D ? new Vec3(1D, 0D, 0D) : side.normalize();
        for (int i = 0; i < 8 + 5 * level; i++)
        {
            Random chance = new Random(Arcs.mix(seed, i, 13L));
            float begin = chance.nextFloat() * 5F;
            float head = Math.min(1F, (time - begin) / FLIGHT_TICKS);
            float strength = power * fade(time, begin + FLIGHT_TICKS * 0.6F, begin + FLIGHT_TICKS + 5F);
            if (head <= 0F || strength < 0.02F)
                continue;
            head = head * head * (3F - 2F * head);
            double tail = Math.max(0D, head - 0.45D);
            double high = tall * chance.nextDouble();
            double aside = (chance.nextDouble() - 0.5D) * 0.7D;
            double bend = (chance.nextDouble() - 0.5D) * Math.min(5D, length * 0.25D);
            double rise = chance.nextDouble() * Math.min(3D, length * 0.12D);
            List<Vec3> line = new ArrayList<>(STREAK_POINTS);
            for (int point = 0; point < STREAK_POINTS; point++)
            {
                double share = Mth.lerp((double) point / (STREAK_POINTS - 1), tail, head);
                double bow = Math.sin(share * Math.PI);
                line.add(from.add(way.scale(share)).add(side.scale(aside + bow * bend)).add(0D, high + bow * rise, 0D));
            }
            canvas.taper(line, 0.02D, 0.14D, halo.times(0F), halo.times(strength * 0.6F));
            canvas.taper(line, 0.005D, 0.035D, colour.times(0F), colour.whiter(0.6F).times(strength));
        }
    }

    /** A tear in the air, taller than a man, with ragged glowing edges. */
    private void rift(GlowCanvas canvas, Vec3 feet, float time, float at)
    {
        float open = rise(time, at, at + 4F) * fade(time, at + 8F, at + 22F);
        if (open < 0.02F)
            return;
        Vec3 view = canvas.getCameraPosition().subtract(feet).multiply(1D, 0D, 1D);
        view = view.lengthSqr() < 1.0E-4D ? new Vec3(1D, 0D, 0D) : view.normalize();
        Vec3 side = new Vec3(-view.z, 0D, view.x);
        for (int edge = -1; edge <= 1; edge += 2)
        {
            Random chance = new Random(Arcs.mix(seed, edge, (long) at + (long) (time / 2F)));
            List<Vec3> line = new ArrayList<>(RIFT_POINTS);
            for (int i = 0; i < RIFT_POINTS; i++)
            {
                double share = (double) i / (RIFT_POINTS - 1);
                double wide = Math.sin(share * Math.PI) * 0.75D * open + (chance.nextDouble() - 0.5D) * 0.12D;
                line.add(feet.add(side.scale(edge * wide)).add(0D, -0.1D + share * 3.4D, 0D));
            }
            canvas.path(line, false, 0.45D, halo.times(power * open * 0.6F));
            canvas.path(line, false, 0.07D, colour.whiter(0.7F).times(power * open));
        }
        canvas.spot(feet.add(0D, 1.6D, 0D), 2.4D * open, halo.times(power * open * 0.5F));
    }

    /** The returned body glows for a moment, and somebody who came back sees the light rush away at the edges. */
    private void arrive(GlowCanvas canvas, float time)
    {
        if (caster == null || caster.isRemoved())
            return;
        float strength = power * rise(time, 2F, 4F) * fade(time, 4F, 20F);
        if (strength < 0.02F)
            return;
        float partial = Mth.clamp(time - age, 0F, 1F);
        if (AbilityPoses.isOwnView(caster))
            Shapes.veil(canvas, caster, partial, time * -0.09F, colour.times(strength * 0.8F));
        else if (caster.position().distanceTo(to) < 6D && !Species.isUnseen(caster))
            Afterimage.of(caster, partial).render(canvas, Vec3.ZERO, colour.whiter(0.4F).times(strength * 0.45F));
    }

    @Override
    List<Glow> glows()
    {
        int light = Math.round((8F + level) * fade(age, 2F, DURATION));
        return List.of(new Glow(from.add(0D, 1D, 0D), light), new Glow(to.add(0D, 1D, 0D), light));
    }
}
