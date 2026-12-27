package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Corner;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.abilities.AbilityLink;
import com.flansmodultimate.common.types.AbilityType;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Life that is torn out of others: threads that wind from their chests into the hands of the caster, with drops of light running along
 * them, and at high levels a field all around in which everything is drawn inwards over the ground.
 */
final class DrainEffect extends HeldEffect
{
    private static final int FADE_TICKS = 10;
    private static final float ALL_AROUND = 180F;
    private static final int THREAD_POINTS = 26;
    private static final int SPIRAL_POINTS = 22;
    private static final int RING_POINTS = 60;
    private static final int RIM_POINTS = 60;
    private static final int SHROUD_SEGMENTS = 14;

    private final Light colour;
    private final Light halo;
    private final boolean allAround;
    private final float range;

    DrainEffect(LivingEntity caster, ClientLevel world, int seed, AbilityType type, int level, float power)
    {
        super(caster, world, seed, type, level, FADE_TICKS, power);
        colour = Light.of(type.getColour());
        halo = Light.of(type.getGlowColour());
        allAround = type.getAngle(level) >= ALL_AROUND;
        range = type.getRange(level);
    }

    @Override
    void tick()
    {
        super.tick();
        if (!isRunning() || !allAround || age % 2 != 0)
            return;
        double around = random.nextDouble() * Mth.TWO_PI;
        double out = range * (0.4D + 0.6D * random.nextDouble());
        AbilityGround.stir(world, caster.position().add(Math.cos(around) * out, 0D, Math.sin(around) * out), new Vec3(-Math.cos(around) * 0.25D, 0.08D, -Math.sin(around) * 0.25D), 2, true);
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        float strength = strength(time);
        if (strength < 0.01F)
            return;
        float partial = partial(time);
        List<Vec3> hands = AbilityPoses.hands(caster, partial, level >= 2);
        if (allAround)
        {
            hands = List.of(caster.getPosition(partial).add(0D, caster.getBbHeight() * 0.62D, 0D));
            field(canvas, partial, time, strength, detail);
        }
        else
            for (Vec3 hand : hands)
                hand(canvas, hand, time, strength);
        int index = 0;
        for (AbilityLink link : links)
        {
            Vec3 hand = hands.get(index++ % hands.size());
            if (world.getEntity(link.to()) instanceof LivingEntity victim)
                link(canvas, link, victim, hand, partial, time, strength);
        }
        caster(canvas, partial, time, strength);
    }

    /** What joins a body to a hand, or only a glow on it where a barrier is in the way. */
    private void link(GlowCanvas canvas, AbilityLink link, LivingEntity victim, Vec3 hand, float partial, float time, float strength)
    {
        Vec3 chest = victim.getPosition(partial).add(0D, victim.getBbHeight() * 0.62D, 0D);
        if (link.blocked())
        {
            canvas.spot(chest, 0.7D, halo.times(strength * 0.4F));
            return;
        }
        boolean seen = !AbilityPoses.isOwnView(victim);
        threads(canvas, seen ? chest : chest.subtract(0D, 0.45D, 0D), hand, link.to(), time, strength);
        if (seen)
            shroud(canvas, victim, partial, link.to(), time, strength);
    }

    /** What gathers in a hand. */
    private void hand(GlowCanvas canvas, Vec3 hand, float time, float strength)
    {
        double size = (AbilityPoses.isOwnView(caster) ? 0.1D : 0.18D) * (1D + 0.15D * Mth.sin(time * 0.9F));
        float fed = links.isEmpty() ? 0.45F : 1F;
        canvas.spot(hand, size * 3D, halo.times(strength * 0.6F * fed));
        canvas.spot(hand, size * 1.2D, colour.times(strength * fed));
        canvas.spot(hand, size * 0.5D, colour.whiter(0.7F).times(strength * fed));
        for (int i = 0; i < 7; i++)
        {
            Random chance = new Random(Arcs.mix(seed, i, 11L));
            float life = (time / (9F + 5F * chance.nextFloat()) + chance.nextFloat()) % 1F;
            Vec3 aside = Shapes.onDome(Math.acos(chance.nextDouble() * 2D - 1D), chance.nextDouble() * Mth.TWO_PI + life * 3D).scale(size * 5D * (1F - life));
            canvas.spot(hand.add(aside), size * 0.35D, colour.times(strength * fed * Mth.sin(life * Mth.PI)));
        }
    }

