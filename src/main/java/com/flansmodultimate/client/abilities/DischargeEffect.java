package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.types.AbilityType;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Arcs that crawl over a vehicle for as long as a storm has cut its power. */
final class DischargeEffect extends AbilityEffect
{
    private static final int FADE_TICKS = 12;
    /** Ticks for the news about the vehicle to arrive. */
    private static final int GRACE_TICKS = 10;

    private final Driveable vehicle;
    private final Arcs arcs;
    private final float power;
    private final int count;
    private int end;

    DischargeEffect(ClientLevel world, int seed, AbilityType type, Driveable vehicle, float power)
    {
        super(world, seed);
        this.vehicle = vehicle;
        this.power = power;
        arcs = new Arcs(type);
        count = Mth.clamp((int) Math.round(vehicle.getBoundingBox().getSize() * 4D), 6, 22);
        end = GRACE_TICKS + FADE_TICKS;
    }

    @Override
    int duration()
    {
        return end;
    }

    @Override
    Vec3 centre()
    {
        return vehicle.position();
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        arcs.crawl(canvas, seed, time, vehicle, count, power * fade(time, (float) end - FADE_TICKS, end) * Arcs.flicker(seed, time), detail);
    }

    @Override
    void tick()
    {
        if (vehicle.isRemoved())
            end = age;
        else if (vehicle.isEngineDisabled())
            end = Math.max(end, age + FADE_TICKS);
    }
}
