package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.abilities.AbilityLink;
import com.flansmodultimate.common.abilities.AbilityTelekinesis;
import com.flansmodultimate.common.abilities.AbilityVictims;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.types.AbilityType;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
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
 * An unseen hand around whatever is carried: bands of light that circle it, a stream of waves between it and the open palm, and dust
 * and stones that rise with it, all as large as what it holds.
 */
final class TelekinesisEffect extends HeldEffect
{
    private static final int FADE_TICKS = 12;
    private static final int BAND_POINTS = 36;
    private static final int STREAM_POINTS = 26;
    /** Level from which stones rise too. */
    private static final int STONES_FROM = 2;
    private static final double LARGEST = 9D;

    private final Light colour;
    private final Light halo;
    private final FlyingRocks rocks;
    /** What is carried, with the time it was seized */
    private final Map<Integer, Load> loads = new HashMap<>();

    private record Load(int since, double distance)
    {}

    TelekinesisEffect(LivingEntity caster, ClientLevel world, int seed, AbilityType type, int level, float power)
    {
        super(caster, world, seed, type, level, FADE_TICKS, power);
        colour = Light.of(type.getColour());
        halo = Light.of(type.getGlowColour());
        rocks = new FlyingRocks(world);
    }

    /** Half of the size of what is drawn around the entity. */
    private static double size(Entity entity)
    {
        // The box of a vehicle that moves is smaller than what is seen of it.
        double wide = entity instanceof Driveable vehicle ? vehicle.getBoundingBoxForCulling().getSize() * 0.75D : entity.getBbWidth();
        return Math.min(LARGEST, 0.35D + 0.62D * Math.max(wide, entity.getBbHeight() * 0.85D));
    }

    private static Vec3 middle(Entity entity, float partial)
    {
        return entity.getPosition(partial).add(0D, entity.getBbHeight() * 0.5D, 0D);
    }

    @Override
    void tick()
    {
        super.tick();
        rocks.tick(age);
        if (!isRunning())
            return;
        Set<Integer> reached = new HashSet<>();
        for (int i = 0; i < links.size(); i++)
        {
            Entity entity = world.getEntity(links.get(i).to());
            if (entity == null)
                continue;
            reached.add(entity.getId());
            Load load = loads.computeIfAbsent(entity.getId(), id -> new Load(age, AbilityTelekinesis.distance(caster, entity, type.getRange(level))));
            // The client moves its own player itself.
            if (entity == Minecraft.getInstance().player)
                AbilityVictims.carry((LivingEntity) entity, AbilityTelekinesis.place(caster, entity, load.distance, i, links.size(), (double) age - load.since));
            stir(entity, age - load.since);
        }
        loads.keySet().removeIf(id -> !reached.contains(id) && letGo(id));
    }

    private void stir(Entity entity, int held)
    {
        double size = size(entity);
        Vec3 below = onGround(entity.position(), 0D, 0D);
        for (int i = 0; i < Math.min(5, 1 + level / 2 + (int) (size / 3D)); i++)
        {
            double around = random.nextDouble() * Mth.TWO_PI;
            Vec3 out = new Vec3(Math.cos(around), 0D, Math.sin(around));
            AbilityGround.stir(world, below.add(out.scale(size * (0.6D + 0.5D * random.nextDouble()))), new Vec3(-out.z * 0.1D, 0.1D + 0.03D * level, out.x * 0.1D), 1 + level / 2, random.nextInt(3) == 0);
        }
        if (level >= STONES_FROM && held % 9 == 0)
        {
            double around = random.nextDouble() * Mth.TWO_PI;
            Vec3 at = below.add(Math.cos(around) * size, 0D, Math.sin(around) * size);
            rocks.lift(random, at, 0.8D + random.nextDouble() * (entity.getBbHeight() + 0.8D), (float) (0.1D + 0.05D * random.nextDouble() * level), age);
        }
    }

