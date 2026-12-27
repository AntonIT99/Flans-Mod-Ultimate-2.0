package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.sound.SoundHelper;
import com.flansmodultimate.common.abilities.AbilityLink;
import com.flansmodultimate.common.types.AbilityType;
import lombok.Getter;
import org.apache.commons.lang3.StringUtils;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** What an ability shows for as long as someone holds it. Ends by itself when the server falls silent about it. */
abstract class HeldEffect extends AbilityEffect
{
    /** Ticks without word from the server after which the ability counts as over. */
    private static final int SILENCE_TICKS = 25;
    private static final int LEASE_TICKS = 4;
    private static final float APPEAR_TICKS = 2F;
    private static final String CHANNEL = "ability";
    private static final String CHARGE_CHANNEL = "ability_charge";

    @Getter
    protected final LivingEntity caster;
    @Getter
    protected final AbilityType type;
    @Getter
    protected final int level;
    protected final float power;
    protected List<AbilityLink> links = List.of();
    /** Whether it gathers a storm meanwhile */
    @Getter
    protected boolean charging;
    private final int fadeTicks;
    private int heard;
    private int stoppedAt = -1;

    protected HeldEffect(LivingEntity caster, ClientLevel world, int seed, AbilityType type, int level, int fadeTicks, float power)
    {
        super(world, seed);
        this.caster = caster;
        this.type = type;
        this.level = level;
        this.fadeTicks = fadeTicks;
        this.power = power;
    }

    /** The server says that it goes on. */
    final void renew(List<AbilityLink> reached, boolean gathering)
    {
        links = reached;
        charging = gathering;
        heard = age;
    }

    final void stop()
    {
        if (stoppedAt >= 0)
            return;
        stoppedAt = age;
        stopped();
    }

    @Override
    final void dropped()
    {
        stop();
    }

    /** Once, when it stops running, by the word of the server or without it. */
    void stopped()
    {}

    final boolean isRunning()
    {
        return stoppedAt < 0;
    }

    @Override
    final int duration()
    {
        return isRunning() ? Integer.MAX_VALUE : stoppedAt + fadeTicks;
    }

    @Override
    final Vec3 centre()
    {
        return caster.position();
    }

    /** Its strength, which rises at the start and falls once it was let go. */
    protected final float strength(float time)
    {
        return power * rise(time, 0F, APPEAR_TICKS) * (isRunning() ? 1F : fade(time, stoppedAt, (float) stoppedAt + fadeTicks));
    }

    @Override
    void tick()
    {
        if (isRunning() && (age - heard > SILENCE_TICKS || caster.isRemoved() || !caster.isAlive()))
        {
            stop();
            AbilityPoses.release(caster);
        }
        if (!isRunning())
            return;
        String loop = type.getLoopSound(level);
        if (StringUtils.isNotBlank(loop))
            SoundHelper.leaseLoopingEntitySound(caster, CHANNEL, loop, type.getSoundRange(), LEASE_TICKS);
        if (charging && StringUtils.isNotBlank(type.getStormChargeSound()))
            SoundHelper.leaseLoopingEntitySound(caster, CHARGE_CHANNEL, type.getStormChargeSound(), type.getSoundRange(), LEASE_TICKS);
    }

    /** The part of the tick that has passed at a time. */
    protected final float partial(float time)
    {
        return Mth.clamp(time - age, 0F, 1F);
    }
}
