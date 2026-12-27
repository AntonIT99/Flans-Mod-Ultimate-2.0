package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Corner;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.abilities.AbilityLink;
import com.flansmodultimate.common.types.AbilityType;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Calm light that rises around whoever is healed: a circle on the ground, ribbons that wind up around the body and motes between them.
 * Threads run to the allies who are healed along, and at the highest level a wide circle of pillars stands around them all.
 */
final class HealEffect extends HeldEffect
{
    private static final int FADE_TICKS = 14;
    private static final int RIBBON_POINTS = 22;
    private static final int CIRCLE_POINTS = 48;
    private static final int PILLARS = 10;
    private static final float WAVE_TICKS = 26F;
    private static final int MAX_LEVEL = 5;

    private final Light colour;
    private final Light halo;
    /** Reach of the light on the ground */
    private final double reach;

    HealEffect(LivingEntity caster, ClientLevel world, int seed, AbilityType type, int level, float power)
    {
        super(caster, world, seed, type, level, FADE_TICKS, power);
        colour = Light.of(type.getColour());
        halo = Light.of(type.getGlowColour());
        reach = Math.max(1.1D + 0.2D * level, type.getAllyRange(level));
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        float strength = strength(time) * rise(time, 0F, 8F);
        if (strength < 0.01F)
            return;
        float partial = partial(time);
        Vec3 feet = caster.getPosition(partial);
        ground(canvas, feet, time, strength, detail);
        wrap(canvas, caster, seed, time, strength, detail);
        for (Vec3 hand : AbilityPoses.hands(caster, partial, false))
            shine(canvas, hand, AbilityPoses.isOwnView(caster) ? 0.12D : 0.22D, strength * (0.75F + 0.25F * Mth.sin(time * 0.25F)));
        int number = 0;
        for (AbilityLink link : links)
        {
            number++;
            Entity ally = world.getEntity(link.to());
            if (ally == null)
                continue;
            thread(canvas, feet.add(0D, caster.getBbHeight() * 0.65D, 0D), ally.getPosition(partial).add(0D, ally.getBbHeight() * 0.6D, 0D), number, time, strength);
            wrap(canvas, ally, seed + number, time, strength * 0.8F, detail);
        }
        if (level >= MAX_LEVEL)
            pillars(canvas, feet, time, strength, detail);
    }

    private void shine(GlowCanvas canvas, Vec3 at, double radius, float strength)
    {
        canvas.spot(at, radius * 2.2D, halo.times(strength * 0.5F));
        canvas.spot(at, radius, colour.times(strength * 0.8F));
        canvas.spot(at, radius * 0.4D, Light.WHITE.times(strength * 0.8F));
    }

    /** The circle below, a second one inside it at higher levels, and waves that run outwards. */
    private void ground(GlowCanvas canvas, Vec3 feet, float time, float strength, float detail)
    {
        double inner = 1D + 0.12D * level;
        circle(canvas, feet, inner, 0.05D, strength * 0.8F);
        if (level >= 3)
            circle(canvas, feet, reach, 0.07D, strength * 0.7F);
        float wave = time % WAVE_TICKS / WAVE_TICKS;
        circle(canvas, feet, inner + (reach - inner) * wave + 0.6D * wave, 0.12D, strength * 0.7F * (1F - wave) * rise(wave, 0F, 0.15F));

        int segments = Math.max(16, Math.round(CIRCLE_POINTS * detail));
        for (int layer = 0; layer < 2; layer++)
        {
            double out = layer == 0 ? inner * 1.25D : reach;
            if (layer == 1 && level < 3)
                return;
            Light middle = halo.times(strength * (layer == 0 ? 0.55F : 0.2F));
            double turn = time * (layer == 0 ? 0.03D : -0.012D);
            for (int i = 0; i < segments; i++)
            {
                double from = (double) i / segments * Mth.TWO_PI;
                double to = (double) (i + 1) / segments * Mth.TWO_PI;
                canvas.wisps(wisp(feet, 0D, from, turn, middle), wisp(feet, 0D, to, turn, middle), wisp(feet, out, to, turn, halo.times(0F)), wisp(feet, out, from, turn, halo.times(0F)));
            }
        }
    }

