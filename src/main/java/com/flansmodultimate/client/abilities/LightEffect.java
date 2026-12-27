package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Corner;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.types.AbilityType;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * A flash from the raised hand with rays that fan out over everything it reaches, and a beam onto each of those who fear it. High
 * levels raise a pillar of light around the caster that reaches for the sky, with ribbons that wind up it and rings that run out over
 * the ground.
 */
final class LightEffect extends AbilityEffect
{
    /** Level from which a pillar rises. */
    static final int PILLAR_FROM = 4;
    private static final int MAX_LEVEL = 5;
    private static final float ALL_AROUND = 180F;
    private static final float WAVE_SPEED = 1.6F;
    private static final int RAYS = 26;
    private static final int PILLAR_SEGMENTS = 28;
    private static final int RIBBON_POINTS = 40;
    private static final int GROUND_SEGMENTS = 64;
    private static final int MOTES = 90;
    /** When the light on a target is brightest, and when it is gone. */
    private static final float TOUCH_TICKS = 24F;

    private final Vec3 origin;
    private final Vec3 look;
    private final Vec3 hand;
    private final double feet;
    private final int level;
    private final float range;
    private final boolean allAround;
    private final boolean pillar;
    private final int[] targets;
    private final boolean own;
    private final Light colour;
    private final Light halo;
    private final float power;
    private final int duration;
    private final Shapes.Ground ground;
    private final List<Ray> beams = new ArrayList<>();

    private record Ray(Vec3 direction, float length, float width, float start)
    {}

    // One argument per field of the message
    @SuppressWarnings("java:S107")
    LightEffect(ClientLevel world, int seed, AbilityType type, int level, Vec3 origin, Vec3 look, double feet, int[] targets, @Nullable LivingEntity caster, float power)
    {
        super(world, seed);
        this.origin = origin;
        this.look = look;
        this.feet = feet;
        this.level = level;
        this.targets = targets;
        this.power = power;
        range = type.getRange(level);
        allAround = type.getAngle(level) >= ALL_AROUND;
        pillar = level >= PILLAR_FROM;
        own = caster != null && AbilityPoses.isOwnView(caster);
        double tall = caster == null ? 1.8D : caster.getBbHeight();
        hand = own ? origin.add(look.scale(1.6D)).add(0D, 0.7D, 0D) : new Vec3(origin.x, feet + tall * 1.25D, origin.z);
        colour = Light.of(type.getColour());
        halo = Light.of(type.getGlowColour());
        duration = pillar ? 44 + 8 * (level - PILLAR_FROM) : 26;
        ground = new Shapes.Ground(world, origin, feet);
        double spread = Math.toRadians(Math.min(type.getAngle(level), 75F));
        for (int i = 0; i < RAYS + 8 * level; i++)
            beams.add(new Ray(allAround ? Shapes.onDome(Math.acos(1D - random.nextDouble() * 1.2D), random.nextDouble() * Mth.TWO_PI) : within(spread), range * (0.35F + 0.65F * random.nextFloat()),
                0.05F + 0.09F * random.nextFloat(), random.nextFloat() * 4F));
    }

    private Vec3 within(double spread)
    {
        Vec3 right = look.cross(Math.abs(look.y) < 0.95D ? new Vec3(0D, 1D, 0D) : new Vec3(1D, 0D, 0D)).normalize();
        Vec3 up = right.cross(look);
        double out = spread * Math.sqrt(random.nextDouble());
        double around = random.nextDouble() * Mth.TWO_PI;
        return look.scale(Math.cos(out)).add(right.scale(Math.sin(out) * Math.cos(around))).add(up.scale(Math.sin(out) * Math.sin(around)));
    }

    @Override
    int duration()
    {
        return duration;
    }

    @Override
    Vec3 centre()
    {
        return origin;
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        flash(canvas, time);
        rays(canvas, time);
        wave(canvas, time, detail);
        for (int target : targets)
            touch(canvas, world.getEntity(target), time);
        if (pillar)
            pillar(canvas, time, detail);
        motes(canvas, time, detail);
    }

    private void flash(GlowCanvas canvas, float time)
    {
        float strength = power * rise(time, 0F, 1.5F) * fade(time, 1.5F, 10F + level);
        if (strength < 0.01F)
            return;
        double size = 1D + 0.4D * level;
        float near = near(canvas, size);
        canvas.spot(hand, size * 3.4D, halo.times(strength * near * 0.7F));
        canvas.spot(hand, size * 1.6D, colour.times(strength * near));
        canvas.spot(hand, size * 0.6D, Light.WHITE.times(strength * near));
        // The points of a star
        for (int i = 0; i < 4; i++)
        {
            double angle = i * Math.PI * 0.5D;
            Vec3 view = canvas.getCameraPosition().subtract(hand).normalize();
            Vec3 right = view.cross(new Vec3(0D, 1D, 0D)).normalize();
            Vec3 tip = right.scale(Math.cos(angle)).add(right.cross(view).scale(Math.sin(angle))).scale(size * (i % 2 == 0 ? 3.2D : 2.2D) * (0.6D + 0.4D * strength));
            canvas.beam(hand, hand.add(tip), 0.14D, colour.whiter(0.6F).times(strength * strength * near), colour.times(0F));
        }
    }

