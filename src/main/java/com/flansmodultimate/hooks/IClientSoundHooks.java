package com.flansmodultimate.hooks;

import com.flansmodultimate.common.driveables.physics.FlybyWatch;
import com.flansmodultimate.common.entity.Driveable;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

public interface IClientSoundHooks
{
    // Preserve the existing sound transport contract, whose flags map directly to packet fields.
    @SuppressWarnings("java:S107")
    void playSound(@Nullable String sound, Vec3 pos, float range, boolean distort, boolean silenced, boolean cancellable, UUID instanceUUID, @Nullable Entity emitter);

    /** Keeps one named looping sound playing on an entity, replacing it when the sound changes and stopping it when there is none. */
    void setLoopingEntitySound(Entity source, String channel, @Nullable String sound, float range, boolean varyPitch);

    /**
     * Keeps one named looping sound playing on an entity for the given number of ticks, stopping it unless it is renewed
     * by calling this again. Client only; the server keeps the no-op.
     */
    default void leaseLoopingEntitySound(Entity source, String channel, String sound, float range, int leaseTicks)
    {}

    /**
     * Like {@link #leaseLoopingEntitySound}, for an engine whose pitch follows the source's
     * {@link com.flansmodultimate.api.entity.IEngineSoundSource} when {@code enginePitch} is set. Client only.
     */
    default void leaseEngineLoop(Entity source, String channel, String sound, float range, int leaseTicks, boolean enginePitch)
    {}

    /** Plays a sound once, following the entity that emits it rather than staying where it started. */
    void playEntitySound(Entity source, @Nullable String sound, float range);

    /**
     * Plays a sound once like {@link #playEntitySound}, while the one last played this way on the entity and channel fades
     * out. Client only; the server keeps the no-op.
     */
    default void crossfadeEntitySound(Entity source, String channel, String sound, float range)
    {}

    /**
     * Watches an aircraft every tick and plays its sound once when it is about to pass the camera closely at speed. It fades
     * out what was last played with {@link #crossfadeEntitySound} on that channel. Client only; the server keeps the no-op.
     *
     * @param minSpeed
     *            least speed of a pass in blocks per tick
     */
    default void tickFlyby(Driveable aircraft, FlybyWatch watch, String channel, String sound, float range, double minSpeed)
    {}

    void cancelSound(UUID instanceUUID);

    /**
     * Plays a large blast heard from afar: it arrives as late as sound takes to cover the distance, and further away it
     * is a deeper rumble. Client only; the server keeps the no-op.
     *
     * @param loudness
     *            the size of the blast in blocks, which sets how far it carries
     */
    default void playDistantBlast(Vec3 position, float loudness)
    {}

    /** Starts a following clip with optional entity-driven engine pitch. Server implementations retain the no-op sound path. */
    // Extend the existing packet bridge without changing its callers or dedicated-server no-op path.
    @SuppressWarnings("java:S107")
    default void playEngineClip(String sound, Vec3 pos, float range, boolean distort, boolean silenced, boolean cancellable, UUID instance, @Nullable Entity emitter, boolean variablePitch)
    {
        playSound(sound, pos, range, distort, silenced, cancellable, instance, emitter);
    }
}
