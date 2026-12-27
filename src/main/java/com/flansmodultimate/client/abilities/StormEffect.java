package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Corner;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.client.sound.SoundHelper;
import com.flansmodultimate.common.abilities.AbilityStorm;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.types.AbilityType;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * A storm that breaks loose: a twisted column of lightning shoots up from the caster and spreads into a web below glowing clouds, from
 * which bolts strike down at the targets, in the order and at the times the server strikes them, and here and there at the ground.
 */
final class StormEffect extends AbilityEffect
{
    private static final int STORM_TICKS = 66;
    private static final int DURATION = 90;
    private static final int COLUMN_STRANDS = 5;
    private static final int COLUMN_POINTS = 40;
    private static final double COLUMN_JAG = 0.7D;
    private static final int COLUMN_SEGMENTS = 14;
    private static final int COLUMN_RINGS = 8;
    private static final int ARMS = 13;
    private static final int CLOUD_RINGS = 6;
    private static final int CLOUD_SEGMENTS = 40;
    private static final double MAX_WEB = 42D;
    private static final int MAX_STRIKES = 14;
    private static final int MAX_GLOWS = 5;
    private static final float SHAKE_RANGE = 9F;

    /** One bolt from the web, with the tick it came down. */
    private record Strike(Vec3 from, Vec3 at, int start, long seed)
    {}

    private final AbilityType type;
    private final Arcs arcs;
    private final Light colour;
    private final Light halo;
    private final float power;
    private final Vec3 origin;
    private final double height;
    private final double web;
    private final int[] targets;
    private final List<Strike> strikes = new ArrayList<>();
    private int next;

    // One argument per thing that differs between storms
    @SuppressWarnings("java:S107")
    StormEffect(ClientLevel world, int seed, AbilityType type, int level, Vec3 origin, double height, int[] targets, float power)
    {
        super(world, seed);
        this.type = type;
        this.origin = origin;
        this.height = height;
        this.targets = targets;
        this.power = power;
        arcs = new Arcs(type);
        colour = Light.of(type.getColour());
        halo = Light.of(type.getGlowColour());
        web = Math.min(MAX_WEB, type.getRange(level));
    }

    @Override
    int duration()
    {
        return DURATION;
    }

    @Override
    Vec3 centre()
    {
        return origin;
    }

    private Vec3 top()
    {
        return origin.add(0D, height, 0D);
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        float flicker = Arcs.flicker(seed, time);
        column(canvas, time, power * fade(time, STORM_TICKS - 18F, STORM_TICKS + 4F) * flicker, detail);
        float spread = 1F - fade(time, AbilityStorm.RISE_TICKS * 0.5F, AbilityStorm.RISE_TICKS + 8F);
        float above = power * rise(time, AbilityStorm.RISE_TICKS * 0.5F, AbilityStorm.RISE_TICKS) * fade(time, STORM_TICKS - 8F, DURATION);
        web(canvas, time, spread, above * flicker, detail);
        clouds(canvas, time, spread, above, detail);
        surge(canvas, time, detail);
        for (Strike strike : strikes)
            strike(canvas, strike, time, detail);
    }

