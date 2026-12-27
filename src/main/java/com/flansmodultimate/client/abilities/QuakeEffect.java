package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.abilities.AbilityQuake;
import com.flansmodultimate.common.types.AbilityType;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Ground that shakes: walls of light and dust run out from the caster in the beat of the shocks, light breaks through cracks that grow
 * for as long as it lasts, and at high levels lumps of the ground fly up and hang around the caster.
 */
final class QuakeEffect extends HeldEffect
{
    private static final int FADE_TICKS = 24;
    /** Levels from which the shocks throw lumps, and lumps hang in the air. */
    private static final int ROCKS_FROM = 2;
    private static final int HANGING_FROM = 4;
    private static final int CRACK_POINTS = 11;
    private static final int GROUND_SEGMENTS = 56;

    private final Light colour;
    private final Light halo;
    private final float range;
    private final FlyingRocks rocks;
    private final List<Crack> cracks = new ArrayList<>();

    /** A crack in the ground from near the caster outwards, by its points beside them; the branches begin farther out. */
    private record Crack(List<Vec3> points, float from, float width)
    {}

    QuakeEffect(LivingEntity caster, ClientLevel world, int seed, AbilityType type, int level, float power)
    {
        super(caster, world, seed, type, level, FADE_TICKS, power);
        colour = Light.of(type.getColour());
        halo = Light.of(type.getGlowColour());
        range = type.getRange(level);
        rocks = new FlyingRocks(world);
        int count = 4 + level * 2;
        Vec3 middle = caster.position();
        Shapes.Ground ground = new Shapes.Ground(world, middle.add(0D, 1D, 0D), middle.y);
        for (int i = 0; i < count; i++)
        {
            double around = (i + 0.35D * random.nextDouble()) / count * Mth.TWO_PI;
            crack(ground, Vec3.ZERO, around, range * (0.55F + 0.4F * random.nextFloat()), 0F, 1F);
        }
        for (Crack trunk : List.copyOf(cracks))
            for (int i = 0; i < 1 + level / 2 && trunk.points.size() > 4; i++)
            {
                int start = 2 + random.nextInt(trunk.points.size() - 3);
                Vec3 at = trunk.points.get(start).subtract(middle);
                double turned = Math.atan2(at.z, at.x) + (random.nextBoolean() ? 0.7D : -0.7D);
                crack(ground, at, turned, range * (0.15F + 0.2F * random.nextFloat()), (float) at.horizontalDistance(), 0.55F);
            }
    }

    private void crack(Shapes.Ground ground, Vec3 start, double direction, float length, float from, float width)
    {
        List<Vec3> points = new ArrayList<>(CRACK_POINTS);
        for (int i = 0; i < CRACK_POINTS; i++)
        {
            double out = from + length * i / (CRACK_POINTS - 1D);
            double run = length * i / (CRACK_POINTS - 1D);
            double aside = i == 0 ? 0D : (random.nextDouble() - 0.5D) * (0.35D + length * 0.09D);
            Vec3 at = ground.at(start.x + Math.cos(direction) * run - Math.sin(direction) * aside, start.z + Math.sin(direction) * run + Math.cos(direction) * aside);
            // It ends where the ground does.
            if (at == null || out > range * 1.05D)
                break;
            points.add(at);
        }
        if (points.size() > 2)
            cracks.add(new Crack(points, from, width));
    }

    /** How far the shock has got that began this many ticks into the effect, or 0 when it has run out. */
    private float front(float time, float began)
    {
        float run = (time - began) * AbilityQuake.SHOCK_SPEED;
        return run <= 0F || run > AbilityQuake.reach(range, Math.round(began)) + 1.5F ? 0F : run;
    }

    @Override
    void tick()
    {
        super.tick();
        rocks.tick(age);
        if (!isRunning())
            return;
        int beat = (age - 1) % AbilityQuake.SHOCK_TICKS;
        if (beat == 0)
            AbilityEffects.shake(caster.position(), range, 0.3F + 0.16F * level);
        else if (age % 4 == 0)
            AbilityEffects.tremble(caster.position(), range, 0.1F + 0.05F * level);
        float front = front(age, (float) age - 1 - beat);
        if (front > 0F)
            throwUp(front);
        // Pebbles that jump everywhere on the shaking ground
        for (int i = 0; i < 1 + level; i++)
        {
            double around = random.nextDouble() * Mth.TWO_PI;
            double out = range * Math.sqrt(random.nextDouble());
            AbilityGround.stir(world, caster.position().add(Math.cos(around) * out, 0D, Math.sin(around) * out), new Vec3(0D, 0.12D + 0.03D * level, 0D), 2, i == 0);
        }
        if (level >= HANGING_FROM && age > 6 && age % 3 == 0 && age < 90)
        {
            double around = random.nextDouble() * Mth.TWO_PI;
            double out = 2D + random.nextDouble() * range * 0.55D;
            rocks.lift(random, caster.position().add(Math.cos(around) * out, 0D, Math.sin(around) * out), 0.8D + random.nextDouble() * (level - 1.5D), 0.2F + 0.4F * random.nextFloat(), age);
        }
    }

