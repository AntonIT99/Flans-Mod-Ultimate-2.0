package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.abilities.AbilityBehaviour;
import com.flansmodultimate.common.types.AbilityType;
import com.mojang.blaze3d.vertex.PoseStack;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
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
 * Terror that takes shape: hooded phantoms of black smoke rush from the caster at everybody they frighten and circle them, and at high levels
 * the shadow of the caster rises above them as a giant. Whoever is frightened sees the dark close in on them.
 */
final class FearEffect extends AbilityEffect
{
    /** Level from which the giant shadow rises. */
    static final int SHADOW_FROM = 4;

    /** Distance from the eye, in heights of a phantom, up to which it is not drawn; at twice of it all of it is. */
    private static final double NEAREST = 0.35D;
    private static final float ALL_AROUND = 180F;
    private static final float RUSH_SPEED = 1.3F;
    private static final float WAVE_TICKS = 22F;
    private static final float SHADOW_TICKS = 58F;
    private static final int FADE_TICKS = 18;
    /** Longest time it holds a player. */
    private static final int MAX_PLAYER_TICKS = 140;
    /** Most victims with phantoms of their own, and those of them with more than one. */
    private static final int MOST_HAUNTED = 14;
    private static final int CROWDED = 6;

    private final int level;
    private final Vec3 origin;
    private final Vec3 look;
    @Nullable
    private final LivingEntity caster;
    private final int[] targets;
    private final float range;
    private final boolean allAround;
    private final int lasting;
    private final float power;
    private final Light colour;
    private final Light halo;
    private final double feet;
    private final Shapes.Ground ground;
    private final Set<Integer> calmed = new HashSet<>();

    /** One of the figures at a moment. */
    private record Phantom(Vec3 feet, float yaw, double height, float alpha, float arms)
    {
        /** @return where the light of an eye is, on the side given by the sign */
        private Vec3 eye(int side)
        {
            double angle = Math.toRadians(yaw);
            Vec3 ahead = new Vec3(-Math.sin(angle), 0D, Math.cos(angle));
            return feet.add(ahead.scale(height * 0.15D)).add(-ahead.z * side * height * 0.032D, height * 0.845D, ahead.x * side * height * 0.032D);
        }
    }

    // One argument per field of the message
    @SuppressWarnings("java:S107")
    FearEffect(ClientLevel world, int seed, AbilityType type, int level, Vec3 origin, Vec3 look, @Nullable LivingEntity caster, int[] targets, float power)
    {
        super(world, seed);
        this.level = level;
        this.origin = origin;
        this.look = look;
        this.caster = caster;
        this.targets = targets;
        this.power = power;
        range = type.getRange(level);
        allAround = type.getAngle(level) >= ALL_AROUND;
        lasting = type.getDurationTicks(level);
        colour = Light.of(type.getColour());
        halo = Light.of(type.getGlowColour());
        feet = caster == null ? origin.y - 1.6D : caster.getY();
        ground = new Shapes.Ground(world, origin, feet);
    }

    /** One of them is not afraid any more. */
    @Override
    void freed(Entity entity, AbilityType ability)
    {
        if (ability.getBehaviour() == AbilityBehaviour.FEAR)
            calmed.add(entity.getId());
    }

    @Override
    int duration()
    {
        int shown = Math.round(level >= SHADOW_FROM ? SHADOW_TICKS : WAVE_TICKS);
        return (targets.length == 0 ? shown : Math.max(lasting, shown)) + FADE_TICKS;
    }

    @Override
    Vec3 centre()
    {
        return origin;
    }

    @Override
    boolean hasSolids()
    {
        return true;
    }

    private float partial(float time)
    {
        return Mth.clamp(time - age, 0F, 1F);
    }

    /** How strongly a victim is haunted at the time. */
    private float hold(LivingEntity victim, float time, float arrival)
    {
        int end = victim instanceof Player ? Math.min(MAX_PLAYER_TICKS, lasting) : lasting;
        return calmed.contains(victim.getId()) ? 0F : rise(time, arrival, arrival + 5F) * fade(time, end, (float) end + FADE_TICKS);
    }

    private float arrival(LivingEntity victim)
    {
        return (float) Math.min(range, victim.position().distanceTo(origin)) / RUSH_SPEED;
    }