    /** How much of a flash of this size is shown: right before the eyes all of it would be nothing but a white screen. */
    private float near(GlowCanvas canvas, double size)
    {
        return Mth.clamp((float) (canvas.getCameraPosition().distanceTo(hand) / (size * 4D)), own ? 0.3F : 0.15F, 1F);
    }

    private void rays(GlowCanvas canvas, float time)
    {
        // Close to the hand they all lie on top of each other.
        float halos = 0.35F * near(canvas, 1D + 0.4D * level);
        for (Ray ray : beams)
        {
            float strength = power * rise(time, ray.start, ray.start + 2F) * fade(time, ray.start + 2F, ray.start + 15F);
            if (strength < 0.01F)
                continue;
            double reach = ray.length * (1D - fade(time, ray.start - 1F, ray.start + 7F));
            Vec3 start = hand.add(ray.direction.scale(0.35D));
            Vec3 end = hand.add(ray.direction.scale(Math.max(0.5D, reach)));
            canvas.line(start, end, ray.width * 0.6D, ray.width * 5D, halo.times(strength * halos), halo.times(0F));
            canvas.line(start, end, ray.width * 0.25D, ray.width, colour.whiter(0.6F).times(strength * 0.7F), colour.times(0F));
        }
    }

    /** The front of the light: a dome and rings on the ground where it goes all around, else only its rays show it. */
    private void wave(GlowCanvas canvas, float time, float detail)
    {
        float front = Math.min(range, time * WAVE_SPEED);
        float run = range / WAVE_SPEED;
        float strength = power * fade(time, run * 0.5F, run + 10F);
        int segments = Math.max(16, Math.round(32F * detail));
        if (allAround)
            Shapes.dome(canvas, origin, colour.whiter(0.3F), front, time, segments, strength * 0.45F);
        if (!pillar)
            return;
        int corners = Math.max(24, Math.round(GROUND_SEGMENTS * detail));
        ground.wall(canvas, colour, front, time, corners, strength * 0.8F, 1.8F + 0.3F * level);
        for (int echo = 1; echo < level - 1; echo++)
        {
            float later = time - 6F * echo;
            if (later > 0F)
                ground.wall(canvas, halo, Math.min(range, later * WAVE_SPEED) * (1F - 0.12F * echo), time + 30F * echo, corners, power * 0.5F * fade(later, run * 0.4F, run + 6F), 1.1F);
        }
    }

    /** A shaft of light that falls on somebody and burns off them. */
    private void touch(GlowCanvas canvas, @Nullable Entity target, float time)
    {
        if (target == null)
            return;
        Vec3 foot = target.getPosition(Mth.clamp(time - age, 0F, 1F));
        float arrival = (float) Math.min(8D, foot.distanceTo(origin) / WAVE_SPEED);
        float strength = power * rise(time, arrival, arrival + 2F) * fade(time, arrival + 2F, arrival + TOUCH_TICKS);
        if (strength < 0.01F)
            return;
        double height = target.getBbHeight();
        double wide = target.getBbWidth();
        if (AbilityPoses.isOwnView(target))
        {
            // Blinding, but never more than for a moment
            canvas.spot(target.getEyePosition().add(target.getViewVector(1F).scale(1.2D)), 1.8D, colour.whiter(0.4F).times(strength * strength * 0.75F));
            return;
        }
        Vec3 sky = foot.add(0D, height + 3D + level, 0D);
        canvas.line(foot, sky, wide * 1.1D, wide * 1.7D, halo.times(strength * 0.55F), halo.times(0F));
        canvas.line(foot, sky, wide * 0.45D, wide * 0.8D, colour.whiter(0.5F).times(strength * 0.7F), colour.times(0F));
        canvas.spot(foot.add(0D, height * 0.55D, 0D), height * 0.9D, colour.times(strength * 0.7F));
        Random chance = new Random(Arcs.mix(seed, target.getId(), 5L));
        for (int i = 0; i < 12; i++)
        {
            float life = Mth.clamp((time - arrival - chance.nextFloat() * 6F) / 14F, 0F, 1F);
            double angle = chance.nextDouble() * Mth.TWO_PI;
            Vec3 at = foot.add(Math.cos(angle) * wide * (0.5D + life), height * chance.nextDouble() + life * 1.6D, Math.sin(angle) * wide * (0.5D + life));
            canvas.spot(at, 0.09D * (1D - life), colour.whiter(0.6F).times(power * Mth.sin(life * Mth.PI)));
        }
    }

