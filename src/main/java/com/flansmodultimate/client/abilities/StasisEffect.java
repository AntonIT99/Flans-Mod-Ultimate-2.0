package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Corner;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.abilities.AbilityVictims;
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

/**
 * Time that comes to a halt: a front runs out from the hand, rings close around whoever it catches and turn ever more slowly, and at
 * high levels a dome stands over the place in which dust hangs in the air. It all bursts apart once time goes on.
 */
final class StasisEffect extends AbilityEffect
{
    private static final float ALL_AROUND = 180F;
    private static final float WAVE_SPEED = 2F;
    private static final int FADE_TICKS = 12;
    /** Ticks to wait for word from the server after the time is up */
    private static final int PATIENCE = 10;
    private static final int RING_POINTS = 36;
    private static final int TICKS_ON_DIAL = 12;
    private static final int MOTES = 45;
    /** Turns of the rings, which slow down to a tenth of their speed */
    private static final float SLOWING_TICKS = 18F;

    private final AbilityType type;
    private final int level;
    private final Vec3 origin;
    private final Vec3 look;
    private final Vec3 hand;
    private final float range;
    private final boolean allAround;
    private final int lasting;
    private final int[] targets;
    @Nullable
    private final LivingEntity caster;
    private final Light colour;
    private final Light halo;
    private final float power;
    private final Shapes.Ground ground;
    private int overAt = -1;
    private boolean holdsPlayer;

    // One argument per field of the message
    @SuppressWarnings("java:S107")
    StasisEffect(ClientLevel world, int seed, AbilityType type, int level, Vec3 origin, Vec3 look, Vec3 hand, double feet, int[] targets, @Nullable LivingEntity caster, float power)
    {
        super(world, seed);
        this.type = type;
        this.level = level;
        this.origin = origin;
        this.look = look;
        this.hand = hand;
        this.targets = targets;
        this.caster = caster;
        this.power = power;
        range = type.getRange(level);
        allAround = type.getAngle(level) >= ALL_AROUND;
        lasting = type.getDurationTicks(level);
        colour = Light.of(type.getColour());
        halo = Light.of(type.getGlowColour());
        ground = new Shapes.Ground(world, origin, feet);
    }

    boolean isFrom(@Nullable Entity from, AbilityType ability)
    {
        return overAt < 0 && caster == from && type == ability;
    }

    /** Time goes on. */
    void release()
    {
        if (overAt >= 0)
            return;
        overAt = age;
        if (holdsPlayer && Minecraft.getInstance().player != null)
            AbilityVictims.release(Minecraft.getInstance().player);
        holdsPlayer = false;
    }

    @Override
    int duration()
    {
        return overAt < 0 ? Integer.MAX_VALUE : overAt + FADE_TICKS;
    }

    @Override
    Vec3 centre()
    {
        return origin;
    }

    @Override
    void tick()
    {
        if (overAt >= 0)
            return;
        if (age > lasting + PATIENCE)
        {
            release();
            return;
        }
        LivingEntity player = Minecraft.getInstance().player;
        if (!type.freezes(level) || player == null || !player.isAlive())
            return;
        // The client moves its own player itself.
        for (int target : targets)
            if (target == player.getId())
            {
                AbilityVictims.hold(player, 0D);
                holdsPlayer = true;
            }
    }

    /** The time as it passes in the field: ever more slowly. */
    private static float slowed(float time)
    {
        float share = Math.min(1F, time / SLOWING_TICKS);
        return SLOWING_TICKS * (share - 0.45F * share * share) + Math.max(0F, time - SLOWING_TICKS) * 0.1F;
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        float strength = power * (overAt < 0 ? 1F : fade(time, overAt, (float) overAt + FADE_TICKS));
        front(canvas, time, detail);
        for (int target : targets)
            if (world.getEntity(target) instanceof LivingEntity victim)
                cage(canvas, victim, time, strength);
        if (allAround)
            field(canvas, time, detail, strength);
    }

