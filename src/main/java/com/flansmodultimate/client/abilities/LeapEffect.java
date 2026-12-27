package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.types.AbilityType;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** A leap: a ring that runs over the ground where it began, and ribbons of light behind the caster for as long as they fly. */
final class LeapEffect extends AbilityEffect
{
    private static final int MAX_FLIGHT = 100;
    private static final int TAKE_OFF_TICKS = 4;
    private static final int RING_TICKS = 12;
    private static final int TRAIL_TICKS = 11;
    private static final int FADE_TICKS = 10;
    private static final int GROUND_SEGMENTS = 36;
    /** Ribbons around the middle of the body, the first right in it. */
    private static final int RIBBONS = 4;

    private final LivingEntity caster;
    private final Vec3 from;
    private final int level;
    private final Light colour;
    private final float power;
    private final Shapes.Ground ground;
    /** Where the middle of the caster was in the last ticks, the latest at the end. */
    private final Deque<Vec3> trail = new ArrayDeque<>();
    private int landed = -1;

    LeapEffect(ClientLevel world, int seed, AbilityType type, int level, LivingEntity caster, Vec3 from, float power)
    {
        super(world, seed);
        this.caster = caster;
        this.from = from;
        this.level = level;
        this.power = power;
        colour = Light.of(type.getColour());
        ground = new Shapes.Ground(world, from.add(0D, caster.getBbHeight() * 0.5D, 0D), from.y);
        trail.add(middle(1F));
    }

    private Vec3 middle(float partialTick)
    {
        return caster.getPosition(partialTick).add(0D, caster.getBbHeight() * 0.5D, 0D);
    }

    @Override
    int duration()
    {
        return Math.max(RING_TICKS, (landed < 0 ? MAX_FLIGHT : landed) + FADE_TICKS);
    }

    @Override
    Vec3 centre()
    {
        return trail.getLast();
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        float ring = power * fade(time, 1F, RING_TICKS);
        if (ring > 0.01F)
        {
            float radius = (2F + 0.5F * level) * (1F - (float) Math.exp(-time / 3F));
            ground.wall(canvas, colour, radius, time, Math.max(18, Math.round(GROUND_SEGMENTS * detail)), ring, 0.6F + 0.2F * level);
            canvas.spot(from.add(0D, 0.2D, 0D), 1.4D + 0.2D * level, colour.whiter(0.3F).times(ring * 0.6F));
        }
        if (trail.size() > 1)
            ribbons(canvas, time);
    }

    private void ribbons(GlowCanvas canvas, float time)
    {
        float strength = power * (landed < 0 ? rise(time, 0F, 2F) : fade(time, landed, landed + (float) FADE_TICKS));
        List<Vec3> way = new ArrayList<>(trail);
        // Through the body of one's own the ribbons would only cover the view.
        boolean own = AbilityPoses.isOwnView(caster);
        if (landed < 0 && !own)
            way.add(middle(time - age));
        for (int ribbon = own ? 1 : 0; ribbon < RIBBONS; ribbon++)
        {
            List<Vec3> line = new ArrayList<>(way.size());
            for (int i = 0; i < way.size(); i++)
            {
                double around = (double) ribbon / (RIBBONS - 1) * Mth.TWO_PI + (age - way.size() + i) * 0.45D;
                double wide = ribbon == 0 ? 0D : 0.42D * caster.getBbWidth() / 0.6D;
                line.add(way.get(i).add(Math.cos(around) * wide, Math.sin(around * 0.7D) * 0.45D * wide, Math.sin(around) * wide));
            }
            double width = ribbon == 0 ? 0.5D + 0.05D * level : 0.07D + 0.012D * level;
            canvas.taper(line, width * 0.2D, width, colour.times(0F), (ribbon == 0 ? colour : colour.whiter(0.6F)).times(strength * (ribbon == 0 ? 0.45F : 0.9F)));
        }
    }

    @Override
    void tick()
    {
        if (age <= 2)
            for (int i = 0; i < 5 + level * 2; i++)
            {
                double around = random.nextDouble() * Mth.TWO_PI;
                Vec3 outwards = new Vec3(Math.cos(around), 0D, Math.sin(around));
                AbilityGround.stir(world, from.add(outwards.scale(0.4D + age * 0.7D)), outwards.scale(0.12D + 0.03D * level).add(0D, 0.1D, 0D), 2 + level, true);
            }
        if (landed >= 0)
        {
            trail.pollFirst();
            if (trail.isEmpty())
                trail.add(middle(1F));
            return;
        }
        trail.add(middle(1F));
        if (trail.size() > TRAIL_TICKS)
            trail.pollFirst();
        if (age >= MAX_FLIGHT || caster.isRemoved() || !caster.isAlive() || age > TAKE_OFF_TICKS && (caster.onGround() || caster.isInWater() || caster.isPassenger()))
            land();
    }

    /** The flight is over: the ribbons go out and the arms come back. */
    void land()
    {
        if (landed >= 0)
            return;
        landed = age;
        AbilityPoses.land(caster);
    }

    boolean isBy(LivingEntity entity)
    {
        return caster == entity;
    }

    @Override
    Glow glow()
    {
        return new Glow(trail.getLast(), landed < 0 ? 6 + level : 0);
    }
}