    private void pillar(GlowCanvas canvas, float time, float detail)
    {
        float strength = power * rise(time, 2F, 8F) * fade(time, duration * 0.45F, duration);
        if (strength < 0.01F)
            return;
        boolean whole = level >= MAX_LEVEL;
        double height = (whole ? 46D : 22D) * (1D - fade(time, 1F, 13F));
        double wide = (whole ? 1.7D : 1.05D) * (1D + 0.06D * Mth.sin(time * 0.7F)) * (0.55D + 0.45D * strength);
        Vec3 foot = new Vec3(origin.x, feet, origin.z);
        Vec3 top = foot.add(0D, height, 0D);
        // Whoever stands in it looks out through its light.
        double away = canvas.getCameraPosition().subtract(foot).multiply(1D, 0D, 1D).length();
        float clear = Mth.clamp((float) (away / (wide * 6D)), 0.12F, 1F);
        canvas.line(foot, top, wide * 2.6D, wide * 1.6D, halo.times(strength * 0.6F * clear), halo.times(0F));
        canvas.line(foot, top, wide, wide * 0.6D, colour.times(strength * 0.8F * clear), colour.times(0F));
        canvas.line(foot, top, wide * 0.35D, wide * 0.2D, Light.WHITE.times(strength * clear), colour.times(0F));
        canvas.spot(foot.add(0D, 0.4D, 0D), wide * 3.4D, halo.times(strength * 0.7F * clear));

        int segments = Math.max(12, Math.round(PILLAR_SEGMENTS * detail));
        for (int layer = 0; layer < 2; layer++)
        {
            double out = wide * (1.5D + 0.9D * layer);
            float turn = time * (layer == 0 ? 0.03F : -0.02F);
            Light low = colour.times(strength * clear * (layer == 0 ? 0.6F : 0.4F));
            Light high = colour.times(0F);
            for (int i = 0; i < segments; i++)
            {
                double from = (double) i / segments * Mth.TWO_PI;
                double to = (double) (i + 1) / segments * Mth.TWO_PI;
                float u = (float) i / segments * 3F + turn;
                float next = u + 3F / segments;
                float v = time * 0.07F;
                double tall = height * (0.8D - 0.25D * layer);
                canvas.wisps(new Corner(foot.add(Math.cos(from) * out, 0D, Math.sin(from) * out), u, v, low), new Corner(foot.add(Math.cos(to) * out, 0D, Math.sin(to) * out), next, v, low),
                    new Corner(foot.add(Math.cos(to) * out, tall, Math.sin(to) * out), next, v + 2.5F, high), new Corner(foot.add(Math.cos(from) * out, tall, Math.sin(from) * out), u, v + 2.5F, high));
            }
        }
        int ribbons = whole ? 6 : 3;
        for (int ribbon = 0; ribbon < ribbons; ribbon++)
        {
            List<Vec3> points = new ArrayList<>(RIBBON_POINTS);
            for (int i = 0; i < RIBBON_POINTS; i++)
            {
                double share = (double) i / (RIBBON_POINTS - 1);
                double angle = (double) ribbon / ribbons * Mth.TWO_PI + share * 11D - time * 0.16D;
                double out = wide * (2.1D + 0.5D * Math.sin(share * 9D + time * 0.2D + ribbon)) * (1D - 0.45D * share);
                points.add(foot.add(Math.cos(angle) * out, height * 0.85D * share, Math.sin(angle) * out));
            }
            canvas.taper(points, 0.22D, 0.05D, halo.times(strength * 0.6F), halo.times(0F));
            canvas.taper(points, 0.06D, 0.015D, colour.whiter(0.6F).times(strength), colour.times(0F));
        }
    }

    /** Sparks that drift upwards over the whole place. */
    private void motes(GlowCanvas canvas, float time, float detail)
    {
        if (!allAround)
            return;
        Random chance = new Random(seed + 7L);
        int count = Math.round(MOTES * detail * (pillar ? 1F : 0.5F));
        for (int i = 0; i < count; i++)
        {
            double angle = chance.nextDouble() * Mth.TWO_PI;
            double out = range * 0.8D * Math.sqrt(chance.nextDouble());
            float start = (float) (out / WAVE_SPEED) + chance.nextFloat() * 6F;
            double high = 2.5D * chance.nextDouble();
            float life = rise(time, start, duration);
            if (life <= 0F)
                continue;
            float bright = power * Mth.sin(life * Mth.PI) * (0.7F + 0.3F * Mth.sin(time * 0.9F + i));
            Vec3 at = new Vec3(origin.x + Math.cos(angle) * out, feet + high + life * 3D, origin.z + Math.sin(angle) * out);
            canvas.spot(at, 0.13D, halo.times(bright * 0.6F));
            canvas.spot(at, 0.05D, colour.whiter(0.7F).times(bright));
        }
    }

    @Override
    List<Glow> glows()
    {
        List<Glow> glows = new ArrayList<>();
        glows.add(new Glow(hand, Math.round(15F * fade(age, pillar ? duration * 0.5F : 4F, duration))));
        int left = Math.round(12F * fade(age, 4F, TOUCH_TICKS));
        for (int target : targets)
        {
            Entity touched = world.getEntity(target);
            if (touched != null && left > 0 && glows.size() < 8)
                glows.add(new Glow(touched.position().add(0D, 1D, 0D), left));
        }
        return glows;
    }
}