    private void column(GlowCanvas canvas, float time, float strength, float detail)
    {
        if (strength < 0.01F)
            return;
        float risen = 1F - fade(time, 0F, AbilityStorm.RISE_TICKS * 0.7F);
        double reached = height * risen;
        Vec3 from = origin.add(0D, 0.4D, 0D);
        // Whoever stands in it would see nothing but white, so for them it opens up into a cage around them.
        float outside = Mth.clamp((float) canvas.getCameraPosition().distanceTo(origin.add(0D, 1D, 0D)) / 3.5F, 0F, 1F);
        double open = 3.2D * (1F - outside);
        for (int strand = 0; strand < COLUMN_STRANDS; strand++)
        {
            List<Vec3> points = new ArrayList<>(COLUMN_POINTS + 1);
            List<Vec3> shape = Arcs.writhe(Arcs.mix(seed, strand, 41L), time, 2F, Vec3.ZERO, new Vec3(0D, 1D, 0D), 5, 0.14D);
            Random jag = new Random(Arcs.mix(seed, strand, 700L + (long) (time / 2F)));
            for (int i = 0; i <= COLUMN_POINTS; i++)
            {
                double share = (double) i / COLUMN_POINTS;
                double angle = (double) strand / COLUMN_STRANDS * Mth.TWO_PI + share * 7D + time * 0.35D;
                double out = strand == 0 ? 0D : 0.25D + 0.9D * share + open * (1D - share);
                Vec3 bend = shape.get(Math.min(shape.size() - 1, i * shape.size() / COLUMN_POINTS));
                double x = bend.x * 3D + (jag.nextDouble() - 0.5D) * COLUMN_JAG;
                double z = bend.z * 3D + (jag.nextDouble() - 0.5D) * COLUMN_JAG;
                points.add(from.add(Math.cos(angle) * out + x, reached * share, Math.sin(angle) * out + z));
            }
            if (strand > 0 || outside > 0.8F)
                arcs.bolt(canvas, points, strand == 0 ? 0.32D : 0.12D, strength, 1F, detail);
            arcs.branches(canvas, Arcs.mix(seed, strand, 42L), time, points, 3, 4D, 0.12D, strength * 0.8F, detail);
        }
        // Glowing air that turns around it.
        Corner[] lower = null;
        for (int ring = 0; ring <= COLUMN_RINGS; ring++)
        {
            float share = (float) ring / COLUMN_RINGS;
            double out = 0.9D + 2.6D * share * share + open;
            Light light = halo.whiter(0.1F).times(strength * 0.5F * Mth.sin((0.12F + 0.88F * share) * Mth.PI * 0.5F));
            Corner[] upper = new Corner[COLUMN_SEGMENTS + 1];
            for (int i = 0; i <= COLUMN_SEGMENTS; i++)
            {
                float around = (float) i / COLUMN_SEGMENTS;
                double angle = around * Mth.TWO_PI;
                upper[i] = new Corner(from.add(Math.cos(angle) * out, reached * share, Math.sin(angle) * out), around * 2F + time * 0.05F + share, share * 3F - time * 0.08F, light);
            }
            if (lower != null)
                for (int i = 0; i < COLUMN_SEGMENTS; i++)
                    canvas.wisps(lower[i], lower[i + 1], upper[i + 1], upper[i]);
            lower = upper;
        }
        arcs.shine(canvas, from.add(0D, reached, 0D), 2.4D, strength);
        arcs.shine(canvas, origin.add(0D, 1D, 0D), 2D, strength * Math.max(0.08F, outside));
    }

    /** Arms of lightning that run outwards from the head of the column. */
    private void web(GlowCanvas canvas, float time, float spread, float strength, float detail)
    {
        if (strength < 0.01F)
            return;
        Vec3 middle = top();
        int arms = Math.max(6, Math.round(ARMS * detail));
        for (int arm = 0; arm < arms; arm++)
        {
            Random chance = new Random(Arcs.mix(seed, arm, 51L));
            double angle = (arm + 0.7D * chance.nextDouble()) / arms * Mth.TWO_PI + time * 0.006D;
            double reach = web * spread * (0.6D + 0.4D * chance.nextDouble());
            Vec3 end = middle.add(Math.cos(angle) * reach, (chance.nextDouble() - 0.6D) * Math.min(3D, height * 0.12D), Math.sin(angle) * reach);
            // Each arm goes dark now and then while others flare up.
            float own = 0.35F + 0.65F * new Random(Arcs.mix(seed, arm, 500L + (long) (time / 3F))).nextFloat();
            List<Vec3> bolt = Arcs.writhe(Arcs.mix(seed, arm, 52L), time, 3F, middle, end, 5, 0.11D);
            arcs.bolt(canvas, bolt, 0.16D, strength * own, 0.15F, detail);
            arcs.branches(canvas, Arcs.mix(seed, arm, 53L), time, bolt, 3, reach * 0.35D, 0.13D, strength * own * 0.8F, detail);
        }
        arcs.shine(canvas, middle, 4D, strength * 0.8F);
    }

