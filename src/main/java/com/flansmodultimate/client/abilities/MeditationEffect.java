package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Corner;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.types.AbilityType;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * A mind that reaches over the battlefield: a great sign of light opens on the ground below the caster, ribbons run from there to every
 * ally, and a quiet light stays with them. Enemies stand under rings that sink down on them.
 */
final class MeditationEffect extends SelfEffect
{
    /** Points along one side of a petal of the lotus. */
    private static final int PETAL_POINTS = 10;
    private static final int FADE_TICKS = 20;
    /** Ticks the sign on the ground can be seen for. */
    private static final float SIGN_TICKS = 70F;
    private static final float RIBBON_SPEED = 1.1F;
    private static final int RIBBON_POINTS = 26;
    private static final int RING_POINTS = 56;
    private static final int AURA_SEGMENTS = 16;
    /** What weighs enemies down has a colour of its own. */
    private static final Light BURDEN = new Light(0.42F, 0.3F, 0.85F);

    private final Vec3 from;
    private final Shapes.Ground ground;
    private final int[] allies;
    private final int[] enemies;
    private final float reach;

    /** @param targets the allies, then the caster, then the enemies */
    MeditationEffect(ClientLevel world, int seed, AbilityType type, int level, LivingEntity caster, int[] targets, float power)
    {
        super(world, seed, type, level, caster, FADE_TICKS, power);
        from = caster.position();
        ground = new Shapes.Ground(world, from.add(0D, 1D, 0D), from.y);
        int own = 0;
        while (own < targets.length && targets[own] != caster.getId())
            own++;
        allies = Arrays.copyOfRange(targets, 0, own);
        enemies = own >= targets.length ? new int[0] : Arrays.copyOfRange(targets, own + 1, targets.length);
        reach = 1.6F + 0.75F * level;
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        sign(canvas, time, detail);
        float strength = strength(time, FADE_TICKS);
        if (strength < 0.01F)
            return;
        aura(canvas, caster, time, strength, 0);
        for (int i = 0; i < allies.length; i++)
            if (world.getEntity(allies[i]) instanceof LivingEntity ally && ally.isAlive())
            {
                float arrival = (float) ally.position().distanceTo(from) / RIBBON_SPEED;
                ribbon(canvas, ally, i, time, arrival);
                aura(canvas, ally, time, strength * rise(time, arrival, arrival + 6F), i + 1);
            }
        for (int enemy : enemies)
            if (world.getEntity(enemy) instanceof LivingEntity victim && victim.isAlive())
                burden(canvas, victim, time, strength * rise(time, 6F, 16F));
    }

    /** The sign on the ground: rings that turn against each other, rays between them, and waves that leave it. */
    private void sign(GlowCanvas canvas, float time, float detail)
    {
        float strength = power * rise(time, 0F, 8F) * fade(time, SIGN_TICKS * 0.55F, SIGN_TICKS);
        if (strength < 0.01F)
            return;
        float open = 1F - fade(time, 0F, 14F);
        int rings = 2 + level / 2;
        for (int ring = 0; ring < rings; ring++)
        {
            double out = reach * open * (1D - 0.24D * ring);
            List<Vec3> line = onGround(out, 0D, RING_POINTS, 0D);
            canvas.path(line, line.size() == RING_POINTS, 0.13D, halo.times(strength * 0.45F));
            canvas.path(line, line.size() == RING_POINTS, 0.03D, colour.whiter(0.4F).times(strength));
        }
        rays(canvas, time, open, strength);
        lotus(canvas, time, open, strength);
        for (int wave = 0; wave < 1 + level / 2; wave++)
        {
            float life = (time - wave * 13F) / 40F;
            if (life > 0F && life < 1F)
                ground.wall(canvas, colour, reach + life * type.getAllyRange(level) * 0.9F, time, Math.max(24, Math.round(56F * detail)), strength * (1F - life) * 0.8F, 0.5F + 0.15F * level);
        }
        if (level >= 3)
            Shapes.dome(canvas, from.add(0D, 0.6D, 0D), colour, reach * open, time * 0.4F, Math.max(16, Math.round(30F * detail)), strength * 0.35F);
        if (level >= 4 && !AbilityPoses.isOwnView(caster))
            pillar(canvas, time, strength);
    }

