package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.particle.ParticleHelper;
import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.types.AbilityType;
import com.mojang.blaze3d.systems.RenderSystem;
import org.joml.Matrix4f;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Random;

/**
 * Rage that burns out of a body: a blast at the start, then flames in the beat of a heart, embers and at high levels lightning, with the
 * figure of the caster glowing through. Nothing but dull smoke is left while they are weak after it.
 */
final class RageEffect extends SelfEffect
{
    private static final int BLAST_TICKS = 14;
    /** Ticks the flames take to go out. */
    private static final float OUT_TICKS = 12F;
    private static final int FLAMES = 18;
    private static final float BEAT_TICKS = 15F;
    private static final int LIGHTNING_FROM = 3;
    /** Pieces the ring of flames around the own view is made of. */
    private static final int VIEW_FLAMES = 32;
    /** Where the flames of the own view start, beyond the corners of the picture. */
    private static final double VIEW_OUTER = Math.sqrt(2D);

    private final Arcs arcs;
    private final Vec3 from;
    private final Shapes.Ground ground;

    RageEffect(ClientLevel world, int seed, AbilityType type, int level, LivingEntity caster, float power)
    {
        super(world, seed, type, level, caster, Math.max((int) OUT_TICKS, type.getWeakTicks(level)), power);
        arcs = new Arcs(type);
        from = caster.position();
        ground = new Shapes.Ground(world, from.add(0D, 1D, 0D), from.y);
    }

    @Override
    void tick()
    {
        super.tick();
        if (caster.isRemoved() || !caster.isAlive())
            return;
        boolean ownView = AbilityPoses.isOwnView(caster);
        if (age <= 3)
            for (int i = 0; i < 6 + level * 3; i++)
            {
                double around = random.nextDouble() * Mth.TWO_PI;
                Vec3 outwards = new Vec3(Math.cos(around), 0D, Math.sin(around));
                AbilityGround.stir(world, from.add(outwards.scale(age * 0.8D + (ownView ? 2.5D : 0D))), outwards.scale(0.15D + 0.03D * level).add(0D, 0.15D, 0D), 2 + level / 2, i % 2 == 0);
            }
        if (ownView)
            return;
        // Whoever is spent only smokes.
        if (!isRunning() && age % 5 == 0)
            ParticleHelper.spawnSubParticle(ParticleTypes.SMOKE, caster.getX() + (random.nextDouble() - 0.5D) * 0.5D, caster.getY() + caster.getBbHeight() * (0.6D + 0.4D * random.nextDouble()),
                caster.getZ() + (random.nextDouble() - 0.5D) * 0.5D, 0D, 0.02D, 0D);
        else if (isRunning() && caster.onGround() && age % 4 == 0)
            AbilityGround.stir(world, caster.position(), new Vec3(0D, 0.1D, 0D), level / 2, false);
    }

    /** A heart that beats twice and rests, from 0 to 1. */
    private static float heart(float time)
    {
        float share = time % BEAT_TICKS / BEAT_TICKS;
        return Math.max(fade(share, 0F, 0.22F), 0.7F * (share < 0.25F ? 0F : fade(share, 0.25F, 0.6F)));
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        blast(canvas, time, detail);
        float strength = strength(time, OUT_TICKS);
        if (strength < 0.01F)
            return;
        float partial = partial(time);
        float beat = heart(time);
        if (AbilityPoses.isOwnView(caster))
        {
            float glow = strength * (0.75F + 0.05F * level) * (0.6F + 0.4F * beat);
            view(canvas, time, partial, glow);
            view(canvas, 40F - time * 0.7F, partial, glow);
            if (level >= 4)
                view(canvas, 90F + time * 1.3F, partial, glow);
            return;
        }
        Vec3 foot = caster.getPosition(partial);
        double tall = caster.getBbHeight();
        flames(canvas, foot, tall, time, strength * (0.7F + 0.3F * beat), 0, detail);
        if (level >= 2)
            flames(canvas, foot, tall, -time * 0.8F, strength * 0.7F, 1, detail);
        canvas.spot(foot.add(0D, tall * 0.55D, 0D), tall * (0.75D + 0.1D * beat), halo.times(strength * (0.35F + 0.25F * beat)));
        eyes(canvas, partial, strength);
        embers(canvas, foot, tall, time, strength, detail);
        if (level >= LIGHTNING_FROM)
            arcs.crawl(canvas, seed, time, caster, level - 1, strength * (0.35F + 0.4F * beat), detail);
        if (level >= 4 && caster.onGround())
        {
            Shapes.Ground below = new Shapes.Ground(world, foot.add(0D, 1D, 0D), foot.y);
            float share = time % BEAT_TICKS / BEAT_TICKS;
            below.wall(canvas, colour, 0.6F + share * (1.2F + 0.5F * level), time, Math.max(20, Math.round(34F * detail)), strength * 0.7F * (1F - share), 0.5F);
        }
    }

