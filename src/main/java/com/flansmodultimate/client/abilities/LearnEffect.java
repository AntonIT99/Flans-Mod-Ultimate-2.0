package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.types.AbilityType;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Somebody learned something: ribbons of light wind up around them while a circle on the ground draws together, until all of it
 * meets in the chest and breaks out again in rays, a ring and motes that sink slowly.
 */
final class LearnEffect extends AbilityEffect
{
    private static final int DURATION = 70;
    /** When the light meets in the chest. */
    private static final float MEET = 26F;
    private static final int RIBBONS = 4;
    private static final int RIBBON_POINTS = 26;
    private static final int CIRCLE_POINTS = 48;
    private static final int RAYS = 18;
    private static final int MOTES = 46;
    /** Share of the light in the chest that is left for the player's own view, which looks out of the middle of it. */
    private static final float OWN_VIEW = 0.3F;

    private final LivingEntity learner;
    private final Light colour;
    private final Light halo;
    private final float power;

    LearnEffect(ClientLevel world, int seed, AbilityType type, LivingEntity learner, float power)
    {
        super(world, seed);
        this.learner = learner;
        this.power = power;
        colour = Light.of(type.getColour());
        halo = Light.of(type.getGlowColour());
    }

    @Override
    int duration()
    {
        return DURATION;
    }

    @Override
    Vec3 centre()
    {
        return learner.position().add(0D, learner.getBbHeight() * 0.65D, 0D);
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        Vec3 feet = learner.getPosition(Mth.clamp(time - age, 0F, 1F));
        Vec3 chest = feet.add(0D, learner.getBbHeight() * 0.65D, 0D);
        gather(canvas, feet, time);
        burst(canvas, chest, time, AbilityPoses.isOwnView(learner) ? OWN_VIEW * power : power);
        motes(canvas, chest, time, detail);
    }

    private void gather(GlowCanvas canvas, Vec3 feet, float time)
    {
        float strength = power * rise(time, 0F, 5F) * (1F - rise(time, MEET, MEET + 8F));
        if (strength < 0.01F)
            return;
        float gathered = rise(time, 0F, MEET);
        circle(canvas, feet.add(0D, 0.07D, 0D), 2.6D - 1.9D * gathered, 0.07D, strength);
        circle(canvas, feet.add(0D, 0.07D, 0D), 1.5D - 0.9D * gathered, 0.04D, strength * 0.7F);
        double height = learner.getBbHeight() * 0.65D;
        for (int ribbon = 0; ribbon < RIBBONS; ribbon++)
        {
            List<Vec3> points = new ArrayList<>(RIBBON_POINTS);
            for (int i = 0; i < RIBBON_POINTS; i++)
            {
                double share = Mth.clamp(gathered * 1.5D - 0.5D + 0.5D * i / (RIBBON_POINTS - 1), 0D, 1D);
                double angle = (double) ribbon / RIBBONS * Mth.TWO_PI + share * 8.5D + time * 0.07D;
                double out = 1.7D * (1D - share * share);
                points.add(feet.add(Math.cos(angle) * out, height * share, Math.sin(angle) * out));
            }
            canvas.taper(points, 0.02D, 0.2D, halo.times(0F), halo.times(strength * 0.6F));
            canvas.taper(points, 0.01D, 0.055D, colour.times(0F), colour.whiter(0.6F).times(strength));
            canvas.spot(points.get(RIBBON_POINTS - 1), 0.16D, colour.whiter(0.5F).times(strength));
        }
    }

    private void circle(GlowCanvas canvas, Vec3 middle, double radius, double width, float strength)
    {
        List<Vec3> points = new ArrayList<>(CIRCLE_POINTS);
        for (int i = 0; i < CIRCLE_POINTS; i++)
        {
            double angle = (double) i / CIRCLE_POINTS * Mth.TWO_PI;
            points.add(middle.add(Math.cos(angle) * radius, 0D, Math.sin(angle) * radius));
        }
        canvas.path(points, true, width * 3D, halo.times(strength * 0.5F));
        canvas.path(points, true, width, colour.whiter(0.4F).times(strength));
    }

    private void burst(GlowCanvas canvas, Vec3 chest, float time, float strength)
    {
        float swell = strength * rise(time, 8F, MEET) * (1F - rise(time, MEET, MEET + 2F));
        canvas.spot(chest, 0.55D, halo.times(swell * 0.8F));
        canvas.spot(chest, 0.2D, colour.whiter(0.6F).times(swell));
        if (time < MEET)
            return;
        float flash = strength * fade(time, MEET, MEET + 22F);
        canvas.spot(chest, 2.4D, halo.times(flash * 0.7F));
        canvas.spot(chest, 1.0D, colour.whiter(0.3F).times(flash));
        canvas.spot(chest, 0.4D, Light.WHITE.times(flash));
        circle(canvas, chest, 0.4D + 4.2D * (1F - fade(time, MEET, MEET + 24F)), 0.08D, flash);
        Random chance = new Random(seed);
        for (int i = 0; i < RAYS; i++)
        {
            Vec3 direction = Shapes.onDome(Math.acos(chance.nextDouble() * 1.6D - 0.6D), chance.nextDouble() * Mth.TWO_PI);
            double reach = (1.6D + 2.2D * chance.nextDouble()) * (1F - fade(time, MEET, MEET + 14F));
            canvas.beam(chest.add(direction.scale(reach * 0.35D)), chest.add(direction.scale(reach)), 0.05D, colour.whiter(0.4F).times(flash), colour.times(0F));
        }
    }

    private void motes(GlowCanvas canvas, Vec3 chest, float time, float detail)
    {
        if (time < MEET)
            return;
        float away = 1F - fade(time, MEET, DURATION);
        Random chance = new Random(seed + 1L);
        for (int i = 0; i < Math.round(MOTES * detail); i++)
        {
            Vec3 direction = Shapes.onDome(Math.acos(chance.nextDouble() * 2D - 1D), chance.nextDouble() * Mth.TWO_PI);
            Vec3 at = chest.add(direction.scale((0.8D + 1.9D * chance.nextDouble()) * away)).add(0D, -0.9D * away * away, 0D);
            float bright = power * (1F - rise(time, MEET + 10F, DURATION)) * (0.65F + 0.35F * Mth.sin(time * 0.7F + i));
            canvas.spot(at, 0.12D, halo.times(bright * 0.6F));
            canvas.spot(at, 0.045D, colour.whiter(0.7F).times(bright));
        }
    }

    @Override
    Glow glow()
    {
        float level = age < MEET ? 9F * age / MEET : 14F * (1F - rise(age, MEET, DURATION));
        return new Glow(centre(), Math.round(level));
    }
}