    /** What runs out from the hand: rings along the line of sight, or a dome. */
    private void front(GlowCanvas canvas, float time, float detail)
    {
        float run = range / WAVE_SPEED;
        float strength = power * fade(time, run * 0.4F, run + 8F);
        float flash = power * rise(time, 0F, 1F) * fade(time, 1F, 9F);
        canvas.spot(hand, 0.5D + 0.2D * level, halo.times(flash * 0.7F));
        canvas.spot(hand, 0.2D + 0.08D * level, colour.whiter(0.5F).times(flash));
        if (strength < 0.01F)
            return;
        float reach = Math.min(range, time * WAVE_SPEED);
        if (allAround)
        {
            Shapes.dome(canvas, origin, colour.whiter(0.3F), reach, time, Math.max(16, Math.round(36F * detail)), strength * 0.7F);
            ground.wall(canvas, colour, reach, time, Math.max(24, Math.round(64F * detail)), strength, 1.6F);
            return;
        }
        Vec3 right = look.cross(Math.abs(look.y) < 0.95D ? new Vec3(0D, 1D, 0D) : new Vec3(1D, 0D, 0D)).normalize();
        Vec3 up = right.cross(look);
        double open = Math.tan(Math.toRadians(Math.min(60F, type.getAngle(level)))) * 0.7D;
        for (int ring = 0; ring < 3 + level; ring++)
        {
            double away = reach - ring * 0.9D;
            if (away <= 0.3D)
                continue;
            double out = 0.15D + away * open;
            List<Vec3> points = new ArrayList<>(RING_POINTS);
            for (int i = 0; i < RING_POINTS; i++)
            {
                double angle = (double) i / RING_POINTS * Mth.TWO_PI;
                points.add(hand.add(look.scale(away)).add(right.scale(Math.cos(angle) * out)).add(up.scale(Math.sin(angle) * out)));
            }
            float bright = strength * (1F - 0.13F * ring);
            canvas.path(points, true, 0.16D, halo.times(bright * 0.5F));
            canvas.path(points, true, 0.035D, colour.whiter(0.4F).times(bright * 0.8F));
        }
    }

    /** Rings like the dials of a clock around somebody, which come to a halt. */
    private void cage(GlowCanvas canvas, LivingEntity victim, float time, float strength)
    {
        float arrival = (float) Math.min(range, victim.position().distanceTo(origin)) / WAVE_SPEED;
        float caught = rise(time, arrival, arrival + 5F);
        if (caught <= 0F || strength < 0.01F)
            return;
        float partial = Mth.clamp(time - age, 0F, 1F);
        Vec3 foot = victim.getPosition(partial);
        if (AbilityPoses.isOwnView(victim))
        {
            veil(canvas, victim, partial, time, strength * caught);
            return;
        }
        float inner = slowed(time - arrival);
        double height = victim.getBbHeight();
        Vec3 middle = foot.add(0D, height * 0.5D, 0D);
        double size = Math.max(height, victim.getBbWidth()) * 0.62D * (1D + 0.9D * (1F - caught));
        double burst = overAt < 0 ? 1D : 1D + 1.4D * rise(time, overAt, (float) overAt + FADE_TICKS);
        int rings = 2 + level / 2;
        for (int ring = 0; ring < rings; ring++)
        {
            double lean = Math.PI * ring / rings + 0.35D;
            Vec3 first = new Vec3(Math.cos(inner * 0.13D * (ring % 2 == 0 ? 1D : -1D) + ring), 0D, Math.sin(inner * 0.13D * (ring % 2 == 0 ? 1D : -1D) + ring));
            Vec3 second = new Vec3(-first.z, 0D, first.x).scale(Math.cos(lean)).add(0D, Math.sin(lean), 0D);
            dial(canvas, middle, first.scale(size * burst), second.scale(size * burst), inner * 0.09D, strength * caught * (ring == 0 ? 0.9F : 0.6F));
        }
        canvas.spot(middle, height * 0.95D, halo.times(strength * caught * 0.35F));
        // Splinters of time that hang around the body
        Random chance = new Random(Arcs.mix(seed, victim.getId(), 9L));
        for (int i = 0; i < 8 + 3 * level; i++)
        {
            Vec3 aside = Shapes.onDome(Math.acos(chance.nextDouble() * 2D - 1D), chance.nextDouble() * Mth.TWO_PI + inner * 0.05D).scale(size * (0.7D + 0.5D * chance.nextDouble()) * burst);
            float twinkle = 0.55F + 0.45F * Mth.sin(time * 0.3F + i * 1.9F);
            canvas.spot(middle.add(aside), 0.055D, colour.whiter(0.5F).times(strength * caught * twinkle));
        }
    }

    /** A ring with marks on it, given by two directions at right angles that are as long as its radius. */
    private void dial(GlowCanvas canvas, Vec3 middle, Vec3 first, Vec3 second, double turn, float strength)
    {
        List<Vec3> points = new ArrayList<>(RING_POINTS);
        for (int i = 0; i < RING_POINTS; i++)
            points.add(middle.add(on(first, second, (double) i / RING_POINTS * Mth.TWO_PI)));
        canvas.path(points, true, 0.09D, halo.times(strength * 0.5F));
        canvas.path(points, true, 0.02D, colour.whiter(0.4F).times(strength));
        for (int i = 0; i < TICKS_ON_DIAL; i++)
        {
            Vec3 out = on(first, second, (double) i / TICKS_ON_DIAL * Mth.TWO_PI + turn);
            canvas.line(middle.add(out.scale(i % 3 == 0 ? 0.82D : 0.9D)), middle.add(out), 0.03D, 0.03D, colour.times(strength * 0.4F), colour.whiter(0.4F).times(strength));
        }
    }