    /** The moment it breaks out. */
    private void blast(GlowCanvas canvas, float time, float detail)
    {
        float strength = power * fade(time, 0F, BLAST_TICKS);
        if (strength < 0.01F)
            return;
        float radius = (2.5F + 0.9F * level) * (1F - (float) Math.exp(-time / 3.5F));
        ground.wall(canvas, colour, radius, time, Math.max(20, Math.round(44F * detail)), strength, 0.9F + 0.3F * level);
        if (level >= 3)
            Shapes.dome(canvas, from.add(0D, 0.9D, 0D), colour, radius, time, Math.max(14, Math.round(26F * detail)), strength * 0.6F);
        if (!AbilityPoses.isOwnView(caster))
        {
            canvas.spot(from.add(0D, 1D, 0D), 1.5D + 0.35D * level, colour.times(strength * 0.7F));
            canvas.spot(from.add(0D, 1D, 0D), 0.7D + 0.15D * level, colour.whiter(0.6F).times(strength));
        }
    }

    /** A coat of flames around the body that leans back when it runs. */
    private void flames(GlowCanvas canvas, Vec3 foot, double tall, float time, float strength, int coat, float detail)
    {
        double wide = caster.getBbWidth() * (0.8D + 0.35D * coat);
        double height = tall * (1.05D + 0.09D * level + 0.2D * coat);
        Vec3 run = new Vec3(caster.getX() - caster.xOld, 0D, caster.getZ() - caster.zOld).scale(-2.2D);
        int tongues = Math.max(8, Math.round(FLAMES * detail));
        Light low = halo.times(strength * 0.55F);
        Light middle = colour.times(strength * 0.6F);
        Light dark = colour.times(0F);
        for (int i = 0; i < tongues; i++)
        {
            double angle = (double) i / tongues * Mth.TWO_PI;
            double next = (double) (i + 1) / tongues * Mth.TWO_PI;
            float u = (float) i / tongues * 2F + coat * 0.4F;
            float v = -Math.abs(time) * 0.09F;
            float to = u + 2F / tongues;
            Vec3 first = new Vec3(Math.cos(angle), 0D, Math.sin(angle)).scale(wide);
            Vec3 second = new Vec3(Math.cos(next), 0D, Math.sin(next)).scale(wide);
            double lick = height * (0.85D + 0.25D * Mth.sin(time * 0.7F + i * 2.3F));
            double other = height * (0.85D + 0.25D * Mth.sin(time * 0.7F + (i + 1) % tongues * 2.3F));
            Vec3 halfLean = run.scale(0.4D);
            GlowCanvas.Corner upLeft = new GlowCanvas.Corner(foot.add(first.scale(1.15D)).add(halfLean).add(0D, tall * 0.5D, 0D), u, v + 0.5F, middle);
            GlowCanvas.Corner upRight = new GlowCanvas.Corner(foot.add(second.scale(1.15D)).add(halfLean).add(0D, tall * 0.5D, 0D), to, v + 0.5F, middle);
            canvas.wisps(new GlowCanvas.Corner(foot.add(first), u, v, low), new GlowCanvas.Corner(foot.add(second), to, v, low), upRight, upLeft);
            canvas.wisps(upLeft, upRight, new GlowCanvas.Corner(foot.add(second.scale(0.55D)).add(run).add(0D, other, 0D), to, v + 1.2F, dark),
                new GlowCanvas.Corner(foot.add(first.scale(0.55D)).add(run).add(0D, lick, 0D), u, v + 1.2F, dark));
        }
    }

