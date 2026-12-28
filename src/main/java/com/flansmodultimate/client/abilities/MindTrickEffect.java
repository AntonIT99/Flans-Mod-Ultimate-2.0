package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Corner;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.abilities.AbilityBehaviour;
import com.flansmodultimate.common.types.AbilityType;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * A wave of the hand that settles in the minds of others: soft ripples leave the hand, a thread of mist finds each head, and a slow swirl
 * stays around it for as long as the mind is bent.
 */
final class MindTrickEffect extends AbilityEffect
{
    private static final float ALL_AROUND = 180F;
    private static final float WAVE_TICKS = 26F;
    private static final float THREAD_SPEED = 1.1F;
    private static final int FADE_TICKS = 16;
    private static final int THREAD_POINTS = 24;
    private static final int SWIRL_POINTS = 30;
    private static final int MIST_SEGMENTS = 20;
    /** Longest time the sight of a player is blurred. */
    private static final int MAX_BLUR_TICKS = 160;

    private final int level;
    private final Vec3 origin;
    private final Vec3 look;
    private final Vec3 hand;
    private final int[] targets;
    private final float range;
    private final float angle;
    private final int lasting;
    private final boolean turning;
    private final float power;
    private final Light colour;
    private final Light halo;
    private final Shapes.Ground ground;
    private final Set<Integer> awake = new HashSet<>();

    // One argument per field of the message
    @SuppressWarnings("java:S107")
    MindTrickEffect(ClientLevel world, int seed, AbilityType type, int level, Vec3 origin, Vec3 look, Vec3 hand, double feet, int[] targets, float power)
    {
        super(world, seed);
        this.level = level;
        this.origin = origin;
        this.look = look;
        this.hand = hand;
        this.targets = targets;
        this.power = power;
        range = type.getRange(level);
        angle = type.getAngle(level);
        lasting = type.getDurationTicks(level);
        turning = type.turnsMinds(level);
        colour = Light.of(type.getColour());
        halo = Light.of(type.getGlowColour());
        ground = new Shapes.Ground(world, origin, feet);
    }

    /** One of the minds is its own again. */
    @Override
    void freed(Entity entity, AbilityType ability)
    {
        if (ability.getBehaviour() == AbilityBehaviour.MIND_TRICK)
            awake.add(entity.getId());
    }

    @Override
    int duration()
    {
        return targets.length == 0 ? Math.round(WAVE_TICKS) + FADE_TICKS : lasting + FADE_TICKS;
    }

    @Override
    Vec3 centre()
    {
        return origin;
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        wave(canvas, time, detail);
        for (int target : targets)
            if (world.getEntity(target) instanceof LivingEntity victim && victim.isAlive())
                mind(canvas, victim, target, time);
    }

    /** What reaches one of the minds, and what then holds it. */
    private void mind(GlowCanvas canvas, LivingEntity victim, int target, float time)
    {
        float arrival = (float) Math.min(range, victim.position().distanceTo(origin)) / THREAD_SPEED;
        thread(canvas, victim, time, arrival);
        int end = victim instanceof Player ? Math.min(MAX_BLUR_TICKS, lasting) : lasting;
        float strength = awake.contains(target) ? 0F : power * rise(time, arrival, arrival + 8F) * fade(time, end, (float) end + FADE_TICKS);
        if (strength < 0.01F)
            return;
        if (AbilityPoses.isOwnView(victim))
            Shapes.veil(canvas, victim, partial(time), time * 0.02F, colour.times(strength * 0.5F));
        else
            swirl(canvas, victim, time, strength);
    }

    private float partial(float time)
    {
        return Mth.clamp(time - age, 0F, 1F);
    }

    /** What leaves the hand. */
    private void wave(GlowCanvas canvas, float time, float detail)
    {
        float strength = power * rise(time, 0F, 3F) * fade(time, WAVE_TICKS * 0.35F, WAVE_TICKS);
        if (strength < 0.01F)
            return;
        canvas.spot(hand, 0.45D + 0.08D * level, halo.times(strength * 0.6F));
        canvas.spot(hand, 0.16D + 0.03D * level, colour.whiter(0.6F).times(strength));
        float share = time / WAVE_TICKS;
        if (angle >= ALL_AROUND)
        {
            float reach = range * (1F - (1F - share) * (1F - share));
            Shapes.dome(canvas, origin, colour, reach, time * 0.5F, Math.max(16, Math.round(34F * detail)), strength * 0.6F);
            Shapes.dome(canvas, origin, halo, reach * 0.7F, time * 0.5F + 30F, Math.max(16, Math.round(30F * detail)), strength * 0.4F);
            ground.wall(canvas, colour, reach, time * 0.6F, Math.max(24, Math.round(60F * detail)), strength * 0.8F, 1.5F);
            return;
        }
        Vec3 right = look.cross(Math.abs(look.y) < 0.95D ? new Vec3(0D, 1D, 0D) : new Vec3(1D, 0D, 0D)).normalize();
        Vec3 up = right.cross(look);
        double open = Math.tan(Math.toRadians(Math.min(50F, angle))) * 0.6D;
        for (int ripple = 0; ripple < 3 + level; ripple++)
        {
            float own = (time - ripple * 2.5F) / WAVE_TICKS;
            if (own <= 0F || own >= 1F)
                continue;
            double away = Math.min(range, 7D + level * 2D) * own;
            double out = 0.12D + away * open;
            double before = Math.max(0.05D, out - 0.35D - away * 0.05D);
            float bright = strength * (1F - own) * (1F - 0.1F * ripple);
            // Rings of mist rather than lines, so that it stays soft
            for (int i = 0; i < MIST_SEGMENTS; i++)
            {
                Vec3 from = around(right, up, (double) i / MIST_SEGMENTS * Mth.TWO_PI);
                Vec3 to = around(right, up, (double) (i + 1) / MIST_SEGMENTS * Mth.TWO_PI);
                Vec3 middle = hand.add(look.scale(away));
                float u = (float) i / MIST_SEGMENTS * 3F + ripple * 0.3F;
                float next = u + 3F / MIST_SEGMENTS;
                canvas.wisps(new Corner(middle.add(from.scale(before)), u, time * 0.02F, halo.times(0F)), new Corner(middle.add(to.scale(before)), next, time * 0.02F, halo.times(0F)),
                    new Corner(middle.add(to.scale(out)), next, 0.4F + time * 0.02F, colour.times(bright)), new Corner(middle.add(from.scale(out)), u, 0.4F + time * 0.02F, colour.times(bright)));
            }
        }
    }