    private static Corner wisp(Vec3 feet, double out, double angle, double turn, Light light)
    {
        return new Corner(feet.add(Math.cos(angle) * out, 0.06D, Math.sin(angle) * out), (float) (Math.cos(angle + turn) * out * 0.35D), (float) (Math.sin(angle + turn) * out * 0.35D), light);
    }

    /** A circle that lies on the ground, wherever there is some. */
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

    private Vec3 onGround(Vec3 middle, double x, double z)
    {
        double ground = AbilityGround.height(world, middle.x + x, middle.y, middle.z + z, 2, 2);
        return new Vec3(middle.x + x, (Double.isNaN(ground) ? middle.y : ground) + 0.07D, middle.z + z);
    }

    /** Ribbons and motes around somebody who is healed. */
    private void wrap(GlowCanvas canvas, Entity target, int own, float time, float strength, float detail)
    {
        Vec3 feet = target.getPosition(partial(time));
        // The player's own view stays clear: there the ribbons end below the eyes.
        boolean inside = AbilityPoses.isOwnView(target);
        double height = target.getBbHeight() * (inside ? 0.55D : 1.15D);
        double out = target.getBbWidth() * 0.5D + 0.4D;
        int ribbons = 2 + level / 2;
        for (int ribbon = 0; ribbon < ribbons; ribbon++)
        {
            List<Vec3> points = new ArrayList<>(RIBBON_POINTS);
            float run = (time * 0.028F + (float) ribbon / ribbons) % 1F;
            for (int i = 0; i < RIBBON_POINTS; i++)
            {
                double share = run * 1.4D - 0.4D + 0.4D * i / (RIBBON_POINTS - 1);
                double angle = (double) ribbon / ribbons * Mth.TWO_PI + share * 8D + time * 0.05D;
                points.add(feet.add(Math.cos(angle) * out, height * Mth.clamp(share, 0D, 1D), Math.sin(angle) * out));
            }
            float bright = strength * Mth.sin(run * Mth.PI);
            canvas.taper(points, 0.02D, 0.16D, halo.times(0F), halo.times(bright * 0.6F));
            canvas.taper(points, 0.01D, 0.045D, colour.times(0F), colour.whiter(0.6F).times(bright));
            canvas.spot(points.get(RIBBON_POINTS - 1), 0.12D, colour.whiter(0.5F).times(bright));
        }
        int motes = Math.round((8F + 5F * level) * detail);
        for (int i = 0; i < motes; i++)
        {
            Random chance = new Random(Arcs.mix(own, i, 71L));
            float life = (time / (22F + 18F * chance.nextFloat()) + chance.nextFloat()) % 1F;
            double angle = chance.nextDouble() * Mth.TWO_PI + life * 1.5D;
            double wide = out * (0.7D + 1.1D * chance.nextDouble());
            Vec3 at = feet.add(Math.cos(angle) * wide, life * target.getBbHeight() * 1.5D, Math.sin(angle) * wide);
            float bright = strength * Mth.sin(life * Mth.PI);
            canvas.spot(at, 0.11D, halo.times(bright * 0.7F));
            canvas.spot(at, 0.045D, colour.whiter(0.7F).times(bright));
        }
        if (!inside)
            canvas.spot(feet.add(0D, target.getBbHeight() * 0.55D, 0D), target.getBbHeight() * 0.95D, halo.times(strength * (0.22F + 0.05F * Mth.sin(time * 0.18F))));
    }