    private List<Phantom> phantoms(float time)
    {
        List<Phantom> phantoms = new ArrayList<>();
        int shown = 0;
        for (int target : targets)
        {
            if (!(world.getEntity(target) instanceof LivingEntity victim) || !victim.isAlive() || ++shown > MOST_HAUNTED)
                continue;
            float arrival = arrival(victim);
            if (time < arrival)
                rush(phantoms, victim, time / arrival, time);
            else if (AbilityPoses.isOwnView(victim))
                stalk(phantoms, victim, time, hold(victim, time, arrival));
            else
                circle(phantoms, victim, time, hold(victim, time, arrival), targets.length > CROWDED ? 1 : 1 + level / 2);
        }
        if (level >= SHADOW_FROM && time < SHADOW_TICKS + FADE_TICKS)
            phantoms.add(shadow(time));
        return phantoms;
    }

    /** On the way from the caster to a victim. */
    private void rush(List<Phantom> phantoms, LivingEntity victim, float share, float time)
    {
        Vec3 goal = victim.getPosition(partial(time));
        Vec3 from = new Vec3(origin.x, feet, origin.z);
        Vec3 way = goal.subtract(from);
        double sway = Math.sin(share * 6D + victim.getId()) * 0.5D * (1D - share);
        Vec3 at = from.add(way.scale(share)).add(-way.normalize().z * sway, 0.5D * Math.sin(share * Math.PI), way.normalize().x * sway);
        phantoms.add(new Phantom(at, yaw(way), 1.5D + 0.12D * level, 0.85F * Math.min(1F, share * 3F), 1F));
    }

    /** Around a victim that somebody else looks at. */
    private void circle(List<Phantom> phantoms, LivingEntity victim, float time, float hold, int count)
    {
        Vec3 middle = victim.getPosition(partial(time));
        for (int i = 0; i < count; i++)
        {
            double turn = (double) i / count * Mth.TWO_PI + time * 0.1D * (i % 2 == 0 ? 1D : 0.9D) + victim.getId();
            double out = victim.getBbWidth() * 0.5D + 0.85D + 0.25D * Math.sin(time * 0.13D + i * 2D);
            Vec3 aside = new Vec3(Math.cos(turn) * out, 0.35D + 0.25D * Math.sin(time * 0.09D + i * 1.7D), Math.sin(turn) * out);
            double height = Math.max(1.3D, victim.getBbHeight() * 0.85D) * (0.9D + 0.04D * level);
            phantoms.add(new Phantom(middle.add(aside), yaw(aside.reverse()), height, 0.8F * hold, 0.8F));
        }
    }

    /** Around the viewer, farther off, and now and then one of them comes at their face. */
    private void stalk(List<Phantom> phantoms, LivingEntity victim, float time, float hold)
    {
        Vec3 middle = victim.getPosition(partial(time));
        for (int i = 0; i < 3 + level; i++)
        {
            float beat = (time * 0.018F + i * 0.37F) % 1F;
            double turn = i * 2.399D + Math.floor(time * 0.018F + i * 0.37F) * 1.9D + beat * 0.7D;
            double out = 6.5D - 5D * beat * beat;
            Vec3 aside = new Vec3(Math.cos(turn) * out, 0.2D, Math.sin(turn) * out);
            phantoms.add(new Phantom(middle.add(aside), yaw(aside.reverse()), 2.3D, 0.9F * hold * rise(beat, 0F, 0.25F) * (1F - rise(beat, 0.85F, 1F)), 1F));
        }
    }

    /** The giant that stands behind the caster. Its master sees it ahead instead, where it does not fill the view, looming over the others. */
    private Phantom shadow(float time)
    {
        float up = rise(time, 0F, 12F);
        float shown = 0.93F * up * fade(time, SHADOW_TICKS * 0.65F, SHADOW_TICKS + FADE_TICKS);
        double height = (4.5D + 1.1D * (level - SHADOW_FROM + 1)) * (0.35D + 0.65D * Math.sqrt(up));
        Vec3 flat = new Vec3(look.x, 0D, look.z);
        flat = flat.lengthSqr() < 1.0E-4D ? new Vec3(0D, 0D, 1D) : flat.normalize();
        boolean own = caster != null && caster == Minecraft.getInstance().player;
        if (own)
            shown *= 0.7F;
        Vec3 stands = caster == null || caster.isRemoved() ? new Vec3(origin.x, feet, origin.z) : caster.getPosition(partial(time));
        return new Phantom(stands.add(flat.scale(own ? 4D + 0.6D * height : -1.5D - 0.2D * height)), yaw(flat), height, shown, rise(time, 6F, 20F));
    }

    /** How much is left of a phantom so close to the eye that it would cover the view, from 0 to 1. */
    private static float clear(Phantom phantom, Vec3 eye)
    {
        double beside = phantom.feet.subtract(eye).horizontalDistance() / phantom.height;
        return (float) Mth.clamp((beside - NEAREST) / NEAREST, 0D, 1D);
    }

    private static float yaw(Vec3 way)
    {
        return (float) Math.toDegrees(Math.atan2(-way.x, way.z));
    }