    /** Lines between the rings, every other one short, which turn against each other. */
    private void rays(GlowCanvas canvas, float time, float open, float strength)
    {
        int rays = 6 + 2 * level;
        double turn = time * 0.012D;
        for (int i = 0; i < rays; i++)
        {
            double angle = (double) i / rays * Mth.TWO_PI + (i % 2 == 0 ? turn : -turn);
            double inner = reach * open * (i % 2 == 0 ? 0.3D : 0.76D);
            Vec3 start = ground.at(Math.cos(angle) * inner, Math.sin(angle) * inner);
            Vec3 end = ground.at(Math.cos(angle) * reach * open, Math.sin(angle) * reach * open);
            if (start != null && end != null)
                canvas.line(start, end, 0.03D, 0.07D, colour.times(strength * 0.25F), colour.whiter(0.3F).times(strength * 0.8F));
        }
    }

    /** A lotus whose petals open within the rings. */
    private void lotus(GlowCanvas canvas, float time, float open, float strength)
    {
        int petals = 5 + level;
        double turn = -time * 0.02D;
        double tip = reach * open * 0.76D;
        for (int i = 0; i < petals; i++)
        {
            double angle = (double) i / petals * Mth.TWO_PI + turn;
            edge(canvas, angle, tip, Mth.PI / petals * 1.25D, strength);
            edge(canvas, angle, tip, -Mth.PI / petals * 1.25D, strength);
        }
    }

    /** One of the two sides of a petal, from the middle to its tip. */
    private void edge(GlowCanvas canvas, double angle, double tip, double bulge, float strength)
    {
        List<Vec3> line = new ArrayList<>(PETAL_POINTS);
        for (int i = 0; i < PETAL_POINTS; i++)
        {
            double share = 0.12D + 0.88D * i / (PETAL_POINTS - 1);
            double at = angle + bulge * Math.sin(share * Math.PI);
            Vec3 point = ground.at(Math.cos(at) * tip * share, Math.sin(at) * tip * share);
            if (point == null)
                return;
            line.add(point);
        }
        canvas.taper(line, 0.02D, 0.05D, colour.times(strength * 0.2F), colour.whiter(0.2F).times(strength * 0.6F));
    }

    /** Light that falls on the caster from above. */
    private void pillar(GlowCanvas canvas, float time, float strength)
    {
        Vec3 top = from.add(0D, 9D + 2D * level, 0D);
        float soft = strength * (0.5F + 0.08F * Mth.sin(time * 0.3F));
        canvas.line(from, top, 1.5D, 0.7D, halo.times(soft * 0.5F), halo.times(0F));
        canvas.line(from, top, 0.5D, 0.2D, colour.whiter(0.4F).times(soft * 0.6F), colour.times(0F));
    }

    private List<Vec3> onGround(double out, double turn, int points, double above)
    {
        List<Vec3> line = new ArrayList<>(points);
        for (int i = 0; i < points; i++)
        {
            double angle = (double) i / points * Mth.TWO_PI + turn;
            Vec3 at = ground.at(Math.cos(angle) * out, Math.sin(angle) * out);
            if (at != null)
                line.add(at.add(0D, above, 0D));
        }
        return line;
    }

    /** A ribbon of light that finds its way to an ally in a high bow. */
    private void ribbon(GlowCanvas canvas, LivingEntity ally, int index, float time, float arrival)
    {
        float strength = power * fade(time, arrival + 4F, arrival + 16F);
        if (strength < 0.01F)
            return;
        Vec3 start = from.add(0D, caster.getBbHeight() * 0.6D, 0D);
        Vec3 end = ally.getPosition(partial(time)).add(0D, ally.getBbHeight() * 0.6D, 0D);
        Vec3 way = end.subtract(start);
        Vec3 side = way.cross(new Vec3(0D, 1D, 0D));
        side = side.lengthSqr() < 1.0E-4D ? new Vec3(1D, 0D, 0D) : side.normalize();
        double run = Mth.clamp(time / Math.max(1F, arrival), 0F, 1F);
        double tail = Math.max(0D, run - 0.6D);
        List<Vec3> line = new ArrayList<>(RIBBON_POINTS);
        for (int i = 0; i < RIBBON_POINTS; i++)
        {
            double share = Mth.lerp((double) i / (RIBBON_POINTS - 1), tail, run);
            double bow = Math.sin(share * Math.PI);
            line.add(start.add(way.scale(share)).add(0D, bow * way.length() * 0.16D, 0D).add(side.scale(bow * 0.5D * Math.sin(share * 7D + index * 2.1D))));
        }
        canvas.taper(line, 0.05D, 0.3D, halo.times(0F), halo.times(strength * 0.7F));
        canvas.taper(line, 0.01D, 0.07D, colour.times(0F), colour.whiter(0.5F).times(strength));
        canvas.spot(line.get(line.size() - 1), 0.4D, colour.times(strength));
        canvas.spot(line.get(line.size() - 1), 0.16D, Light.WHITE.times(strength));
    }