    /** A swaying thread of light with brighter drops that run along it. */
    private void thread(GlowCanvas canvas, Vec3 from, Vec3 to, int number, float time, float strength)
    {
        double sway = from.distanceTo(to) * 0.16D;
        List<Vec3> points = new ArrayList<>(RIBBON_POINTS);
        for (int i = 0; i < RIBBON_POINTS; i++)
            points.add(along(from, to, (double) i / (RIBBON_POINTS - 1), sway, number, time));
        canvas.path(points, false, 0.12D, halo.times(strength * 0.45F));
        canvas.path(points, false, 0.03D, colour.whiter(0.5F).times(strength * 0.85F));
        for (int drop = 0; drop < 3; drop++)
            shine(canvas, along(from, to, (time * 0.035D + drop / 3D) % 1D, sway, number, time), 0.11D, strength * 0.8F);
    }

    private static Vec3 along(Vec3 from, Vec3 to, double share, double sway, int number, float time)
    {
        double bow = Math.sin(share * Math.PI);
        Vec3 side = to.subtract(from).cross(new Vec3(0D, 1D, 0D));
        side = side.lengthSqr() < 1.0E-4D ? Vec3.ZERO : side.normalize();
        return from.lerp(to, share).add(0D, sway * bow, 0D).add(side.scale(bow * sway * 0.6D * Math.sin(time * 0.07D + number * 2.1D + share * 3D)));
    }

    /** Pillars of light on the outer circle, and curtains between them that wave as they turn. */
    private void pillars(GlowCanvas canvas, Vec3 feet, float time, float strength, float detail)
    {
        double turn = time * 0.008D;
        float risen = rise(time, 4F, 24F);
        for (int i = 0; i < PILLARS; i++)
        {
            double angle = (double) i / PILLARS * Mth.TWO_PI + turn;
            Vec3 foot = onGround(feet, Math.cos(angle) * reach, Math.sin(angle) * reach);
            Vec3 head = foot.add(0D, (4.5D + Math.sin(time * 0.06D + i * 1.9D)) * risen, 0D);
            canvas.line(foot, head, 0.42D, 0.2D, halo.times(strength * 0.6F), halo.times(0F));
            canvas.line(foot, head, 0.1D, 0.04D, colour.whiter(0.5F).times(strength * 0.9F), colour.times(0F));
            shine(canvas, foot, 0.3D, strength * 0.7F);
        }
        int pieces = Math.max(20, Math.round(60F * detail));
        Vec3[] foot = new Vec3[pieces + 1];
        for (int i = 0; i <= pieces; i++)
        {
            double angle = (double) (i % pieces) / pieces * Mth.TWO_PI;
            foot[i] = onGround(feet, Math.cos(angle) * reach, Math.sin(angle) * reach);
        }
        Light lit = halo.times(strength * 0.5F);
        Light dark = halo.times(0F);
        for (int i = 0; i < pieces; i++)
        {
            float u = (float) i / pieces * 16F + time * 0.012F;
            float next = u + 16F / pieces;
            double high = (2.3D + 0.7D * Math.sin(i * 0.9D + time * 0.09D)) * risen;
            double nextHigh = (2.3D + 0.7D * Math.sin((i + 1) % pieces * 0.9D + time * 0.09D)) * risen;
            canvas.wisps(new Corner(foot[i], u, 0F, lit), new Corner(foot[i + 1], next, 0F, lit), new Corner(foot[i + 1].add(0D, nextHigh, 0D), next, 0.6F, dark), new Corner(foot[i].add(0D, high, 0D), u, 0.6F, dark));
        }
    }

    @Override
    List<Glow> glows()
    {
        if (!isRunning())
            return List.of();
        List<Glow> glows = new ArrayList<>();
        glows.add(new Glow(caster.position().add(0D, 1D, 0D), 8 + level));
        for (AbilityLink link : links)
        {
            Entity ally = world.getEntity(link.to());
            if (ally != null)
                glows.add(new Glow(ally.position().add(0D, 1D, 0D), 9));
        }
        return glows;
    }
}
