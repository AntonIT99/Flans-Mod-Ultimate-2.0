package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.types.AbilityType;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** What everyone sees of a sense: waves that leave the caster's head over the ground and through the air, and threads to the allies who share it. */
final class SenseWaveEffect extends AbilityEffect
{
    /** Blocks the wave runs in a tick. */
    static final float SPEED = 1.6F;
    /** Ticks between the waves of the highest level. */
    static final float AGAIN_TICKS = 40F;
    private static final int SHARED_FROM = 5;
    private static final int THREAD_POINTS = 24;
    private static final float THREAD_TICKS = 40F;

    private final int level;
    private final Vec3 origin;
    private final float range;
    @Nullable
    private final LivingEntity caster;
    private final int[] allies;
    private final Light colour;
    private final Light halo;
    private final float power;
    private final Shapes.Ground ground;

    // One argument per field of the message
    @SuppressWarnings("java:S107")
    SenseWaveEffect(ClientLevel world, int seed, AbilityType type, int level, Vec3 origin, int[] allies, @Nullable LivingEntity caster, float power)
    {
        super(world, seed);
        this.level = level;
        this.origin = origin;
        this.allies = allies;
        this.caster = caster;
        this.power = power;
        range = type.getRange(level);
        colour = Light.of(type.getColour());
        halo = Light.of(type.getGlowColour());
        ground = new Shapes.Ground(world, origin.add(0D, 1D, 0D), origin.y);
    }

    @Override
    int duration()
    {
        return Math.round(range / SPEED + 10F + (level >= SHARED_FROM ? 2F * AGAIN_TICKS : 0F));
    }

    @Override
    Vec3 centre()
    {
        return origin;
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        for (int wave = 0; wave < (level >= SHARED_FROM ? 3 : 1); wave++)
            wave(canvas, time - wave * AGAIN_TICKS, 1F - 0.25F * wave, detail);
        Vec3 head = caster == null || caster.isRemoved() ? origin.add(0D, 1.6D, 0D) : caster.getEyePosition(Mth.clamp(time - age, 0F, 1F));
        float strength = power * rise(time, 0F, 4F) * fade(time, 8F, 30F);
        if (strength > 0.01F && !(caster != null && AbilityPoses.isOwnView(caster)))
        {
            canvas.spot(head, 0.8D + 0.1D * level, halo.times(strength * 0.5F));
            // Thin rings that draw together around the head as the mind opens
            for (int ring = 0; ring < 2 + level / 2; ring++)
            {
                double radius = 0.35D + 0.25D * ring + 0.9D * fade(time, 0F, 12F);
                canvas.path(Shapes.ring(head, radius, 0.12D, time * 0.2D + ring, 32), true, 0.025D, colour.whiter(0.4F).times(strength * (0.9F - 0.18F * ring)));
            }
        }
        for (int i = 0; i < allies.length; i++)
            if (world.getEntity(allies[i]) instanceof LivingEntity ally)
                thread(canvas, head, ally, i, time);
    }

    private void wave(GlowCanvas canvas, float time, float share, float detail)
    {
        float run = range / SPEED;
        float strength = power * share * rise(time, 0F, 2F) * fade(time, run * 0.3F, run + 8F);
        if (time < 0F || strength < 0.01F)
            return;
        float reach = Math.min(range, time * SPEED);
        ground.wall(canvas, colour, reach, time, Math.max(24, Math.round(64F * detail)), strength * 0.6F, 0.5F + 0.15F * level);
        Shapes.dome(canvas, origin.add(0D, 1D, 0D), halo, reach, time, Math.max(16, Math.round(34F * detail)), strength * (0.2F + 0.06F * level));
    }

    private void thread(GlowCanvas canvas, Vec3 head, LivingEntity ally, int index, float time)
    {
        float strength = power * rise(time, 2F, 8F) * fade(time, THREAD_TICKS * 0.5F, THREAD_TICKS);
        if (strength < 0.01F)
            return;
        float partial = Mth.clamp(time - age, 0F, 1F);
        Vec3 way = ally.getEyePosition(partial).subtract(head);
        List<Vec3> line = new ArrayList<>(THREAD_POINTS);
        double reach = rise(time, 2F, 12F);
        for (int i = 0; i < THREAD_POINTS; i++)
        {
            double along = reach * i / (THREAD_POINTS - 1D);
            double bow = Math.sin(along * Math.PI);
            line.add(head.add(way.scale(along)).add(0D, bow * (0.6D + 0.15D * Math.sin(along * 14D - time * 0.7D + index)), 0D));
        }
        canvas.path(line, false, 0.12D, halo.times(strength * 0.5F));
        canvas.path(line, false, 0.025D, colour.whiter(0.6F).times(strength));
        if (!AbilityPoses.isOwnView(ally))
            canvas.spot(ally.getEyePosition(partial), 0.6D, colour.times(strength * rise(time, 10F, 14F) * 0.7F));
    }
}
