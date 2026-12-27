package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Corner;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.abilities.AbilityLink;
import com.flansmodultimate.common.abilities.AbilityVictims;
import com.flansmodultimate.common.types.AbilityType;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * An unseen grip: rings that close around the throat of each victim in the beat of a heart, dark smoke that circles them, and threads
 * back to the clenched hand. High levels tear up the ground below whoever is lifted.
 */
final class ChokeEffect extends HeldEffect
{
    private static final int FADE_TICKS = 10;
    private static final int RING_POINTS = 28;
    private static final int THREAD_POINTS = 24;
    private static final int COLUMN_SEGMENTS = 18;
    /** Ticks between two pulses, the time between two strikes on the server. */
    private static final float PULSE_TICKS = 10F;
    /** Level from which the ground gives way. */
    private static final int DEBRIS_FROM = 3;

    private final Light colour;
    private final Light halo;
    /** The victims seen so far and when the grip closed around them */
    private final Map<Integer, Integer> gripped = new HashMap<>();

    ChokeEffect(LivingEntity caster, ClientLevel world, int seed, AbilityType type, int level, float power)
    {
        super(caster, world, seed, type, level, FADE_TICKS, power);
        colour = Light.of(type.getColour());
        halo = Light.of(type.getGlowColour());
    }

    private static Vec3 throat(LivingEntity victim, float partial)
    {
        return victim.getEyePosition(partial).subtract(0D, victim.getBbHeight() * 0.13D, 0D);
    }

    @Override
    void tick()
    {
        super.tick();
        if (!isRunning())
            return;
        Set<Integer> reached = new HashSet<>();
        for (AbilityLink link : links)
        {
            if (!(world.getEntity(link.to()) instanceof LivingEntity victim) || !victim.isAlive())
                continue;
            reached.add(link.to());
            if (gripped.putIfAbsent(link.to(), age) == null)
                AbilityPoses.hold(victim, AbilityPoses.Gesture.CHOKED);
            // The client moves its own player itself.
            if (victim == Minecraft.getInstance().player)
                AbilityVictims.hold(victim, type.getLiftHeight(level));
            if (level >= DEBRIS_FROM && age % 3 == 0)
                stir(victim);
        }
        gripped.keySet().removeIf(id -> !reached.contains(id) && letGo(id));
    }

    private void stir(LivingEntity victim)
    {
        double around = random.nextDouble() * Mth.TWO_PI;
        Vec3 at = victim.position().add(Math.cos(around) * 0.9D, 0D, Math.sin(around) * 0.9D);
        AbilityGround.stir(world, at, new Vec3(Math.cos(around + 1.8D) * 0.08D, 0.16D + 0.04D * level, Math.sin(around + 1.8D) * 0.08D), level - 1, level > DEBRIS_FROM);
    }

    private boolean letGo(int id)
    {
        if (world.getEntity(id) instanceof LivingEntity victim)
        {
            AbilityPoses.release(victim);
            if (victim == Minecraft.getInstance().player)
                AbilityVictims.release(victim);
        }
        return true;
    }

    @Override
    void stopped()
    {
        gripped.keySet().forEach(this::letGo);
    }

    /** Beats twice in short succession, like a heart, from 0 to 1. */
    private static float beat(float time)
    {
        float phase = time % (PULSE_TICKS * 2F) / PULSE_TICKS;
        return Math.max(fade(phase, 0F, 0.55F) * rise(phase, 0F, 0.08F), 0.7F * fade(phase, 0.45F, 1.1F) * rise(phase, 0.4F, 0.48F));
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        float strength = strength(time);
        if (strength < 0.01F)
            return;
        float partial = partial(time);
        Vec3 hand = AbilityPoses.hands(caster, partial, false).get(0);
        hand(canvas, hand, time, strength);
        for (AbilityLink link : links)
        {
            if (!(world.getEntity(link.to()) instanceof LivingEntity victim))
                continue;
            if (AbilityPoses.isOwnView(victim))
                blackout(canvas, victim, partial, time, strength);
            else
            {
                float closed = rise(time, gripped.getOrDefault(link.to(), age), gripped.getOrDefault(link.to(), age) + 7F);
                Vec3 throat = throat(victim, partial);
                rings(canvas, throat, victim.getBbWidth(), time, closed, strength);
                threads(canvas, hand, throat, link.to(), time, strength * closed);
                smoke(canvas, victim, partial, link.to(), time, strength * closed, detail);
            }
        }
    }