    private boolean letGo(int id)
    {
        Entity entity = world.getEntity(id);
        if (entity != null && entity == Minecraft.getInstance().player)
            AbilityVictims.release((LivingEntity) entity);
        return true;
    }

    @Override
    void stopped()
    {
        loads.keySet().forEach(this::letGo);
        rocks.letGo(age);
    }

    @Override
    boolean hasSolids()
    {
        return !rocks.isEmpty();
    }

    @Override
    void renderSolids(PoseStack poseStack, MultiBufferSource buffers, Camera camera, float time)
    {
        rocks.render(poseStack, buffers, camera, time);
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        float strength = strength(time);
        if (strength < 0.01F)
            return;
        float partial = partial(time);
        boolean own = AbilityPoses.isOwnView(caster);
        Vec3 hand = AbilityPoses.hands(caster, partial, false).get(0);
        double palm = own ? 0.11D : 0.24D;
        canvas.spot(hand, palm * 2.6D, halo.times(strength * 0.55F));
        canvas.spot(hand, palm, colour.whiter(0.4F).times(strength * 0.7F));
        for (AbilityLink link : links)
        {
            Entity entity = world.getEntity(link.to());
            if (entity == null || AbilityPoses.isOwnView(entity))
                continue;
            Load load = loads.get(link.to());
            float closed = load == null ? 0F : rise(time, load.since, load.since + 10F);
            Vec3 middle = middle(entity, partial);
            double size = size(entity);
            bands(canvas, middle, size, link.to(), time, strength * closed, 1D + 1.2D * (1F - closed));
            stream(canvas, hand, middle, size, time, strength * closed, own);
            motes(canvas, middle, size, link.to(), time, strength * closed, detail);
        }
    }

    /** Bands that turn around it at different slants, each with a bright place that runs along. */
    private void bands(GlowCanvas canvas, Vec3 middle, double size, int id, float time, float strength, double wide)
    {
        if (strength < 0.01F)
            return;
        int count = 2 + level;
        double thick = 0.02D + 0.008D * size;
        for (int band = 0; band < count; band++)
        {
            double slant = 0.25D + 1.05D * band / count;
            double turn = time * 0.035D * (band % 2 == 0 ? 1D : -1.3D) + band * 2.1D + id;
            Vec3 first = new Vec3(Math.cos(turn), 0D, Math.sin(turn));
            Vec3 second = new Vec3(-Math.sin(turn) * Math.cos(slant), Math.sin(slant), Math.cos(turn) * Math.cos(slant));
            double radius = size * wide * (1.05D + 0.07D * Math.sin(time * 0.17D + band));
            List<Vec3> points = new ArrayList<>(BAND_POINTS);
            for (int i = 0; i < BAND_POINTS; i++)
            {
                double angle = (double) i / BAND_POINTS * Mth.TWO_PI;
                points.add(middle.add(first.scale(Math.cos(angle) * radius)).add(second.scale(Math.sin(angle) * radius)));
            }
            float bright = strength * (0.28F + 0.1F * Mth.sin(time * 0.23F + band * 1.7F));
            canvas.path(points, true, thick * 4.5D, halo.times(bright * 0.6F));
            canvas.path(points, true, thick, colour.whiter(0.3F).times(bright));
            // The bright place with its tail
            List<Vec3> tail = new ArrayList<>(12);
            double head = time * (0.16D + 0.02D * band) + band * 1.3D;
            for (int i = 0; i < 12; i++)
            {
                double angle = head - (11 - i) * 0.09D;
                tail.add(middle.add(first.scale(Math.cos(angle) * radius)).add(second.scale(Math.sin(angle) * radius)));
            }
            canvas.taper(tail, thick, thick * 4D, colour.times(0F), colour.whiter(0.6F).times(strength));
            canvas.spot(tail.get(11), thick * 9D, colour.whiter(0.5F).times(strength * 0.8F));
        }
        canvas.spot(middle, size * 1.9D, halo.times(strength * 0.16F));
    }