    @Override
    void renderSolids(PoseStack poseStack, MultiBufferSource buffers, Camera camera, float time)
    {
        List<Phantom> phantoms = phantoms(time);
        // Smoke lets what is behind it shine through, so the farthest comes first.
        phantoms.sort((first, second) -> Double.compare(second.feet.distanceToSqr(camera.getPosition()), first.feet.distanceToSqr(camera.getPosition())));
        for (Phantom phantom : phantoms)
            Shapes.phantom(poseStack, buffers, camera, phantom.feet, phantom.yaw, phantom.height, time + (float) phantom.height * 11F, phantom.alpha * clear(phantom, camera.getPosition()), phantom.arms);
        for (int target : targets)
            if (world.getEntity(target) instanceof LivingEntity victim && AbilityPoses.isOwnView(victim) && !AbilityEffects.isSensing())
            {
                float hold = hold(victim, time, arrival(victim));
                if (hold > 0.01F)
                    Shapes.tunnel(poseStack, buffers, camera, victim, partial(time), time, 1.5D - hold * (0.6D + 0.05D * level + 0.12D * beat(time)), 0.94F * hold);
            }
    }

    /** Two quick beats and a pause, like those of a heart. */
    private static float beat(float time)
    {
        float at = time % 18F;
        return Math.max(0F, 1F - Math.abs(at - 2F) / 2F) + 0.7F * Math.max(0F, 1F - Math.abs(at - 7F) / 2F);
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        wave(canvas, time, detail);
        for (Phantom phantom : phantoms(time))
        {
            float strength = power * phantom.alpha * (0.85F + 0.15F * Mth.sin(time * 0.6F + (float) phantom.height * 5F));
            if (strength < 0.02F)
                continue;
            for (int side = -1; side <= 1; side += 2)
            {
                Vec3 eye = phantom.eye(side);
                canvas.spot(eye, phantom.height * 0.055D, halo.times(strength * 0.8F));
                canvas.spot(eye, phantom.height * 0.018D, colour.whiter(0.5F).times(strength));
            }
        }
        if (level >= SHADOW_FROM)
            storm(canvas, time);
    }

    /** What runs over the ground from the caster as the terror breaks loose. */
    private void wave(GlowCanvas canvas, float time, float detail)
    {
        float strength = power * rise(time, 0F, 2F) * fade(time, WAVE_TICKS * 0.3F, WAVE_TICKS);
        if (strength < 0.01F)
            return;
        float share = Math.min(1F, time / WAVE_TICKS);
        float reach = (allAround ? range : 3F + level) * (1F - (1F - share) * (1F - share));
        ground.wall(canvas, halo, reach, time, Math.max(24, Math.round(56F * detail)), strength * (allAround ? 0.85F : 0.5F), 1F + 0.3F * level);
        if (allAround)
            Shapes.dome(canvas, origin, halo, reach * 0.9F, time, Math.max(16, Math.round(30F * detail)), strength * 0.45F);
        if (AbilityPoses.isOwnView(caster))
            return;
        canvas.spot(origin.add(look.scale(0.6D)), 0.6D + 0.15D * level, halo.times(strength * 0.7F));
    }

    /** Red threads that whirl up around the giant. */
    private void storm(GlowCanvas canvas, float time)
    {
        float strength = power * rise(time, 3F, 12F) * fade(time, SHADOW_TICKS * 0.5F, SHADOW_TICKS);
        if (strength < 0.01F)
            return;
        Phantom giant = shadow(time);
        for (int strand = 0; strand < 3 + level; strand++)
        {
            Random chance = new Random(Arcs.mix(seed, strand, 71L));
            double start = chance.nextDouble() * Mth.TWO_PI;
            double quick = 0.13D + 0.08D * chance.nextDouble();
            double low = chance.nextDouble() * 0.5D;
            List<Vec3> line = new ArrayList<>(26);
            for (int i = 0; i < 26; i++)
            {
                double share = i / 25D;
                double turn = start + time * quick + share * 2.6D;
                double out = giant.height * (0.34D - 0.12D * share + 0.05D * Math.sin(share * 9D + strand));
                line.add(giant.feet.add(Math.cos(turn) * out, giant.height * (low + 0.5D * share), Math.sin(turn) * out));
            }
            canvas.taper(line, 0.02D, 0.24D, halo.times(0F), halo.times(strength * 0.55F));
            canvas.taper(line, 0.006D, 0.045D, colour.times(0F), colour.whiter(0.25F).times(strength * 0.8F));
        }
    }

    @Override
    Glow glow()
    {
        return new Glow(origin, 0);
    }
}