    private static Vec3 on(Vec3 first, Vec3 second, double angle)
    {
        return first.scale(Math.cos(angle)).add(second.scale(Math.sin(angle)));
    }

    /** The own view of somebody who is stopped: light that gathers at its edge and barely moves. */
    private void veil(GlowCanvas canvas, LivingEntity victim, float partial, float time, float strength)
    {
        Vec3 view = victim.getViewVector(partial);
        Vec3 right = view.cross(new Vec3(0D, 1D, 0D));
        right = right.lengthSqr() < 1.0E-4D ? new Vec3(1D, 0D, 0D) : right.normalize();
        Vec3 up = right.cross(view);
        Vec3 middle = victim.getEyePosition(partial).add(view);
        Light clear = colour.times(0F);
        Light edge = colour.times(strength * 0.5F);
        for (int i = 0; i < RING_POINTS; i++)
        {
            Vec3 from = on(right.scale(1.4D), up, (double) i / RING_POINTS * Mth.TWO_PI);
            Vec3 to = on(right.scale(1.4D), up, (double) (i + 1) / RING_POINTS * Mth.TWO_PI);
            float u = (float) i / RING_POINTS * 4F;
            float next = u + 4F / RING_POINTS;
            float v = slowed(time) * 0.03F;
            canvas.wisps(new Corner(middle.add(from.scale(0.95D)), u, v, clear), new Corner(middle.add(to.scale(0.95D)), next, v, clear), new Corner(middle.add(to.scale(2.1D)), next, v + 1F, edge),
                new Corner(middle.add(from.scale(2.1D)), u, v + 1F, edge));
        }
    }

    /** The place where time stands still. */
    private void field(GlowCanvas canvas, float time, float detail, float strength)
    {
        float standing = strength * rise(time, range / WAVE_SPEED * 0.7F, range / WAVE_SPEED + 4F);
        if (standing < 0.01F)
            return;
        float inner = slowed(time);
        float beat = 0.8F + 0.2F * Mth.sin(time * 0.35F);
        Shapes.dome(canvas, origin, colour, range, inner, Math.max(16, Math.round(36F * detail)), standing * 0.5F * beat);
        ground.wall(canvas, halo, range, inner, Math.max(24, Math.round(64F * detail)), standing * 0.6F * beat, 1.2F);
        // One great dial on the ground, whose hands have all but stopped
        for (int ring = 1; ring <= 2; ring++)
        {
            double out = range * 0.36D * ring;
            List<Vec3> line = new ArrayList<>();
            for (int i = 0; i < RING_POINTS; i++)
            {
                double angle = (double) i / RING_POINTS * Mth.TWO_PI;
                Vec3 at = ground.at(Math.cos(angle) * out, Math.sin(angle) * out);
                if (at != null)
                    line.add(at);
            }
            canvas.path(line, line.size() == RING_POINTS, 0.05D, colour.times(standing * 0.5F));
        }
        for (int i = 0; i < TICKS_ON_DIAL; i++)
        {
            double angle = (double) i / TICKS_ON_DIAL * Mth.TWO_PI + inner * 0.02D;
            Vec3 from = ground.at(Math.cos(angle) * range * 0.72D, Math.sin(angle) * range * 0.72D);
            Vec3 to = ground.at(Math.cos(angle) * range * 0.82D, Math.sin(angle) * range * 0.82D);
            if (from != null && to != null)
                canvas.line(from, to, 0.07D, 0.07D, colour.times(standing * 0.3F), colour.whiter(0.3F).times(standing * 0.8F));
        }
        Random chance = new Random(Arcs.mix(seed, 77L, 1L));
        double flung = overAt < 0 ? 0D : rise(time, overAt, (float) overAt + FADE_TICKS) * 4D;
        for (int i = 0; i < Math.round(MOTES * level * detail); i++)
        {
            double angle = chance.nextDouble() * Mth.TWO_PI;
            double out = range * Math.sqrt(chance.nextDouble()) * 0.95D;
            double height = chance.nextDouble() * 4.5D - 1D;
            Vec3 aside = new Vec3(Math.cos(angle) * (out + flung), height + 0.05D * Mth.sin(inner * 0.4F + i), Math.sin(angle) * (out + flung));
            canvas.spot(origin.add(aside), 0.03D + 0.05D * chance.nextDouble(), colour.whiter(0.4F).times(standing * (0.4F + 0.6F * chance.nextFloat())));
        }
    }

    @Override
    Glow glow()
    {
        return new Glow(allAround || targets.length == 0 ? origin : hand, overAt < 0 ? 5 + level : 0);
    }
}