    /** Rings of light that run from the palm to it and widen on the way, as the air gives way to the will of the caster. */
    private void stream(GlowCanvas canvas, Vec3 hand, Vec3 middle, double size, float time, float strength, boolean own)
    {
        Vec3 way = middle.subtract(hand);
        double length = way.length();
        if (length < 0.5D || strength < 0.01F)
            return;
        Vec3 ahead = way.scale(1D / length);
        Vec3 side = ahead.cross(new Vec3(0D, 1D, 0D));
        side = side.lengthSqr() < 1.0E-4D ? new Vec3(1D, 0D, 0D) : side.normalize();
        Vec3 up = side.cross(ahead);
        // In the own view the rings would hide what is carried.
        float seen = own ? 0.35F : 1F;
        int rings = 3 + level;
        for (int ring = 0; ring < rings; ring++)
        {
            float share = (time * 0.045F + (float) ring / rings) % 1F;
            double radius = Mth.lerp(share, 0.1D, size * 0.8D);
            Vec3 at = hand.add(way.scale(share));
            List<Vec3> points = new ArrayList<>(24);
            for (int i = 0; i < 24; i++)
            {
                double angle = i / 24D * Mth.TWO_PI;
                double wave = radius * (1D + 0.06D * Math.sin(angle * 4D + time * 0.5D + ring));
                points.add(at.add(side.scale(Math.cos(angle) * wave)).add(up.scale(Math.sin(angle) * wave)));
            }
            float bright = strength * seen * Mth.sin(share * Mth.PI) * 0.55F;
            canvas.path(points, true, 0.05D + 0.02D * level, halo.times(bright * 0.6F));
            canvas.path(points, true, 0.018D, colour.whiter(0.4F).times(bright));
        }
        int threads = 1 + level / 2;
        for (int thread = 0; thread < threads; thread++)
        {
            List<Vec3> points = new ArrayList<>(STREAM_POINTS);
            for (int i = 0; i < STREAM_POINTS; i++)
            {
                double share = (double) i / (STREAM_POINTS - 1);
                double bow = share * size * 0.55D * (0.6D + 0.4D * Math.sin(share * 5D + time * 0.12D + thread));
                double angle = share * 6D - time * 0.14D + (double) thread / threads * Mth.TWO_PI;
                points.add(hand.add(way.scale(share)).add(side.scale(Math.cos(angle) * bow)).add(up.scale(Math.sin(angle) * bow)));
            }
            canvas.taper(points, 0.02D, 0.07D, colour.times(strength * seen * 0.7F), halo.times(strength * seen * 0.15F));
        }
    }

    private void motes(GlowCanvas canvas, Vec3 middle, double size, int id, float time, float strength, float detail)
    {
        int count = Math.round((6 + 5 * level) * detail);
        for (int i = 0; i < count; i++)
        {
            Random chance = new Random(Arcs.mix(seed, id, i));
            float life = (time / (22F + 16F * chance.nextFloat()) + chance.nextFloat()) % 1F;
            double angle = chance.nextDouble() * Mth.TWO_PI + time * 0.05D * (0.5D + chance.nextDouble());
            double out = size * (0.8D + 0.5D * chance.nextDouble());
            Vec3 at = middle.add(Math.cos(angle) * out, size * (2.2D * life - 1.1D), Math.sin(angle) * out);
            canvas.spot(at, 0.05D + 0.012D * size, colour.whiter(0.4F).times(strength * 0.9F * Mth.sin(life * Mth.PI)));
        }
    }

    @Override
    List<Glow> glows()
    {
        List<Glow> glows = new ArrayList<>();
        if (isRunning())
            for (AbilityLink link : links)
            {
                Entity entity = world.getEntity(link.to());
                if (entity != null)
                    glows.add(new Glow(middle(entity, 1F), 5 + level));
            }
        return glows;
    }
}
