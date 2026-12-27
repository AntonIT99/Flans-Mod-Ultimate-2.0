package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Corner;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.abilities.BarrierShells;
import com.flansmodultimate.common.types.AbilityType;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * A shell that is almost clear where one looks through it and shines at its edge. Every hit sends rings over it, and cracks spread
 * the less it can still take.
 */
final class BarrierEffect extends HeldEffect
{
    private static final int FADE_TICKS = 8;
    private static final float ALL_AROUND = 180F;
    private static final int RINGS = 14;
    private static final int SEGMENTS = 40;
    private static final int RIM_POINTS = 64;
    private static final int MAX_RIPPLES = 12;
    private static final float RIPPLE_TICKS = 16F;
    /** How fast the ring of a hit runs over the shell, in radians per tick. */
    private static final float RIPPLE_SPEED = 0.075F;
    private static final int MOST_CRACKS = 14;
    /** How much dimmer it is for the eyes behind it. */
    private static final float OWN_VIEW = 0.55F;

    private final BarrierShells.Shell shell;
    private final Light colour;
    private final Light halo;
    private final double radius;
    private final boolean allAround;
    /** From the line of sight to the edge */
    private final double reach;
    private final List<Ripple> ripples = new ArrayList<>();
    private float left = 1F;

    /** A hit, as the direction from the middle it came from. */
    private record Ripple(Vec3 direction, int start)
    {}

    /** The directions the shell is built along at the moment. */
    private record Axes(Vec3 middle, Vec3 pole, Vec3 right, Vec3 up)
    {
        private Vec3 direction(double fromPole, double around)
        {
            double side = Math.sin(fromPole);
            return pole.scale(Math.cos(fromPole)).add(right.scale(Math.cos(around) * side)).add(up.scale(Math.sin(around) * side));
        }
    }

    BarrierEffect(LivingEntity caster, ClientLevel world, int seed, AbilityType type, int level, float power)
    {
        super(caster, world, seed, type, level, FADE_TICKS, power);
        colour = Light.of(type.getColour());
        halo = Light.of(type.getGlowColour());
        radius = type.getRadius(level);
        allAround = type.getAngle(level) >= ALL_AROUND;
        reach = Math.toRadians(type.getAngle(level));
        shell = BarrierShells.raise(caster, radius, type.getAngle(level), null);
    }

    @Override
    void stopped()
    {
        BarrierShells.lower(shell);
    }

    /** It took a hit at the place and has this share of its strength left. */
    void hit(Vec3 at, float shareLeft)
    {
        left = shareLeft;
        if (ripples.size() >= MAX_RIPPLES)
            ripples.remove(0);
        ripples.add(new Ripple(at.subtract(shell.centre()).normalize(), age));
    }

    @Override
    void tick()
    {
        super.tick();
        ripples.removeIf(ripple -> age - ripple.start > RIPPLE_TICKS);
        if (allAround && isRunning() && age % 4 == 0)
        {
            double around = random.nextDouble() * Mth.TWO_PI;
            AbilityGround.stir(world, caster.position().add(Math.cos(around) * radius, 0D, Math.sin(around) * radius), new Vec3(Math.cos(around) * 0.06D, 0.03D, Math.sin(around) * 0.06D), 1, false);
        }
    }

    private Axes axes(float partial)
    {
        Vec3 middle = caster.getPosition(partial).add(0D, caster.getBbHeight() * 0.55D, 0D);
        if (allAround)
            return new Axes(middle, new Vec3(0D, 1D, 0D), new Vec3(1D, 0D, 0D), new Vec3(0D, 0D, 1D));
        Vec3 look = caster.getViewVector(partial);
        Vec3 right = look.cross(new Vec3(0D, 1D, 0D));
        right = right.lengthSqr() < 1.0E-4D ? new Vec3(1D, 0D, 0D) : right.normalize();
        return new Axes(middle, look, right, right.cross(look));
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        float strength = strength(time) * (AbilityPoses.isOwnView(caster) ? OWN_VIEW : 1F);
        if (strength < 0.01F)
            return;
        // It flickers once it is about to give way.
        if (left < 0.35F)
            strength *= 0.75F + 0.25F * Mth.sin(time * 2.1F) * Mth.sin(time * 0.7F);
        Axes axes = axes(partial(time));
        double size = radius * (1D - 0.7D * fade(time, 0F, 7F));
        // All around it stands on the ground, which hides what lies below.
        double whole = allAround ? Math.toRadians(150D) : reach;
        surface(canvas, axes, size, whole, time, strength, detail);
        if (!allAround)
            rim(canvas, axes, size, time, strength);
        for (Ripple ripple : ripples)
            ripple(canvas, axes.middle, size, ripple, time, strength);
        cracks(canvas, axes, size, whole, time, strength);
        for (Vec3 hand : AbilityPoses.hands(caster, partial(time), true))
            canvas.spot(hand, AbilityPoses.isOwnView(caster) ? 0.14D : 0.28D, colour.times(strength * 0.7F));
    }