    /** What the hand crushes. */
    private void hand(GlowCanvas canvas, Vec3 hand, float time, float strength)
    {
        boolean own = AbilityPoses.isOwnView(caster);
        double size = (own ? 0.1D : 0.2D) * (1D - 0.25D * beat(time));
        canvas.spot(hand, size * 2.6D, halo.times(strength * 0.55F));
        canvas.spot(hand, size, colour.times(strength * (0.5F + 0.4F * beat(time))));
        for (int i = 0; i < 2 + level / 2; i++)
        {
            Random chance = new Random(Arcs.mix(seed, i, (long) (time / 3F)));
            Vec3 from = hand.add(Shapes.onDome(Math.acos(chance.nextDouble() * 2D - 1D), chance.nextDouble() * Mth.TWO_PI).scale(size * 2.4D));
            canvas.path(GlowCanvas.bolt(chance, from, hand, 3, 0.25D), false, size * 0.07D, colour.whiter(0.35F).times(strength * 0.7F));
        }
    }

    /** Rings that come from outside and tighten with every beat. */
    private void rings(GlowCanvas canvas, Vec3 throat, double width, float time, float closed, float strength)
    {
        float beat = beat(time);
        int count = 2 + level / 2;
        double tight = width * 0.42D * (1D - 0.16D * beat) + (1D - closed) * 1.4D;
        for (int ring = 0; ring < count; ring++)
        {
            double tilt = 0.22D * Math.sin(time * 0.11D + ring * 2.2D);
            double turn = time * (ring % 2 == 0 ? 0.16D : -0.12D) + ring;
            double height = (ring - (count - 1) * 0.5D) * 0.085D;
            List<Vec3> points = new ArrayList<>(RING_POINTS);
            for (int i = 0; i < RING_POINTS; i++)
            {
                double angle = (double) i / RING_POINTS * Mth.TWO_PI;
                double out = tight * (1D + 0.05D * Math.sin(angle * 5D + time * 0.6D + ring));
                points.add(throat.add(Math.cos(angle) * out, height + Math.sin(angle + turn) * tilt * out, Math.sin(angle) * out));
            }
            float bright = strength * closed * (0.45F + 0.55F * beat);
            canvas.path(points, true, 0.1D, halo.times(bright * 0.7F));
            canvas.path(points, true, 0.026D, colour.whiter(0.25F + 0.4F * beat).times(bright));
        }
        canvas.spot(throat, width * 1.1D, halo.times(strength * closed * (0.25F + 0.45F * beat)));
    }

    /** Faint threads that lead back to the hand, along which each beat runs. */
    private void threads(GlowCanvas canvas, Vec3 hand, Vec3 throat, int own, float time, float strength)
    {
        Vec3 way = throat.subtract(hand);
        Vec3 side = way.cross(new Vec3(0D, 1D, 0D));
        side = side.lengthSqr() < 1.0E-4D ? new Vec3(1D, 0D, 0D) : side.normalize();
        Vec3 up = side.cross(way.normalize());
        int count = 1 + level / 2;
        for (int thread = 0; thread < count; thread++)
        {
            List<Vec3> points = new ArrayList<>(THREAD_POINTS);
            for (int i = 0; i < THREAD_POINTS; i++)
            {
                double share = (double) i / (THREAD_POINTS - 1);
                double bow = Math.sin(share * Math.PI) * 0.28D;
                double angle = share * 9D - time * 0.22D + (double) thread / count * Mth.TWO_PI + own;
                points.add(hand.add(way.scale(share)).add(side.scale(Math.cos(angle) * bow)).add(up.scale(Math.sin(angle) * bow)));
            }
            canvas.path(points, false, 0.07D, halo.times(strength * 0.3F));
            canvas.path(points, false, 0.014D, colour.times(strength * 0.55F));
        }
        double run = time % PULSE_TICKS / PULSE_TICKS;
        canvas.spot(hand.add(way.scale(run)), 0.16D, colour.times(strength * 0.7F * Mth.sin((float) run * Mth.PI)));
    }

