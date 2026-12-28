package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.abilities.AbilityTutaminis;
import com.flansmodultimate.common.types.AbilityType;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Random;

/** All the energy that was caught leaves the hand at once: a thick bolt with many branches, and fronts of light that widen as they run. */
final class BlastEffect extends ConeEffect
{
    private static final float SPEED = 2.4F;
    private static final int LINGER_TICKS = 14;
    private static final int SEGMENTS = 24;
    /** Seen from this close behind, the bolts point away from the eye and would cover the view. */
    private static final double CLOSE = 2.5D;
    private static final double CLOSE_WIDTH = 0.3D;

    private final Vec3 hand;
    private final int[] targets;
    /** How much was gathered, from 0 to 1 */
    private final float share;
    private final int runTicks;
    private final Arcs arcs;
    private final Light halo;

    // One argument per field of the message
    @SuppressWarnings("java:S107")
    BlastEffect(ClientLevel world, int seed, AbilityType type, int level, Vec3 origin, Vec3 look, Vec3 hand, int[] targets, float share, float power)
    {
        super(world, seed, type, level, origin, look, AbilityTutaminis.BLAST_ANGLE, power);
        this.hand = hand;
        this.targets = targets;
        this.share = Mth.clamp(share, 0.15F, 1F);
        runTicks = Mth.ceil(range / SPEED);
        arcs = new Arcs(type);
        halo = Light.of(type.getGlowColour());
    }

    @Override
    int duration()
    {
        return runTicks + LINGER_TICKS;
    }

    @Override
    Vec3 centre()
    {
        return origin.add(look.scale(Math.min(range, age * SPEED) * 0.5D));
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        int segments = Math.max(12, Math.round(SEGMENTS * detail));
        for (int wave = 0; wave < 2 + level / 2; wave++)
        {
            float front = Math.max(0F, time - wave * 1.7F) * SPEED;
            float strength = power * share * fade(front, range * 0.4F, range * 1.15F) * (float) Math.pow(0.75D, wave);
            shell(canvas, front, time * 2F + wave * 11F, segments, strength * 0.8F);
            rim(canvas, front, time * 2F + wave * 11F, segments, strength);
        }
        float strength = power * (0.5F + 0.5F * share) * fade(time, 2F, runTicks + 9F);
        if (strength < 0.01F)
            return;
        double reach = Math.min(range, (time + 1F) * SPEED * 1.6D);
        double width = (0.05D + 0.035D * level) * (0.5D + share) * (hand.closerThan(canvas.getCameraPosition(), CLOSE) ? CLOSE_WIDTH : 1D);
        long beat = (long) (time / 1.6F);
        List<Vec3> trunk = GlowCanvas.bolt(new Random(Arcs.mix(seed, beat, 1L)), hand, hand.add(look.scale(reach)), 6, 0.07D);
        arcs.bolt(canvas, trunk, width * 1.7D, strength, 0.5F, detail);
        arcs.branches(canvas, Arcs.mix(seed, beat, 2L), time, trunk, Math.round((3 + 2 * level) * detail), 1.2D + 0.5D * level, width * 0.6D, strength * 0.85F, detail);
        for (int side = 0; side < level; side++)
        {
            Random chance = new Random(Arcs.mix(seed, beat, 10L + side));
            Vec3 way = direction(angle * Math.sqrt(chance.nextDouble()), chance.nextDouble() * Mth.TWO_PI);
            arcs.bolt(canvas, GlowCanvas.bolt(chance, hand, hand.add(way.scale(reach * (0.6D + 0.4D * chance.nextDouble()))), 5, 0.12D), width * 0.6D, strength * 0.7F, 0.3F, detail);
        }
        for (int target : targets)
            if (world.getEntity(target) instanceof LivingEntity victim && !AbilityPoses.isOwnView(victim))
                arcs.crawl(canvas, Arcs.mix(seed, target, 4L), time, victim, 2 + level, strength, detail);
        float flash = power * share * fade(time, 0F, 8F);
        canvas.spot(hand, 1.1D + 0.5D * level + time * 0.25D, halo.times(flash * 0.9F));
        canvas.spot(hand, 0.5D + 0.2D * level, Light.WHITE.times(flash * 0.8F));
    }

    @Override
    void tick()
    {
        float front = age * SPEED;
        if (front > range)
            return;
        for (int i = 0; i < 2 + 2 * level; i++)
        {
            Vec3 way = direction(angle * Math.sqrt(random.nextDouble()), random.nextDouble() * Mth.TWO_PI);
            AbilityGround.stir(world, origin.add(way.scale(front)), way.scale(0.3D).add(0D, 0.1D, 0D), 2, i % 2 == 0);
        }
    }

    @Override
    Glow glow()
    {
        return new Glow(centre(), Math.round(15F * share * fade(age, runTicks, duration())));
    }
}
