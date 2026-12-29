package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.abilities.AbilityRescue.Path;
import com.flansmodultimate.common.abilities.AbilityVictims;
import com.flansmodultimate.common.species.Species;
import com.flansmodultimate.common.types.AbilityType;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Ribbons of light reach out to allies, wrap around them and carry them over in an arc of light. */
final class RescueEffect extends AbilityEffect
{
    private static final int FULL_LEVEL = 5;
    private static final float REACH_TICKS = 4F;
    private static final int TRAIL_POINTS = 22;
    private static final int COIL_POINTS = 26;
    private static final int LANDING_TICKS = 18;
    private static final int SETTLE_TICKS = 3;

    private final int level;
    private final Vec3 origin;
    private final Vec3 hand;
    @Nullable
    private final LivingEntity caster;
    private final Light colour;
    private final Light halo;
    private final float power;
    private final Shapes.Ground ground;
    private final List<Passage> passages = new ArrayList<>();
    private int longest;

    private record Passage(LivingEntity ally, Path path)
    {}

    // One argument per field of the message
    @SuppressWarnings("java:S107")
    RescueEffect(ClientLevel world, int seed, AbilityType type, int level, Vec3 origin, Vec3 look, Vec3 hand, int[] targets, @Nullable LivingEntity caster, float power)
    {
        super(world, seed);
        this.level = level;
        this.origin = origin;
        this.hand = hand;
        this.caster = caster;
        this.power = power;
        colour = Light.of(type.getColour());
        halo = Light.of(type.getGlowColour());
        ground = new Shapes.Ground(world, origin.add(0D, 1D, 0D), origin.y);
        for (int i = 0; i < targets.length; i++)
            if (world.getEntity(targets[i]) instanceof LivingEntity ally)
            {
                Path path = Path.of(ally.position(), origin, look, i, targets.length);
                passages.add(new Passage(ally, path));
                longest = Math.max(longest, path.ticks());
            }
    }

    /** Those who are carried. */
    List<LivingEntity> allies()
    {
        return passages.stream().map(Passage::ally).toList();
    }

    @Override
    int duration()
    {
        return longest + LANDING_TICKS + 10;
    }

    @Override
    Vec3 centre()
    {
        return origin;
    }

    @Override
    void tick()
    {
        Entity player = Minecraft.getInstance().player;
        for (Passage passage : passages)
        {
            int ticks = passage.path.ticks();
            // The client moves its own player itself.
            if (passage.ally == player && age <= ticks + SETTLE_TICKS)
            {
                AbilityVictims.bring(passage.ally, passage.path.at(age));
                passage.ally.resetFallDistance();
            }
            else if (passage.ally == player && age == ticks + SETTLE_TICKS + 1)
                AbilityVictims.release(passage.ally);
            if (age == ticks)
                for (int i = 0; i < 4 + level; i++)
                {
                    double around = random.nextDouble() * Mth.TWO_PI;
                    Vec3 outwards = new Vec3(Math.cos(around), 0D, Math.sin(around));
                    AbilityGround.stir(world, passage.path.to().add(outwards.scale(0.4D)), outwards.scale(0.12D).add(0D, 0.05D, 0D), 1, true);
                }
        }
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        float flash = power * rise(time, 0F, 2F) * fade(time, longest * 0.7F, longest + 8F);
        canvas.spot(hand, 0.3D + 0.08D * level, halo.times(flash * 0.7F));
        canvas.spot(hand, 0.12D + 0.03D * level, colour.whiter(0.6F).times(flash));
        for (int i = 0; i < passages.size(); i++)
        {
            Passage passage = passages.get(i);
            ribbon(canvas, passage, i, time);
            trail(canvas, passage, time);
            coil(canvas, passage, time);
            landing(canvas, passage, time, detail);
        }
        if (level >= FULL_LEVEL)
            column(canvas, time, detail);
    }

    /** The point of the body a ribbon holds on to, on its way. */
    private static Vec3 held(Passage passage, float time)
    {
        return passage.path.at(time).add(0D, passage.ally.getBbHeight() * 0.55D, 0D);
    }