    private static Vec3 around(Vec3 right, Vec3 up, double angle)
    {
        return right.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
    }

    /** Mist that winds from the hand to a head. */
    private void thread(GlowCanvas canvas, LivingEntity victim, float time, float arrival)
    {
        float strength = power * fade(time, arrival + 2F, arrival + 18F);
        if (strength < 0.01F || AbilityPoses.isOwnView(victim))
            return;
        Vec3 way = victim.getEyePosition(partial(time)).subtract(hand);
        Vec3 side = way.cross(new Vec3(0D, 1D, 0D));
        side = side.lengthSqr() < 1.0E-4D ? new Vec3(1D, 0D, 0D) : side.normalize();
        double run = Mth.clamp(time / Math.max(1F, arrival), 0F, 1F);
        for (int strand = 0; strand < 2; strand++)
        {
            List<Vec3> line = new ArrayList<>(THREAD_POINTS);
            for (int i = 0; i < THREAD_POINTS; i++)
            {
                double share = run * i / (THREAD_POINTS - 1);
                double bow = Math.sin(share * Math.PI) * (0.3D + 0.02D * way.length());
                double turn = share * 7D - time * 0.12D + strand * Math.PI;
                line.add(hand.add(way.scale(share)).add(side.scale(Math.cos(turn) * bow)).add(0D, Math.sin(turn) * bow * 0.6D, 0D));
            }
            canvas.taper(line, 0.06D, 0.22D, halo.times(0F), halo.times(strength * 0.5F));
            canvas.taper(line, 0.01D, 0.045D, colour.times(strength * 0.1F), colour.whiter(0.4F).times(strength * 0.8F));
        }
    }

    /** The swirl around a head; whoever fights for the caster also wears a crown of light. */
    private void swirl(GlowCanvas canvas, LivingEntity victim, float time, float strength)
    {
        Vec3 head = victim.getEyePosition(partial(time)).add(0D, 0.05D, 0D);
        double wide = Math.max(0.42D, victim.getBbWidth() * 0.72D);
        for (int arm = 0; arm < 2 + level / 2; arm++)
        {
            List<Vec3> line = new ArrayList<>(SWIRL_POINTS);
            double lean = 0.35D * Math.sin(time * 0.03D + arm * 2D);
            for (int i = 0; i < SWIRL_POINTS; i++)
            {
                double share = (double) i / (SWIRL_POINTS - 1);
                double turn = arm * 2.4D + time * 0.09D + share * 4.2D;
                double out = wide * (1.15D - 0.35D * share);
                line.add(head.add(Math.cos(turn) * out, 0.18D * (arm - 1) + lean * Math.sin(turn) * out, Math.sin(turn) * out));
            }
            canvas.taper(line, 0.02D, 0.14D, halo.times(0F), halo.times(strength * 0.5F));
            canvas.taper(line, 0.004D, 0.03D, colour.times(0F), colour.whiter(0.4F).times(strength * 0.8F));
        }
        canvas.spot(head, wide * 1.7D, halo.times(strength * (0.28F + 0.08F * Mth.sin(time * 0.15F))));
        for (int i = 0; i < 5 + level; i++)
        {
            Random chance = new Random(Arcs.mix(seed, i, victim.getId()));
            double turn = chance.nextDouble() * Mth.TWO_PI + time * (0.04D + 0.05D * chance.nextDouble());
            canvas.spot(head.add(Math.cos(turn) * wide * 1.2D, 0.5D * (chance.nextDouble() - 0.4D) + 0.06D * Mth.sin(time * 0.1F + i), Math.sin(turn) * wide * 1.2D), 0.04D,
                colour.whiter(0.5F).times(strength * (0.5F + 0.5F * Mth.sin(time * 0.2F + i * 2F))));
        }
        if (turning && !(victim instanceof Player))
            canvas.path(Shapes.ring(head.add(0D, 0.55D, 0D), wide * 0.8D, 0.05D, time * 0.08D, 30), true, 0.05D, colour.whiter(0.3F).times(strength * (0.7F + 0.3F * Mth.sin(time * 0.25F))));
    }

    @Override
    Glow glow()
    {
        return new Glow(hand, Math.round((6F + level) * fade(age, 4F, WAVE_TICKS)));
    }
}
