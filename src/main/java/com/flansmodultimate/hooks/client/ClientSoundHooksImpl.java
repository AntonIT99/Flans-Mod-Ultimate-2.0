package com.flansmodultimate.hooks.client;

import com.flansmodultimate.client.sound.SoundHelper;
import com.flansmodultimate.common.driveables.physics.FlybyWatch;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.hooks.IClientSoundHooks;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

public class ClientSoundHooksImpl implements IClientSoundHooks
{
    @Override
    public void playEngineClip(String sound, Vec3 pos, float range, boolean distort, boolean silenced, boolean cancellable, UUID instance, @Nullable Entity emitter, boolean variablePitch)
    {
        SoundHelper.playSound(sound, pos, range, distort, silenced, cancellable, instance, emitter, variablePitch);
    }

    public void playSound(@Nullable String sound, Vec3 pos, float range, boolean distort, boolean silenced, boolean cancellable, UUID instanceUUID, @Nullable Entity emitter)
    {
        SoundHelper.playSound(sound, pos, range, distort, silenced, cancellable, instanceUUID, emitter);
    }

    public void setLoopingEntitySound(Entity source, String channel, @Nullable String sound, float range, boolean varyPitch)
    {
        SoundHelper.setLoopingEntitySound(source, channel, sound, range, varyPitch);
    }

    @Override
    public void leaseLoopingEntitySound(Entity source, String channel, String sound, float range, int leaseTicks)
    {
        SoundHelper.leaseLoopingEntitySound(source, channel, sound, range, leaseTicks);
    }

    @Override
    public void leaseEngineLoop(Entity source, String channel, String sound, float range, int leaseTicks, boolean enginePitch)
    {
        SoundHelper.leaseLoopingEntitySound(source, channel, sound, range, leaseTicks, enginePitch);
    }

    public void playEntitySound(Entity source, @Nullable String sound, float range)
    {
        SoundHelper.playEntitySound(source, sound, range);
    }

    @Override
    public void crossfadeEntitySound(Entity source, String channel, String sound, float range)
    {
        SoundHelper.crossfadeEntitySound(source, channel, sound, range);
    }

    @Override
    public void tickFlyby(Driveable aircraft, FlybyWatch watch, String channel, String sound, float range, double minSpeed)
    {
        SoundHelper.tickFlyby(aircraft, watch, channel, sound, range, minSpeed);
    }

    @Override
    public void cancelSound(UUID instanceUUID)
    {
        SoundHelper.cancelSound(instanceUUID);
    }

    @Override
    public void playDistantBlast(Vec3 position, float loudness)
    {
        SoundHelper.playDistantBlast(position, loudness);
    }
}