    /** From the hand to the ally, bent like something soft that is pulled tight. */
    private void ribbon(GlowCanvas canvas, Passage passage, int index, float time)
    {
        int ticks = passage.path.ticks();
        float strength = power * rise(time, 0F, 1F) * fade(time, ticks * 0.75F, ticks + 4F);
        if (strength < 0.01F)
            return;
        Vec3 way = held(passage, time).subtract(hand);
        Vec3 side = way.cross(new Vec3(0D, 1D, 0D));
        side = side.lengthSqr() < 1.0E-4D ? new Vec3(1D, 0D, 0D) : side.normalize();
        double reach = Math.min(1D, time / REACH_TICKS);
        double slack = 1D - 0.7D * Math.min(1D, time / ticks);
        for (int strand = 0; strand < 2 + level / 2; strand++)
        {
            List<Vec3> line = new ArrayList<>(TRAIL_POINTS);
            for (int i = 0; i < TRAIL_POINTS; i++)
            {
                double share = reach * i / (TRAIL_POINTS - 1D);
                double bow = Math.sin(share * Math.PI) * slack;
                double wave = Math.sin(share * 9D - time * 0.6D + strand * 2.1D + index);
                line.add(hand.add(way.scale(share)).add(side.scale(bow * wave * 0.45D)).add(0D, bow * (0.5D + 0.25D * Math.cos(share * 7D + strand * 1.7D - time * 0.4D)), 0D));
            }
            canvas.taper(line, 0.1D, 0.22D, halo.times(strength * 0.5F), halo.times(strength * 0.6F));
            canvas.taper(line, 0.02D, 0.045D, colour.whiter(0.6F).times(strength), colour.whiter(0.4F).times(strength));
        }
        canvas.spot(hand.add(way.scale(reach)), 0.35D, colour.times(strength * 0.8F));
    }

    /** The arc behind the ally. */
    private void trail(GlowCanvas canvas, Passage passage, float time)
    {
        int ticks = passage.path.ticks();
        float strength = power * rise(time, 2F, 5F) * fade(time, ticks, ticks + 10F);
        if (strength < 0.01F)
            return;
        double tall = passage.ally.getBbHeight();
        for (int band = 0; band < 3; band++)
        {
            List<Vec3> line = new ArrayList<>(TRAIL_POINTS);
            for (int i = 0; i < TRAIL_POINTS; i++)
                line.add(passage.path.at(Math.max(0D, time - (TRAIL_POINTS - 1D - i) * 0.55D)).add(0D, tall * (0.2D + 0.3D * band), 0D));
            canvas.taper(line, 0.03D, 0.4D, halo.times(0F), halo.times(strength * 0.4F));
            canvas.taper(line, 0.01D, 0.07D, colour.times(0F), colour.whiter(0.4F).times(strength * 0.7F));
        }
    }

    /** Light that winds around the ally and stays as a shell for a moment. */
    private void coil(GlowCanvas canvas, Passage passage, float time)
    {
        int ticks = passage.path.ticks();
        float strength = power * rise(time, 2F, 6F) * fade(time, ticks + 2F, ticks + 14F);
        if (strength < 0.01F)
            return;
        float partial = Mth.clamp(time - age, 0F, 1F);
        LivingEntity ally = passage.ally;
        if (AbilityPoses.isOwnView(ally))
        {
            Shapes.veil(canvas, ally, partial, time * 0.05F, colour.times(strength * 0.6F));
            return;
        }
        Vec3 feet = ally.getPosition(partial);
        double tall = ally.getBbHeight();
        double wide = ally.getBbWidth() * 0.95D;
        for (int strand = 0; strand < 2; strand++)
        {
            List<Vec3> line = new ArrayList<>(COIL_POINTS);
            for (int i = 0; i < COIL_POINTS; i++)
            {
                double share = (double) i / (COIL_POINTS - 1);
                double angle = share * 9D + time * 0.35D + strand * Math.PI;
                double out = wide * (0.75D + 0.3D * Math.sin(share * Math.PI));
                line.add(feet.add(Math.cos(angle) * out, share * tall * 1.05D, Math.sin(angle) * out));
            }
            canvas.path(line, false, 0.12D, halo.times(strength * 0.5F));
            canvas.path(line, false, 0.025D, colour.whiter(0.5F).times(strength));
        }
        if (!Species.isUnseen(ally))
            Afterimage.of(ally, partial).render(canvas, Vec3.ZERO, colour.whiter(0.3F).times(strength * 0.2F));
        canvas.spot(feet.add(0D, tall * 0.5D, 0D), tall * 0.8D, halo.times(strength * 0.35F));
    }