    /** Threads that wind around each other from the body to the hand, wide where they leave it. */
    private void threads(GlowCanvas canvas, Vec3 from, Vec3 to, int own, float time, float strength)
    {
        Vec3 way = to.subtract(from);
        Vec3 side = way.cross(new Vec3(0D, 1D, 0D));
        side = side.lengthSqr() < 1.0E-4D ? new Vec3(1D, 0D, 0D) : side.normalize();
        Vec3 up = side.cross(way.normalize());
        int count = 2 + level / 2;
        double wide = 0.2D + 0.04D * level;
        for (int thread = 0; thread < count; thread++)
        {
            List<Vec3> points = new ArrayList<>(THREAD_POINTS);
            for (int i = 0; i < THREAD_POINTS; i++)
                points.add(onThread(from, way, side, up, (double) i / (THREAD_POINTS - 1), thread, count, own, time, wide));
            canvas.taper(points, 0.2D, 0.06D, halo.times(strength * 0.55F), halo.times(strength * 0.4F));
            canvas.taper(points, 0.05D, 0.02D, colour.times(strength * 0.7F), colour.whiter(0.3F).times(strength));
            // Drops of life, faster the closer they get
            for (int drop = 0; drop < 3; drop++)
            {
                double life = (time * 0.055D + drop / 3D + thread * 0.37D) % 1D;
                Vec3 at = onThread(from, way, side, up, life * life, thread, count, own, time, wide);
                float bright = strength * Mth.sin((float) life * Mth.PI);
                canvas.spot(at, 0.24D, halo.times(bright * 0.8F));
                canvas.spot(at, 0.1D, colour.whiter(0.65F).times(bright));
            }
        }
        // A bolt now and then where it tears
        float flicker = Arcs.flicker(Arcs.mix(seed, own, 4L), time);
        Random chance = new Random(Arcs.mix(seed, own, (long) (time / 3F)));
        canvas.path(GlowCanvas.bolt(chance, from, to, 5, 0.09D), false, 0.02D, colour.whiter(0.4F).times(strength * flicker * 0.5F));
    }

    // The way, its two sides, and where on which thread
    @SuppressWarnings("java:S107")
    private static Vec3 onThread(Vec3 from, Vec3 way, Vec3 side, Vec3 up, double share, int thread, int count, int own, float time, double wide)
    {
        double bow = Math.sin(share * Math.PI) * wide * (1.4D - 0.7D * share);
        double angle = share * 8D + time * 0.3D + (double) thread / count * Mth.TWO_PI + own;
        double sway = Math.sin(share * Math.PI) * 0.18D * Math.sin(time * 0.13D + own);
        return from.add(way.scale(share)).add(side.scale(Math.cos(angle) * bow + sway)).add(up.scale(Math.sin(angle) * bow));
    }

    /** What leaves a body, like steam. */
    private void shroud(GlowCanvas canvas, LivingEntity victim, float partial, int own, float time, float strength)
    {
        Vec3 foot = victim.getPosition(partial);
        double tall = victim.getBbHeight();
        double low = victim.getBbWidth() * 0.75D;
        double high = low * 1.5D;
        Light lit = halo.times(strength * 0.5F);
        Light dark = halo.times(0F);
        for (int i = 0; i < SHROUD_SEGMENTS; i++)
        {
            double from = (double) i / SHROUD_SEGMENTS * Mth.TWO_PI;
            double to = (double) (i + 1) / SHROUD_SEGMENTS * Mth.TWO_PI;
            float u = (float) i / SHROUD_SEGMENTS * 2F + time * 0.02F;
            float next = u + 2F / SHROUD_SEGMENTS;
            float v = own * 0.31F - time * 0.05F;
            canvas.wisps(new Corner(foot.add(Math.cos(from) * low, 0.05D, Math.sin(from) * low), u, v, lit), new Corner(foot.add(Math.cos(to) * low, 0.05D, Math.sin(to) * low), next, v, lit),
                new Corner(foot.add(Math.cos(to) * high, tall * 1.2D, Math.sin(to) * high), next, v + 1F, dark), new Corner(foot.add(Math.cos(from) * high, tall * 1.2D, Math.sin(from) * high), u, v + 1F, dark));
        }
        canvas.spot(foot.add(0D, tall * 0.62D, 0D), tall * 0.45D, colour.times(strength * (0.35F + 0.2F * Mth.sin(time * 0.6F + own))));
    }

