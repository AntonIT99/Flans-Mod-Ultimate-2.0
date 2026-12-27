package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.types.AbilityType;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Somebody learned something: ribbons of light wind up around them while circles on the ground draw together, until all of it
 * meets in the chest and breaks out again in a pillar, rays, a wave over the ground and motes that sink slowly. In the player's
 * own view, which looks out of the middle of it, the light meets in front of the eyes instead.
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
    /** How much smaller and dimmer the burst is in the player's own view, right in front of the eyes. */
    private static final float OWN_VIEW = 0.5F;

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
        float partialTick = Mth.clamp(time - age, 0F, 1F);
        Vec3 feet = learner.getPosition(partialTick);
        boolean own = AbilityPoses.isOwnView(learner);
        Vec3 look = learner.getViewVector(partialTick);
        Vec3 right = look.cross(new Vec3(0D, 1D, 0D));
        right = right.lengthSqr() < 1.0E-4D ? new Vec3(1D, 0D, 0D) : right.normalize();
        Vec3 up = right.cross(look);
        Vec3 focus = own ? learner.getEyePosition(partialTick).add(look.scale(2.4D)).subtract(up.scale(0.3D)) : feet.add(0D, learner.getBbHeight() * 0.65D, 0D);

        float gathering = power * rise(time, 0F, 5F) * (1F - rise(time, MEET, MEET + 8F));
        if (gathering > 0.01F)
        {
            float gathered = rise(time, 0F, MEET);
            circle(canvas, feet, 2.6D - 1.9D * gathered, 0.07D, gathering);
            circle(canvas, feet, 1.5D - 0.9D * gathered, 0.04D, gathering * 0.7F);
            for (int ribbon = 0; ribbon < RIBBONS; ribbon++)
                ribbon(canvas, ribbonPoints(ribbon, gathered, time, own ? focus : feet, own ? right : null, up, look), gathering);
        }
        burst(canvas, focus, feet, time, own ? look : null);
        motes(canvas, focus, time, detail, own ? look : null);
    }

    /** One ribbon: up around the body into the chest, or in the own view, which gives the axes, from the edges of the view into its middle. */
    private List<Vec3> ribbonPoints(int ribbon, float gathered, float time, Vec3 origin, @Nullable Vec3 right, Vec3 up, Vec3 look)
    {
        double height = learner.getBbHeight() * 0.65D;
        List<Vec3> points = new ArrayList<>(RIBBON_POINTS);
        for (int i = 0; i < RIBBON_POINTS; i++)
        {
            double share = Mth.clamp(gathered * 1.5D - 0.5D + 0.5D * i / (RIBBON_POINTS - 1), 0D, 1D);
            double angle = (double) ribbon / RIBBONS * Mth.TWO_PI + share * 8.5D + time * 0.07D;
            double out = (right == null ? 1.7D : 2.6D) * (1D - share * share);
            if (right == null)
                points.add(origin.add(Math.cos(angle) * out, height * share, Math.sin(angle) * out));
            else
                points.add(origin.add(right.scale(Math.cos(angle) * out)).add(up.scale(Math.sin(angle) * out)).add(look.scale(1.2D * (1D - share))));
        }
        return points;
    }

    private void ribbon(GlowCanvas canvas, List<Vec3> points, float strength)
    {
        canvas.taper(points, 0.02D, 0.2D, halo.times(0F), halo.times(strength * 0.6F));
        canvas.taper(points, 0.01D, 0.055D, colour.times(0F), colour.whiter(0.6F).times(strength));
        canvas.spot(points.get(RIBBON_POINTS - 1), 0.16D, colour.whiter(0.5F).times(strength));
    }

    /** A circle that lies on the ground. */
    private void circle(GlowCanvas canvas, Vec3 middle, double radius, double width, float strength)
    {
        List<Vec3> points = new ArrayList<>(CIRCLE_POINTS);
        for (int i = 0; i < CIRCLE_POINTS; i++)
        {
            double angle = (double) i / CIRCLE_POINTS * Mth.TWO_PI;
            points.add(onGround(middle, Math.cos(angle) * radius, Math.sin(angle) * radius));
        }
        canvas.path(points, true, width * 3D, halo.times(strength * 0.5F));
        canvas.path(points, true, width, colour.whiter(0.4F).times(strength));
    }

    private void burst(GlowCanvas canvas, Vec3 focus, Vec3 feet, float time, @Nullable Vec3 ownLook)
    {
        float scale = ownLook == null ? 1F : OWN_VIEW;
        float swell = scale * power * rise(time, 8F, MEET) * (1F - rise(time, MEET, MEET + 2F));
        canvas.spot(focus, 0.95D * scale, halo.times(swell * 0.8F));
        canvas.spot(focus, 0.3D * scale, colour.whiter(0.6F).times(swell));
        if (time < MEET)
            return;
        float flash = scale * power * fade(time, MEET, MEET + 22F);
        canvas.spot(focus, 2.4D * scale, halo.times(flash * 0.7F));
        canvas.spot(focus, scale, colour.whiter(0.3F).times(flash));
        canvas.spot(focus, 0.4D * scale, Light.WHITE.times(flash));
        float spread = 1F - fade(time, MEET, MEET + 26F);
        circle(canvas, feet, 0.4D + 5.2D * spread, 0.09D, power * (1F - spread));
        if (ownLook == null)
        {
            float pillar = power * fade(time, MEET, MEET + 18F);
            Vec3 top = feet.add(0D, 7D * (1D - fade(time, MEET - 2F, MEET + 8F)), 0D);
            canvas.line(feet, top, 0.75D, 0.35D, halo.times(pillar * 0.6F), halo.times(0F));
            canvas.line(feet, top, 0.28D, 0.1D, colour.whiter(0.5F).times(pillar * 0.8F), colour.times(0F));
        }
        rays(canvas, focus, time, ownLook);
    }

    /** Darts of light that leave the middle, fly outwards and run out into their tips. */
    private void rays(GlowCanvas canvas, Vec3 focus, float time, @Nullable Vec3 ownLook)
    {
        float strength = power * (1F - rise(time, MEET + 5F, MEET + 18F));
        if (strength < 0.01F)
            return;
        double head = 1D - fade(time, MEET, MEET + 12F);
        double tail = rise(time, MEET + 2F, MEET + 20F);
        Random chance = new Random(seed);
        for (int i = 0; i < RAYS; i++)
        {
            Vec3 direction = away(Shapes.onDome(Math.acos(chance.nextDouble() * 1.6D - 0.6D), chance.nextDouble() * Mth.TWO_PI), ownLook);
            double reach = 1.8D + 2.4D * chance.nextDouble();
            Vec3 middle = focus.add(direction.scale(reach * (0.35D * head + 0.65D * tail)));
            Light light = colour.whiter(0.4F).times(strength);
            canvas.beam(middle, focus.add(direction.scale(reach * head)), 0.05D, light, colour.times(0F));
            canvas.beam(middle, focus.add(direction.scale(reach * tail)), 0.05D, light, colour.times(0F));
        }
    }

    /** The direction, turned forwards where it would lead past the player's own eyes. */
    private static Vec3 away(Vec3 direction, @Nullable Vec3 ownLook)
    {
        if (ownLook == null)
            return direction;
        double ahead = direction.dot(ownLook);
        return ahead < 0D ? direction.subtract(ownLook.scale(2D * ahead)) : direction;
    }

    private void motes(GlowCanvas canvas, Vec3 focus, float time, float detail, @Nullable Vec3 ownLook)
    {
        if (time < MEET)
            return;
        float away = 1F - fade(time, MEET, DURATION);
        Random chance = new Random(seed + 1L);
        for (int i = 0; i < Math.round(MOTES * detail); i++)
        {
            Vec3 direction = away(Shapes.onDome(Math.acos(chance.nextDouble() * 2D - 1D), chance.nextDouble() * Mth.TWO_PI), ownLook);
            Vec3 at = focus.add(direction.scale((0.8D + 1.9D * chance.nextDouble()) * away)).add(0D, -0.9D * away * away, 0D);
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