    /** In the own view flames lick in from the edges, in the beat of the heart. */
    private void view(GlowCanvas canvas, float time, float partial, float strength)
    {
        Vec3 view = caster.getViewVector(partial);
        // The direction to the side follows from the turn alone, so that it also holds for a look straight up or down.
        double turn = Math.toRadians(caster.getViewYRot(partial));
        Vec3 right = new Vec3(-Math.cos(turn), 0D, -Math.sin(turn));
        Vec3 up = right.cross(view);
        Vec3 middle = caster.getEyePosition(partial).add(view);
        // Half the size of the picture one block away, so that the flames stand at its edge with every field of view and window.
        Matrix4f projection = RenderSystem.getProjectionMatrix();
        right = right.scale(1D / Math.max(0.1D, Math.abs(projection.m00())));
        up = up.scale(1D / Math.max(0.1D, Math.abs(projection.m11())));
        Light edge = colour.times(strength);
        Light dark = colour.times(0F);
        for (int i = 0; i < VIEW_FLAMES; i++)
        {
            double angle = (double) i / VIEW_FLAMES * Mth.TWO_PI;
            double next = (double) (i + 1) / VIEW_FLAMES * Mth.TWO_PI;
            float u = (float) i / VIEW_FLAMES * 4F;
            float to = (float) (i + 1) / VIEW_FLAMES * 4F;
            float v = -time * 0.05F;
            canvas.wisps(new GlowCanvas.Corner(rim(middle, right, up, angle, VIEW_OUTER), u, v, edge), new GlowCanvas.Corner(rim(middle, right, up, next, VIEW_OUTER), to, v, edge),
                new GlowCanvas.Corner(rim(middle, right, up, next, lick(time, (i + 1) % VIEW_FLAMES)), to, v + 0.8F, dark), new GlowCanvas.Corner(rim(middle, right, up, angle, lick(time, i)), u, v + 0.8F, dark));
        }
    }

    /** How far from the middle of the view, as a share of its size, a flame ends. */
    private static double lick(float time, int flame)
    {
        return 0.68D + 0.1D * Mth.sin(time * 0.5F + flame * 2.3F);
    }

    /** A point around the middle of the view; the directions are half as long as the picture is wide and high. */
    private static Vec3 rim(Vec3 middle, Vec3 right, Vec3 up, double angle, double share)
    {
        return middle.add(right.scale(Math.cos(angle) * share)).add(up.scale(Math.sin(angle) * share));
    }

    /** Two points of light where the eyes are. */
    private void eyes(GlowCanvas canvas, float partial, float strength)
    {
        Vec3 view = caster.getViewVector(partial);
        Vec3 side = view.cross(new Vec3(0D, 1D, 0D));
        if (side.lengthSqr() < 1.0E-4D)
            return;
        Vec3 face = caster.getEyePosition(partial).add(view.scale(0.27D));
        for (int eye = -1; eye <= 1; eye += 2)
        {
            Vec3 at = face.add(side.normalize().scale(0.115D * eye));
            canvas.spot(at, 0.13D, colour.times(strength * 0.8F));
            canvas.spot(at, 0.05D, colour.whiter(0.6F).times(strength));
        }
    }

    private void embers(GlowCanvas canvas, Vec3 foot, double tall, float time, float strength, float detail)
    {
        for (int i = 0; i < Math.round((8F + 7F * level) * detail); i++)
        {
            Random chance = new Random(Arcs.mix(seed, i, 41L));
            float life = (time / (14F + 14F * chance.nextFloat()) + chance.nextFloat()) % 1F;
            double around = chance.nextDouble() * Mth.TWO_PI + life * 2.2D;
            double out = 0.35D + chance.nextDouble() * 0.5D + life * 0.35D;
            canvas.spot(foot.add(Math.cos(around) * out, life * tall * (1.1D + 0.15D * level), Math.sin(around) * out), 0.03D + 0.03D * chance.nextDouble(),
                colour.whiter(0.35F).times(strength * Mth.sin(life * Mth.PI)));
        }
    }

    @Override
    List<Glow> glows()
    {
        return List.of(new Glow(caster.position().add(0D, 1D, 0D), isRunning() ? 6 + level : 0));
    }
}