    /** The caster takes it in: rings that close around the chest. */
    private void caster(GlowCanvas canvas, float partial, float time, float strength)
    {
        if (links.isEmpty() || AbilityPoses.isOwnView(caster))
            return;
        Vec3 chest = caster.getPosition(partial).add(0D, caster.getBbHeight() * 0.62D, 0D);
        canvas.spot(chest, 0.7D + 0.12D * level, halo.times(strength * (0.35F + 0.12F * Mth.sin(time * 0.5F))));
        for (int ring = 0; ring < 2; ring++)
        {
            double life = (time * 0.05D + ring * 0.5D) % 1D;
            double out = 0.35D + (1D - life) * (0.6D + 0.15D * level);
            List<Vec3> points = new ArrayList<>(RING_POINTS);
            for (int i = 0; i < RING_POINTS; i++)
            {
                double angle = (double) i / RING_POINTS * Mth.TWO_PI;
                points.add(chest.add(Math.cos(angle) * out, 0.07D * Math.sin(angle * 2D + time * 0.3D), Math.sin(angle) * out));
            }
            canvas.path(points, true, 0.05D, colour.times(strength * 0.6F * Mth.sin((float) life * Mth.PI)));
        }
    }

    /** The field of death: its rim, and spirals that run over the ground to the middle. */
    private void field(GlowCanvas canvas, float partial, float time, float strength, float detail)
    {
        Vec3 foot = caster.getPosition(partial);
        Shapes.Ground ground = new Shapes.Ground(world, foot.add(0D, 1D, 0D), foot.y);
        float open = 1F - fade(time, 0F, 12F);
        float reach = Math.max(0.7F, range * open);
        int corners = Math.max(24, Math.round(RIM_POINTS * detail));
        ground.wall(canvas, halo, reach, -time, corners, strength * 0.9F, 1.6F + 0.2F * level);
        for (int echo = 0; echo < 2; echo++)
        {
            float life = (time * 0.028F + echo * 0.5F) % 1F;
            ground.wall(canvas, colour, reach * (1F - life), time, corners, strength * 0.55F * Mth.sin(life * Mth.PI), 0.7F);
        }
        Shapes.dome(canvas, foot.add(0D, 0.6D, 0D), halo, reach, -time * 1.5F, Math.max(16, Math.round(30F * detail)), strength * 0.35F);
        int arms = 4 + level;
        for (int arm = 0; arm < arms; arm++)
        {
            List<Vec3> points = new ArrayList<>(SPIRAL_POINTS);
            for (int i = 0; i < SPIRAL_POINTS; i++)
            {
                double share = (double) i / (SPIRAL_POINTS - 1);
                double out = reach * (1D - share * 0.95D);
                double angle = (double) arm / arms * Mth.TWO_PI + share * 2.6D + time * 0.045D;
                Vec3 at = ground.at(Math.cos(angle) * out, Math.sin(angle) * out);
                if (at != null)
                    points.add(at.add(0D, 0.05D + share * share * 0.9D, 0D));
            }
            canvas.taper(points, 0.35D, 0.08D, halo.times(0F), halo.times(strength * 0.7F));
            canvas.taper(points, 0.06D, 0.03D, colour.times(0F), colour.whiter(0.2F).times(strength * 0.8F));
        }
        // Life that rises from the ground itself and is drawn in
        for (int i = 0; i < Math.round(26F * level * detail); i++)
        {
            Random chance = new Random(Arcs.mix(seed, i, 23L));
            float life = (time / (22F + 16F * chance.nextFloat()) + chance.nextFloat()) % 1F;
            double out = reach * (0.35D + 0.65D * chance.nextDouble()) * (1D - life * life);
            double angle = chance.nextDouble() * Mth.TWO_PI + life * 2.4D;
            double height = 0.1D + Math.sin(life * Math.PI * 0.6D) * (0.8D + 1.2D * chance.nextDouble());
            canvas.spot(foot.add(Math.cos(angle) * out, height, Math.sin(angle) * out), 0.05D + 0.05D * chance.nextDouble(), colour.whiter(0.25F).times(strength * Mth.sin(life * Mth.PI)));
        }
    }

    @Override
    List<Glow> glows()
    {
        if (!isRunning())
            return List.of();
        List<Glow> glows = new ArrayList<>();
        glows.add(new Glow(caster.position().add(0D, 1D, 0D), 4 + level));
        for (AbilityLink link : links)
            if (world.getEntity(link.to()) instanceof LivingEntity victim)
                glows.add(new Glow(victim.getBoundingBox().getCenter(), 5));
        return glows;
    }
}