    /** The light that stays with whoever is strengthened. */
    private void aura(GlowCanvas canvas, LivingEntity ally, float time, float strength, int own)
    {
        if (strength < 0.01F || AbilityPoses.isOwnView(ally))
            return;
        Vec3 foot = ally.getPosition(partial(time));
        double tall = ally.getBbHeight();
        float breath = 0.75F + 0.25F * Mth.sin(time * 0.12F + own);
        canvas.spot(foot.add(0D, tall * 0.55D, 0D), tall * 0.75D, halo.times(strength * 0.22F * breath));
        double wide = ally.getBbWidth() * 0.85D;
        Light low = colour.times(strength * 0.38F * breath);
        Light dark = colour.times(0F);
        for (int i = 0; i < AURA_SEGMENTS; i++)
        {
            double angle = (double) i / AURA_SEGMENTS * Mth.TWO_PI;
            double next = (double) (i + 1) / AURA_SEGMENTS * Mth.TWO_PI;
            float u = (float) i / AURA_SEGMENTS * 2F;
            float v = -time * 0.025F + own * 0.3F;
            canvas.wisps(new Corner(foot.add(Math.cos(angle) * wide, 0.04D, Math.sin(angle) * wide), u, v, low), new Corner(foot.add(Math.cos(next) * wide, 0.04D, Math.sin(next) * wide), u + 2F / AURA_SEGMENTS, v, low),
                new Corner(foot.add(Math.cos(next) * wide, tall * 0.95D, Math.sin(next) * wide), u + 2F / AURA_SEGMENTS, v + 0.9F, dark), new Corner(foot.add(Math.cos(angle) * wide, tall * 0.95D, Math.sin(angle) * wide), u, v + 0.9F, dark));
        }
        // A ring that rises along the body with each breath
        float life = (time * 0.02F + own * 0.21F) % 1F;
        canvas.path(Shapes.ring(foot.add(0D, tall * life, 0D), wide, 0D, 0D, 32), true, 0.03D, colour.whiter(0.4F).times(strength * 0.7F * Mth.sin(life * Mth.PI)));
        for (int i = 0; i < 3 + level; i++)
        {
            Random chance = new Random(Arcs.mix(seed, i, own));
            double angle = time * (0.05D + 0.03D * chance.nextDouble()) + chance.nextDouble() * Mth.TWO_PI;
            double height = tall * (0.2D + 0.8D * chance.nextDouble()) + 0.1D * Mth.sin(time * 0.1F + i);
            Vec3 at = foot.add(Math.cos(angle) * wide * 1.15D, height, Math.sin(angle) * wide * 1.15D);
            canvas.spot(at, 0.1D, halo.times(strength * 0.6F));
            canvas.spot(at, 0.04D, Light.WHITE.times(strength * 0.8F));
        }
    }

    /** Rings that sink on somebody whose will is sapped. */
    private void burden(GlowCanvas canvas, LivingEntity victim, float time, float strength)
    {
        if (strength < 0.01F)
            return;
        if (AbilityPoses.isOwnView(victim))
        {
            Shapes.veil(canvas, victim, partial(time), time * 0.02F, BURDEN.times(strength * 0.35F));
            return;
        }
        Vec3 foot = victim.getPosition(partial(time));
        double tall = victim.getBbHeight();
        for (int ring = 0; ring < 3; ring++)
        {
            float life = (time * 0.025F + ring / 3F) % 1F;
            double wide = victim.getBbWidth() * (0.65D + 0.55D * life);
            canvas.path(Shapes.ring(foot.add(0D, tall * 1.15D * (1D - life), 0D), wide, 0.04D, time * 0.1D, 28), true, 0.07D, BURDEN.times(strength * 0.7F * Mth.sin(life * Mth.PI)));
        }
        canvas.spot(foot.add(0D, tall, 0D), tall * 0.45D, BURDEN.times(strength * 0.35F));
    }

    @Override
    List<Glow> glows()
    {
        return List.of(new Glow(caster.position().add(0D, 1D, 0D), isRunning() ? Math.round(5F + level * fade(age, 0F, SIGN_TICKS) * 1.6F) : 0));
    }
}