    /** Clouds that turn above the web and light up from within. */
    private void clouds(GlowCanvas canvas, float time, float spread, float strength, float detail)
    {
        if (strength < 0.01F)
            return;
        int segments = Math.max(20, Math.round(CLOUD_SEGMENTS * detail));
        for (int layer = 0; layer < 2; layer++)
        {
            double turn = time * (layer == 0 ? 0.02D : -0.013D);
            Corner[] inner = null;
            for (int ring = 0; ring <= CLOUD_RINGS; ring++)
            {
                float share = (float) ring / CLOUD_RINGS;
                double out = web * 1.1D * spread * share;
                Corner[] outer = new Corner[segments + 1];
                for (int i = 0; i <= segments; i++)
                {
                    float around = (float) (i % segments) / segments;
                    double angle = around * Mth.TWO_PI + turn;
                    float glare = 0.35F + 0.65F * Mth.square(Mth.sin(around * Mth.TWO_PI * 3F + time * 0.31F + ring) * Mth.sin(time * 0.17F + ring * 2F + layer));
                    Light light = (layer == 0 ? halo : colour).times(strength * glare * 0.75F * (1F - share * share));
                    double high = height + 0.4D + layer * Math.min(2D, height * 0.08D) - share * share * Math.min(2D, height * 0.08D);
                    float x = (float) (Math.cos(angle) * out / 14D);
                    float z = (float) (Math.sin(angle) * out / 14D);
                    outer[i] = new Corner(origin.add(Math.cos(angle) * out, high, Math.sin(angle) * out), x + time * 0.004F, z + layer * 0.5F, light);
                }
                if (inner != null)
                    for (int i = 0; i < segments; i++)
                        canvas.wisps(inner[i], inner[i + 1], outer[i + 1], outer[i]);
                inner = outer;
            }
        }
    }

    /** Lightning that shoots out over the ground from the caster as the column breaks loose, and keeps jumping there. */
    private void surge(GlowCanvas canvas, float time, float detail)
    {
        float strength = power * fade(time, 0F, STORM_TICKS + 6F);
        double out = 9D * (1D - Math.exp(-time / 4D));
        int count = Math.round(12F * detail);
        for (int i = 0; i < count; i++)
        {
            Random chance = new Random(Arcs.mix(seed, i, 600L + (long) Math.floor(time / 2F + i * 0.3F)));
            double angle = (i + chance.nextDouble()) / count * Mth.TWO_PI;
            double from = out * 0.35D * chance.nextDouble();
            double to = from + out * (0.3D + 0.35D * chance.nextDouble());
            Vec3 start = onGround(origin.x + Math.cos(angle) * from, origin.z + Math.sin(angle) * from);
            Vec3 end = onGround(origin.x + Math.cos(angle + 0.2D) * to, origin.z + Math.sin(angle + 0.2D) * to);
            if (start != null && end != null && Math.abs(start.y - end.y) < 2D)
                arcs.bolt(canvas, GlowCanvas.bolt(chance, start, end, 4, 0.14D), 0.07D, strength, 0.1F, detail);
        }
        ring(canvas, origin, 16D * (1D - Math.exp(-time / 6D)), power * fade(time, 0F, 16F), 0.8D);
    }

    private Vec3 onGround(double x, double z)
    {
        double ground = AbilityGround.height(world, x, origin.y, z, 4, 8);
        return Double.isNaN(ground) ? null : new Vec3(x, ground + 0.08D, z);
    }

    private void ring(GlowCanvas canvas, Vec3 middle, double radius, float strength, double width)
    {
        if (strength < 0.01F)
            return;
        List<Vec3> points = new ArrayList<>();
        for (int i = 0; i < 40; i++)
        {
            double angle = i / 40D * Mth.TWO_PI;
            points.add(middle.add(Math.cos(angle) * radius, 0.15D, Math.sin(angle) * radius));
        }
        canvas.path(points, true, width, halo.times(strength * 0.7F));
        canvas.path(points, true, width * 0.3D, colour.whiter(0.5F).times(strength));
    }

    private void strike(GlowCanvas canvas, Strike strike, float time, float detail)
    {
        float run = time - strike.start;
        // A flash, a moment of darkness, and a second flash that dies away.
        float strength = power * (run < 2F ? 1F : run < 3F ? 0.25F : fade(run, 3F, 13F));
        if (run < 0F || strength < 0.01F)
            return;
        long shape = Arcs.mix(strike.seed, (long) (run / 3F), 61L);
        List<Vec3> bolt = GlowCanvas.bolt(new Random(shape), strike.from, strike.at, detail > 0.6F ? 6 : 5, 0.1D);
        arcs.bolt(canvas, bolt, 0.3D, strength, 1F, detail);
        arcs.branches(canvas, shape, run, bolt, 6, strike.from.distanceTo(strike.at) * 0.3D, 0.2D, strength * 0.8F, detail);
        float near = Mth.clamp((float) canvas.getCameraPosition().distanceTo(strike.at) / 4F, 0.1F, 1F);
        arcs.shine(canvas, strike.at.add(0D, 0.3D, 0D), 2.6D + run * 0.15D, strength * near);
        arcs.burst(canvas, strike.seed, time, strike.at.add(0D, 0.2D, 0D), Math.round(7F * detail), 2.8D, strength, detail);
        ring(canvas, strike.at, 4.5D * (1D - Math.exp(-run / 3D)), power * fade(run, 0F, 9F), 0.35D);
    }