    /** What a shock throws up where it is now. */
    private void throwUp(float front)
    {
        int places = Math.min(26, 5 + Math.round(front * 1.6F));
        double turn = random.nextDouble() * Mth.TWO_PI;
        for (int i = 0; i < places; i++)
        {
            double around = turn + (double) i / places * Mth.TWO_PI;
            Vec3 outwards = new Vec3(Math.cos(around), 0D, Math.sin(around));
            Vec3 at = caster.position().add(outwards.scale(front));
            AbilityGround.stir(world, at, outwards.scale(0.08D).add(0D, 0.16D + 0.04D * level, 0D), 2 + level / 2, i % 2 == 0);
            if (level >= ROCKS_FROM && random.nextFloat() < 0.04F + 0.045F * level)
                rocks.fling(random, at, outwards.scale(0.03D + 0.05D * random.nextDouble()).add(0D, 0.24D + 0.05D * level + 0.12D * random.nextDouble(), 0D), 0.18F + (0.08F + 0.07F * level) * random.nextFloat(), age);
        }
    }

    @Override
    void stopped()
    {
        rocks.letGo(age);
    }

    @Override
    void renderSolids(PoseStack poseStack, MultiBufferSource buffers, Camera camera, float time)
    {
        rocks.render(poseStack, buffers, camera, time);
    }

    @Override
    boolean hasSolids()
    {
        return !rocks.isEmpty();
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        float strength = strength(time);
        if (strength < 0.01F)
            return;
        float partial = partial(time);
        Vec3 foot = caster.getPosition(partial);
        Shapes.Ground ground = new Shapes.Ground(world, foot.add(0D, 1D, 0D), foot.y);
        int corners = Math.max(24, Math.round(GROUND_SEGMENTS * detail));
        float beat = (time % AbilityQuake.SHOCK_TICKS) / AbilityQuake.SHOCK_TICKS;
        float pulse = 0.55F + 0.45F * (1F - beat) * (1F - beat);
        cracks(canvas, time, strength * pulse);
        // A shock of a wide quake is still on its way when the next begins.
        float began = (float) Math.floor(time / AbilityQuake.SHOCK_TICKS) * AbilityQuake.SHOCK_TICKS;
        for (int shock = 0; shock < 2; shock++)
        {
            float start = began - (float) shock * AbilityQuake.SHOCK_TICKS;
            float front = start < 0F ? 0F : front(time, start);
            if (front <= 0F)
                continue;
            float bright = strength * fade(front, range * 0.3F, range + 2F);
            ground.wall(canvas, colour, front, time, corners, bright, 0.5F + 0.32F * level);
            if (level >= 3)
                ground.wall(canvas, halo, front * 0.8F, time + 40F, corners, bright * 0.6F, 0.4F + 0.2F * level);
        }
        if (!AbilityPoses.isOwnView(caster))
        {
            canvas.spot(foot.add(0D, 0.2D, 0D), 0.9D + 0.25D * level, halo.times(strength * 0.4F * pulse));
            for (Vec3 hand : AbilityPoses.lowHands(caster, partial))
            {
                canvas.spot(hand, 0.3D + 0.03D * level, halo.times(strength * 0.6F * pulse));
                canvas.spot(hand, 0.12D, colour.whiter(0.5F).times(strength * pulse));
            }
        }
        dust(canvas, foot, time, strength, detail);
    }

    /** Light out of the depth, which the cracks let through as far as they have got. */
    private void cracks(GlowCanvas canvas, float time, float strength)
    {
        float grown = AbilityQuake.reach(range, Math.round(time)) * rise(time, 0F, 8F);
        for (Crack crack : cracks)
        {
            List<Vec3> open = new ArrayList<>(crack.points.size());
            float out = crack.from;
            for (int i = 0; i < crack.points.size() && out <= grown; i++)
            {
                open.add(crack.points.get(i));
                if (i + 1 < crack.points.size())
                    out += (float) crack.points.get(i).distanceTo(crack.points.get(i + 1));
            }
            float flicker = Arcs.flicker(Arcs.mix(seed, cracks.indexOf(crack), 5L), time * 0.5F);
            double width = crack.width * (0.05D + 0.012D * level);
            canvas.taper(open, width * 7D, width * 2D, halo.times(strength * 0.45F * flicker), halo.times(strength * 0.15F));
            canvas.taper(open, width * 1.6D, width * 0.5D, colour.times(strength * flicker), colour.times(strength * 0.5F));
            canvas.taper(open, width * 0.6D, width * 0.2D, colour.whiter(0.7F).times(strength * flicker), colour.times(strength * 0.6F));
            if (level >= ROCKS_FROM)
                for (int i = 1; i < open.size() - 1; i += 2)
                {
                    // Tongues of light that stand on the cracks
                    double tall = (0.35D + 0.22D * level) * crack.width * (0.6D + 0.4D * Mth.sin(time * 0.35F + i * 2.1F));
                    canvas.line(open.get(i), open.get(i).add(0D, tall, 0D), width * 5D, width * 1.5D, colour.times(strength * 0.4F), colour.times(0F));
                }
        }
    }

    /** Motes that rise from the ground everywhere. */
    private void dust(GlowCanvas canvas, Vec3 foot, float time, float strength, float detail)
    {
        for (int i = 0; i < Math.round(12F * level * detail); i++)
        {
            Random chance = new Random(Arcs.mix(seed, i, 31L));
            float life = (time / (26F + 18F * chance.nextFloat()) + chance.nextFloat()) % 1F;
            double out = range * Math.sqrt(chance.nextDouble()) * 0.9D;
            double around = chance.nextDouble() * Mth.TWO_PI;
            canvas.spot(foot.add(Math.cos(around) * out, life * (0.6D + 0.45D * level), Math.sin(around) * out), 0.04D + 0.04D * chance.nextDouble(),
                colour.whiter(0.3F).times(strength * 0.8F * Mth.sin(life * Mth.PI)));
        }
    }

    @Override
    Glow glow()
    {
        return new Glow(caster.position().add(0D, 0.5D, 0D), isRunning() ? 5 + level : 0);
    }
}
