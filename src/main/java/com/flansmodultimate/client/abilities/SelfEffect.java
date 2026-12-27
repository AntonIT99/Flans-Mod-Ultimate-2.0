package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.types.AbilityType;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** What is around somebody for as long as an ability strengthens them. Ends by word of the server, or when that is late. */
abstract class SelfEffect extends AbilityEffect
{
    /** Ticks to wait for word from the server after the time is up. */
    private static final int PATIENCE = 10;

    protected final LivingEntity caster;
    protected final AbilityType type;
    protected final int level;
    protected final float power;
    protected final Light colour;
    protected final Light halo;
    private final int lasting;
    private final int fadeTicks;
    private int overAt = -1;

    protected SelfEffect(ClientLevel world, int seed, AbilityType type, int level, LivingEntity caster, int fadeTicks, float power)
    {
        super(world, seed);
        this.caster = caster;
        this.type = type;
        this.level = level;
        this.power = power;
        this.fadeTicks = fadeTicks;
        colour = Light.of(type.getColour());
        halo = Light.of(type.getGlowColour());
        lasting = type.getDurationTicks(level);
    }

    final boolean isOf(Entity entity, AbilityType ability)
    {
        return caster == entity && type == ability;
    }

    final boolean isRunning()
    {
        return overAt < 0;
    }

    final void end()
    {
        if (overAt < 0)
            overAt = age;
    }

    @Override
    final int duration()
    {
        return overAt < 0 ? Integer.MAX_VALUE : overAt + fadeTicks;
    }

    @Override
    Vec3 centre()
    {
        return caster.position();
    }

    @Override
    void tick()
    {
        if (isRunning() && (age > lasting + PATIENCE || caster.isRemoved() || !caster.isAlive()))
            end();
    }

    /** Ticks since it was over, or -1 while it lasts. */
    protected final float over(float time)
    {
        return overAt < 0 ? -1F : time - overAt;
    }

    /** Its strength, which rises at the start and falls within these ticks once it is over. */
    protected final float strength(float time, float ticks)
    {
        return power * rise(time, 0F, 4F) * (overAt < 0 ? 1F : fade(time, overAt, overAt + ticks));
    }

    protected final float partial(float time)
    {
        return Mth.clamp(time - age, 0F, 1F);
    }
}