    @Override
    void tick()
    {
        int count = AbilityStorm.strikeCount(targets.length);
        while (next < count && AbilityStorm.strikeTick(next, targets.length) <= age)
        {
            Entity target = world.getEntity(targets[next % targets.length]);
            if (target != null && target.isAlive())
                strikeAt(target);
            next++;
        }
        if (age >= AbilityStorm.RISE_TICKS && age < STORM_TICKS && age % 3 == 0)
            strikeAnywhere();
        strikes.removeIf(strike -> age - strike.start > 13);
        if (age == 1)
            for (int i = 0; i < 26; i++)
            {
                double angle = i / 26D * Mth.TWO_PI;
                Vec3 outwards = new Vec3(Math.cos(angle), 0D, Math.sin(angle));
                AbilityGround.stir(world, origin.add(outwards.scale(1.5D)), outwards.scale(0.45D).add(0D, 0.3D, 0D), 5, true);
            }
        if (age > 6 && age < STORM_TICKS && age % 5 == 0)
            flashSky();
    }

    private void strikeAt(Entity target)
    {
        AABB box = target.getBoundingBox();
        Vec3 at = target instanceof LivingEntity ? target.position() : new Vec3(target.getX(), box.maxY, target.getZ());
        strike(at, Math.max(box.maxY + 6D, top().y));
        if (target instanceof Driveable driveable && next < targets.length)
            AbilityEffects.add(world, new DischargeEffect(world, seed + next, type, driveable, power));
    }

    /** A bolt into the ground, away from anyone, so that nobody believes to be hit. */
    private void strikeAnywhere()
    {
        double angle = random.nextDouble() * Mth.TWO_PI;
        double out = 5D + Math.sqrt(random.nextDouble()) * (web - 5D);
        double x = origin.x + Math.cos(angle) * out;
        double z = origin.z + Math.sin(angle) * out;
        double ground = AbilityGround.height(world, x, origin.y, z, (int) Mth.clamp(height, 1D, 16D), 12);
        if (Double.isNaN(ground))
            return;
        Vec3 at = new Vec3(x, ground, z);
        if (world.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(at, 6D, 6D, 6D)).isEmpty())
            strike(at, top().y);
    }

    private void strike(Vec3 at, double from)
    {
        if (strikes.size() >= MAX_STRIKES)
            strikes.remove(0);
        Vec3 start = new Vec3(at.x + (random.nextDouble() - 0.5D) * 7D, from, at.z + (random.nextDouble() - 0.5D) * 7D);
        strikes.add(new Strike(start, at, age, random.nextLong()));
        SoundHelper.playSound(type.getStrikeSound(random.nextInt(8)), at, type.getSoundRange() * 1.5F, true, false, false, UUID.randomUUID(), null);
        AbilityEffects.shake(at, SHAKE_RANGE, 1F);
        for (int i = 0; i < 4; i++)
            AbilityGround.stir(world, at, new Vec3((random.nextDouble() - 0.5D) * 0.5D, 0.35D, (random.nextDouble() - 0.5D) * 0.5D), 6, true);
        flashSky();
    }

    private void flashSky()
    {
        if (!AbilityEffects.isReduced())
            world.setSkyFlashTime(2);
    }

    @Override
    List<Glow> glows()
    {
        List<Glow> glows = new ArrayList<>();
        if (age < STORM_TICKS)
            glows.add(new Glow(origin.add(0D, 1.5D, 0D), 15));
        for (int i = strikes.size() - 1; i >= 0 && glows.size() < MAX_GLOWS; i--)
            glows.add(new Glow(strikes.get(i).at.add(0D, 0.5D, 0D), Math.round(15F * fade(age, strikes.get(i).start + 2F, strikes.get(i).start + 13F))));
        return glows;
    }
}