    private void landing(GlowCanvas canvas, Passage passage, float time, float detail)
    {
        float since = time - passage.path.ticks();
        float strength = power * rise(since, -1F, 1F) * fade(since, 1F, LANDING_TICKS);
        if (since < -1F || strength < 0.01F)
            return;
        Vec3 to = passage.path.to();
        for (int ring = 0; ring < 2 + level / 3; ring++)
        {
            float run = since - ring * 2.5F;
            if (run <= 0F)
                continue;
            double radius = (1D + 0.25D * level) * (1D - Math.exp(-run / 4D));
            canvas.path(Shapes.ring(to.add(0D, 0.08D, 0D), radius, 0D, 0D, Math.max(20, Math.round(36F * detail))), true, 0.18D, halo.times(strength * 0.6F));
            canvas.path(Shapes.ring(to.add(0D, 0.08D, 0D), radius, 0D, 0D, Math.max(20, Math.round(36F * detail))), true, 0.04D, colour.whiter(0.6F).times(strength));
        }
        for (int i = 0; i < Math.round((6F + 4F * level) * detail); i++)
        {
            Random chance = new Random(Arcs.mix(seed, i, passage.ally.getId()));
            double angle = chance.nextDouble() * Mth.TWO_PI;
            double out = 0.3D + 0.8D * chance.nextDouble();
            canvas.spot(to.add(Math.cos(angle) * out, Math.max(0F, since) * 0.07D * (0.4D + chance.nextDouble()), Math.sin(angle) * out), 0.045D, colour.whiter(0.5F).times(strength));
        }
    }

    /** At its height a pillar of light stands over the caster, under which all come together. */
    private void column(GlowCanvas canvas, float time, float detail)
    {
        float strength = power * rise(time, 0F, 5F) * fade(time, longest, longest + 20F);
        if (strength < 0.01F)
            return;
        Vec3 feet = caster == null || caster.isRemoved() ? origin : caster.getPosition(Mth.clamp(time - age, 0F, 1F));
        Vec3 top = feet.add(0D, 26D * rise(time, 0F, 7F), 0D);
        canvas.line(feet, top, 2.1D, 1.2D, halo.times(strength * 0.45F), halo.times(0F));
        canvas.line(feet, top, 0.7D, 0.4D, colour.whiter(0.5F).times(strength * 0.6F), colour.times(0F));
        for (int strand = 0; strand < 5; strand++)
        {
            List<Vec3> line = new ArrayList<>(COIL_POINTS);
            for (int i = 0; i < COIL_POINTS; i++)
            {
                double share = (double) i / (COIL_POINTS - 1);
                double angle = share * 7D + time * 0.2D + strand * Mth.TWO_PI / 5D;
                double out = 1.9D * (1D - 0.45D * share);
                line.add(feet.add(Math.cos(angle) * out, share * 13D * rise(time, 0F, 8F), Math.sin(angle) * out));
            }
            canvas.taper(line, 0.12D, 0.03D, colour.times(strength * 0.7F), colour.times(0F));
        }
        float reach = 9F * (1F - (float) Math.exp(-time / 8F));
        ground.wall(canvas, colour, reach, time, Math.max(24, Math.round(56F * detail)), strength * 0.8F, 1.2F);
        ground.wall(canvas, halo, 2.4F, time, Math.max(18, Math.round(30F * detail)), strength * 0.7F, 2.2F);
    }

    @Override
    List<Glow> glows()
    {
        List<Glow> glows = new ArrayList<>();
        int light = Math.round((6F + level) * fade(age, longest, duration()));
        glows.add(new Glow(origin.add(0D, 1D, 0D), light));
        for (Passage passage : passages)
            glows.add(new Glow(passage.ally.position().add(0D, 1D, 0D), light));
        return glows;
    }
}