    private void surface(GlowCanvas canvas, Axes axes, double size, double whole, float time, float strength, float detail)
    {
        int segments = Math.max(16, Math.round(SEGMENTS * detail));
        Light shine = colour.whiter(0.15F);
        Corner[] inner = null;
        for (int ring = 0; ring <= RINGS; ring++)
        {
            float share = (float) ring / RINGS;
            Corner[] outer = new Corner[segments + 1];
            for (int i = 0; i <= segments; i++)
            {
                float around = (float) i / segments;
                Vec3 normal = axes.direction(whole * share, around * Mth.TWO_PI);
                Vec3 at = axes.middle.add(normal.scale(size));
                float edge = allAround ? 0F : share * share * share;
                float bright = strength * (0.09F + 0.75F * canvas.outline(at, normal) + 0.45F * edge + 0.05F * Mth.sin(time * 0.21F + share * 9F) + lit(normal, time));
                outer[i] = new Corner(at, around * 4F + time * 0.004F, share * 2.4F - time * 0.02F, shine.times(Math.max(0F, bright)));
            }
            if (inner != null)
                for (int i = 0; i < segments; i++)
                    canvas.wisps(inner[i], inner[i + 1], outer[i + 1], outer[i]);
            inner = outer;
        }
    }

    /** The light hits leave on this part of the shell. */
    private float lit(Vec3 normal, float time)
    {
        float light = 0F;
        for (Ripple ripple : ripples)
        {
            float passed = time - ripple.start;
            double away = Math.acos(Mth.clamp(normal.dot(ripple.direction), -1D, 1D));
            double off = (away - passed * RIPPLE_SPEED) / 0.2D;
            light += (float) Math.exp(-off * off) * fade(passed, 0F, RIPPLE_TICKS) * 1.1F;
            light += (float) Math.exp(-away * away * 14D) * fade(passed, 0F, 7F) * 1.3F;
        }
        return Math.min(1.6F, light);
    }

    private void rim(GlowCanvas canvas, Axes axes, double size, float time, float strength)
    {
        List<Vec3> points = new ArrayList<>(RIM_POINTS);
        for (int i = 0; i < RIM_POINTS; i++)
        {
            double around = (double) i / RIM_POINTS * Mth.TWO_PI;
            points.add(axes.middle.add(axes.direction(reach * (1D + 0.015D * Math.sin(around * 6D + time * 0.4D)), around).scale(size)));
        }
        canvas.path(points, true, 0.13D, halo.times(strength * 0.55F));
        canvas.path(points, true, 0.035D, colour.whiter(0.6F).times(strength * 0.9F));
    }

    /** Sharp rings that run from where it was hit. */
    private void ripple(GlowCanvas canvas, Vec3 middle, double size, Ripple ripple, float time, float strength)
    {
        float passed = time - ripple.start;
        Vec3 side = ripple.direction.cross(Math.abs(ripple.direction.y) < 0.9D ? new Vec3(0D, 1D, 0D) : new Vec3(1D, 0D, 0D)).normalize();
        Axes own = new Axes(middle, ripple.direction, side, side.cross(ripple.direction));
        for (int ring = 0; ring < 2; ring++)
        {
            float later = passed - ring * 3F;
            if (later <= 0F)
                continue;
            List<Vec3> points = new ArrayList<>(24);
            for (int i = 0; i < 24; i++)
                points.add(middle.add(own.direction(later * RIPPLE_SPEED, i / 24D * Mth.TWO_PI).scale(size)));
            float bright = strength * fade(later, 0F, RIPPLE_TICKS) * (1F - 0.4F * ring);
            canvas.path(points, true, 0.09D, halo.times(bright * 0.7F));
            canvas.path(points, true, 0.025D, colour.whiter(0.7F).times(bright));
        }
        canvas.spot(middle.add(ripple.direction.scale(size)), 0.7D, colour.whiter(0.5F).times(strength * fade(passed, 0F, 6F)));
    }

    private void cracks(GlowCanvas canvas, Axes axes, double size, double whole, float time, float strength)
    {
        int count = Math.round(MOST_CRACKS * (1F - left) * (allAround ? 1.6F : 1F));
        for (int crack = 0; crack < count; crack++)
        {
            Random chance = new Random(Arcs.mix(seed, crack, 13L));
            double fromPole = whole * (0.15D + 0.7D * chance.nextDouble());
            double around = chance.nextDouble() * Mth.TWO_PI;
            double heading = chance.nextDouble() * Mth.TWO_PI;
            List<Vec3> points = new ArrayList<>(7);
            for (int i = 0; i < 7; i++)
            {
                points.add(axes.middle.add(axes.direction(fromPole, around).scale(size)));
                heading += (chance.nextDouble() - 0.5D) * 1.7D;
                double step = 0.5D / radius * (0.6D + 0.8D * chance.nextDouble());
                fromPole += Math.cos(heading) * step;
                around += Math.sin(heading) * step / Math.max(0.25D, Math.sin(fromPole));
            }
            float bright = strength * (0.55F + 0.45F * Mth.sin(time * 0.5F + crack * 1.9F));
            canvas.taper(points, 0.06D, 0.02D, halo.times(bright * 0.7F), halo.times(0F));
            canvas.taper(points, 0.018D, 0.006D, Light.WHITE.times(bright), colour.times(bright * 0.4F));
        }
    }

    @Override
    Glow glow()
    {
        return new Glow(caster.position().add(0D, 1D, 0D), isRunning() ? 6 + level : 0);
    }
}