    /** A funnel of smoke from the ground to the lifted body. */
    private void smoke(GlowCanvas canvas, LivingEntity victim, float partial, int own, float time, float strength, float detail)
    {
        Vec3 feet = victim.getPosition(partial);
        Vec3 ground = onGround(feet.subtract(0D, type.getLiftHeight(level) * 0.5D, 0D), 0D, 0D);
        double height = Math.max(1D, feet.y - ground.y + victim.getBbHeight() * 0.7D);
        int segments = Math.max(8, Math.round(COLUMN_SEGMENTS * detail));
        double low = 0.6D + 0.22D * level;
        double high = victim.getBbWidth() * 0.8D;
        Light foot = halo.times(strength * (0.22F + 0.07F * level));
        Light top = halo.times(0F);
        for (int i = 0; i < segments; i++)
        {
            double from = (double) i / segments * Mth.TWO_PI;
            double to = (double) (i + 1) / segments * Mth.TWO_PI;
            float u = (float) i / segments * 3F + time * 0.03F;
            float next = u + 3F / segments;
            float v = own * 0.37F - time * 0.035F;
            canvas.wisps(new Corner(ground.add(Math.cos(from) * low, 0D, Math.sin(from) * low), u, v, foot), new Corner(ground.add(Math.cos(to) * low, 0D, Math.sin(to) * low), next, v, foot),
                new Corner(ground.add(Math.cos(to) * high, height, Math.sin(to) * high), next, v + 1F, top), new Corner(ground.add(Math.cos(from) * high, height, Math.sin(from) * high), u, v + 1F, top));
        }
        int motes = Math.round(5F * level * detail);
        for (int i = 0; i < motes; i++)
        {
            Random chance = new Random(Arcs.mix(seed, own, i));
            float life = (time / (16F + 14F * chance.nextFloat()) + chance.nextFloat()) % 1F;
            double angle = chance.nextDouble() * Mth.TWO_PI + life * 5D;
            double out = Mth.lerp(life, low, high) * (0.7D + 0.5D * chance.nextDouble());
            Vec3 at = ground.add(Math.cos(angle) * out, height * life, Math.sin(angle) * out);
            canvas.spot(at, 0.06D, colour.times(strength * 0.8F * Mth.sin(life * Mth.PI)));
        }
    }

    /** The victim's own view narrows with every beat. */
    private void blackout(GlowCanvas canvas, LivingEntity victim, float partial, float time, float strength)
    {
        Vec3 look = victim.getViewVector(partial);
        Vec3 right = look.cross(new Vec3(0D, 1D, 0D));
        right = right.lengthSqr() < 1.0E-4D ? new Vec3(1D, 0D, 0D) : right.normalize();
        Vec3 up = right.cross(look);
        Vec3 middle = victim.getEyePosition(partial).add(look);
        float beat = beat(time);
        double inner = 1D - 0.22D * beat;
        Light edge = colour.times(strength * (0.35F + 0.4F * beat));
        Light clear = colour.times(0F);
        for (int i = 0; i < RING_POINTS; i++)
        {
            double from = (double) i / RING_POINTS * Mth.TWO_PI;
            double to = (double) (i + 1) / RING_POINTS * Mth.TWO_PI;
            float u = (float) i / RING_POINTS * 4F;
            float next = u + 4F / RING_POINTS;
            float v = time * 0.02F;
            canvas.wisps(corner(middle, right, up, from, inner, u, v, clear), corner(middle, right, up, to, inner, next, v, clear), corner(middle, right, up, to, 2.1D, next, v + 1F, edge),
                corner(middle, right, up, from, 2.1D, u, v + 1F, edge));
        }
    }

    // A place in the view, where in the picture and how bright
    @SuppressWarnings("java:S107")
    private static Corner corner(Vec3 middle, Vec3 right, Vec3 up, double angle, double out, float u, float v, Light light)
    {
        return new Corner(middle.add(right.scale(Math.cos(angle) * out * 1.4D)).add(up.scale(Math.sin(angle) * out)), u, v, light);
    }

    @Override
    List<Glow> glows()
    {
        if (!isRunning())
            return List.of();
        List<Glow> glows = new ArrayList<>();
        for (AbilityLink link : links)
            if (world.getEntity(link.to()) instanceof LivingEntity victim)
                glows.add(new Glow(throat(victim, 1F), 4 + level));
        return glows;
    }
}
