package com.flansmodultimate.client.sound;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.common.driveables.physics.FlybyWatch;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.EntityDistancePolicy;
import com.flansmodultimate.common.guns.GunSoundPermissions.Kind;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.server.effects.PacketRequestPlaySound;
import com.flansmodultimate.platform.PlatformSounds;
import com.flansmodultimate.platform.registry.RegistryEntry;
import com.flansmodultimate.util.FlansLog;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.*;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SoundHelper
{
    private static final Map<UUID, SoundInstance> cancellableSounds = new HashMap<>();

    private static final List<PendingSound> pendingSounds = new ArrayList<>();

    /** Looping sounds attached to an entity, keyed by entity id and channel name. */
    private static final Map<String, EntitySoundInstance> loopingEntitySounds = new HashMap<>();

    /** Sounds played once of which only one at a time belongs to an entity, keyed like {@link #loopingEntitySounds}. */
    private static final Map<String, EntitySoundInstance> singleEntitySounds = new HashMap<>();

    /** Ticks left before a leased looping sound stops, keyed like {@link #loopingEntitySounds}. */
    private static final Map<String, Integer> loopLeases = new HashMap<>();

    /** Blocks sound covers in a tick, about 343 metres a second. */
    private static final double SOUND_BLOCKS_PER_TICK = 17D;
    /** Least distance in blocks a blast carries, however small. */
    private static final float MIN_BLAST_RANGE = 64F;
    /** Share of the range of its sound within which an aircraft passes closely enough to be heard doing so. */
    private static final float FLYBY_RANGE_SHARE = 0.5F;

    private static final class PendingSound
    {
        int ticksLeft;
        Runnable action;

        PendingSound(int ticksLeft, Runnable action)
        {
            this.ticksLeft = ticksLeft;
            this.action = action;
        }
    }

    public static void tickClient()
    {
        // Collect first: running an action while iterating could queue another delayed sound.
        List<PendingSound> dueSounds = new ArrayList<>();
        Iterator<PendingSound> iterator = pendingSounds.iterator();
        while (iterator.hasNext())
        {
            PendingSound pendingSound = iterator.next();
            if (--pendingSound.ticksLeft <= 0)
            {
                iterator.remove();
                dueSounds.add(pendingSound);
            }
        }
        dueSounds.forEach(pendingSound -> pendingSound.action.run());

        cancellableSounds.values().removeIf(soundInstance -> !Minecraft.getInstance().getSoundManager().isActive(soundInstance));

        // The sound engine drops a sound once it becomes inaudible, and refuses to start one that is
        // already out of range. Forgetting those lets the owner start the loop again as it comes back
        // into earshot, instead of staying silent for good after driving away once.
        loopingEntitySounds.values().removeIf(soundInstance -> soundInstance.isStopped() || soundInstance.isSourceGone() || !Minecraft.getInstance().getSoundManager().isActive(soundInstance));

        singleEntitySounds.values().removeIf(soundInstance -> !Minecraft.getInstance().getSoundManager().isActive(soundInstance));

        Iterator<Map.Entry<String, Integer>> leases = loopLeases.entrySet().iterator();
        while (leases.hasNext())
        {
            Map.Entry<String, Integer> lease = leases.next();
            int ticksLeft = lease.getValue() - 1;
            if (ticksLeft > 0)
            {
                lease.setValue(ticksLeft);
                continue;
            }
            leases.remove();
            stopLoopingEntitySound(lease.getKey());
        }
    }

    /**
     * Keeps a looping sound playing on an entity like {@link #setLoopingEntitySound}, but only for a limited number of
     * ticks unless renewed. The owner renews it from afar, so a stop that never arrives cannot leave it playing.
     */
    public static void leaseLoopingEntitySound(Entity source, String channel, String sound, float range, int leaseTicks)
    {
        leaseLoopingEntitySound(source, channel, sound, range, leaseTicks, false);
    }

    /**
     * Leases a looping sound like {@link #leaseLoopingEntitySound(Entity, String, String, float, int)}, with its pitch
     * following the source's {@link com.flansmodultimate.api.entity.IEngineSoundSource} engine pitch when asked to.
     */
    public static void leaseLoopingEntitySound(Entity source, String channel, String sound, float range, int leaseTicks, boolean enginePitch)
    {
        setLoopingEntitySound(source, channel, sound, range, false);
        String key = loopingSoundKey(source, channel);
        EntitySoundInstance playing = loopingEntitySounds.get(key);
        if (playing != null)
        {
            playing.setExternalEnginePitch(enginePitch);
            loopLeases.put(key, Math.max(1, leaseTicks));
        }
        else
            loopLeases.remove(key);
    }

    /**
     * Keeps one named looping sound playing on an entity, started and stopped as the sound changes.
     * <p>
     * Calling this every tick with the same sound keeps the running sound untouched, so the sound
     * engine loops it without a gap. Passing a different sound replaces it, and passing none stops it.
     *
     * @param source
     *            the entity the sound follows
     * @param channel
     *            names the looping sound on that entity, so an entity can run several at once
     * @param sound
     *            the sound to loop, or {@code null} or blank to stop whatever is playing
     * @param range
     *            how far the sound carries
     */
    public static void setLoopingEntitySound(Entity source, String channel, @Nullable String sound, float range, boolean varyPitch)
    {
        String key = loopingSoundKey(source, channel);
        EntitySoundInstance playing = loopingEntitySounds.get(key);

        if (StringUtils.isBlank(sound) || source.isRemoved())
        {
            stopLoopingEntitySound(key);
            return;
        }

        if (playing != null && !playing.isStopped() && (playing.isSound(sound) || getSoundEvent(sound).map(event -> event.getLocation().equals(playing.getLocation())).orElse(false)))
        {
            playing.setVaryPitch(varyPitch);
            return;
        }

        stopLoopingEntitySound(key);

        playEntitySound(source, sound, range, true, varyPitch).ifPresent(soundInstance -> loopingEntitySounds.put(key, soundInstance));
    }

    private static String loopingSoundKey(Entity source, String channel)
    {
        return source.getId() + ":" + channel;
    }

    private static void stopLoopingEntitySound(String key)
    {
        loopLeases.remove(key);
        EntitySoundInstance playing = loopingEntitySounds.remove(key);
        if (playing != null)
        {
            playing.requestStop();
            Minecraft.getInstance().getSoundManager().stop(playing);
        }
    }

    /** Plays a sound once, following the entity that emits it rather than staying where it started. */
    public static void playEntitySound(Entity source, @Nullable String sound, float range)
    {
        playEntitySound(source, sound, range, false, false);
    }

    /** Plays a sound once on an entity, while the one last played this way on that channel fades out. */
    public static void crossfadeEntitySound(Entity source, String channel, @Nullable String sound, float range)
    {
        String key = loopingSoundKey(source, channel);
        fadeOutSingleEntitySound(key);
        playEntitySound(source, sound, range, false, false).ifPresent(soundInstance -> singleEntitySounds.put(key, soundInstance));
    }

    private static void fadeOutSingleEntitySound(String key)
    {
        EntitySoundInstance playing = singleEntitySounds.remove(key);
        if (playing != null)
            playing.fadeOut();
    }

    /** Plays the sound of an aircraft that is about to pass the camera, unless that is aboard. Called every tick. */
    public static void tickFlyby(Driveable aircraft, FlybyWatch watch, String channel, String sound, float range, double minSpeed)
    {
        Entity listener = Minecraft.getInstance().getCameraEntity();
        if (listener == null || listener == aircraft || aircraft.isAboard(listener))
        {
            watch.reset();
            return;
        }
        watch.tick(aircraft.position(), listener.getEyePosition(), minSpeed, range * FLYBY_RANGE_SHARE).ifPresent(distance -> getSoundEvent(sound).ifPresent(soundEvent ->
        {
            String key = loopingSoundKey(aircraft, channel);
            fadeOutSingleEntitySound(key);
            FlybySoundInstance soundInstance = new FlybySoundInstance(soundEvent, aircraft, range, distance);
            Minecraft.getInstance().getSoundManager().play(soundInstance);
            singleEntitySounds.put(key, soundInstance);
        }));
    }

    private static Optional<EntitySoundInstance> playEntitySound(Entity source, @Nullable String sound, float range, boolean looping, boolean varyPitch)
    {
        return getSoundEvent(sound).map(soundEvent ->
        {
            EntitySoundInstance soundInstance = new EntitySoundInstance(soundEvent, source, range, looping, varyPitch);
            Minecraft.getInstance().getSoundManager().play(soundInstance);
            return soundInstance;
        });
    }

    public static void playSoundLocalAndBroadcast(@Nullable String sound, Vec3 pos, float range, InteractionHand hand, Kind kind)
    {
        if (StringUtils.isBlank(sound))
            return;

        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        if (player == null || level == null)
            return;

        playSound(sound, pos, range, false, false, false, UUID.randomUUID(), player);
        PacketHandler.sendToServer(new PacketRequestPlaySound(hand, kind));
    }

    public static void playSoundDelayedLocalAndBroadcast(@Nullable String sound, Vec3 pos, float range, int delayTicks, InteractionHand hand, Kind kind)
    {
        pendingSounds.add(new PendingSound(delayTicks, () -> playSoundLocalAndBroadcast(sound, pos, range, hand, kind)));
    }

    // Keep packet sound fields explicit and preserve the established call signature.
    @SuppressWarnings("java:S107")
    public static void playSound(@Nullable String sound, Vec3 pos, float range, boolean distort, boolean silenced, boolean cancellable, UUID instanceUUID, @Nullable Entity source)
    {
        playSound(sound, pos, range, distort, silenced, cancellable, instanceUUID, source, false);
    }

    // Keep packet sound fields explicit and preserve the established call signature.
    @SuppressWarnings("java:S107")
    public static void playSound(@Nullable String sound, Vec3 pos, float range, boolean distort, boolean silenced, boolean cancellable, UUID instanceUUID, @Nullable Entity source, boolean enginePitch)
    {
        if (StringUtils.isBlank(sound))
            return;

        getSoundEvent(sound).ifPresent(soundEvent ->
        {
            RandomSource r = RandomSource.create(instanceUUID.getMostSignificantBits() ^ instanceUUID.getLeastSignificantBits());
            float volume = cancellable && source != null ? getFollowingVolume(source, range, silenced) : getVolumeFromRange(range, silenced);
            float pitchBase = distort ? (1.0F / (r.nextFloat() * 0.4F + 0.8F)) : 1.0F;
            float pitch = pitchBase * (silenced ? 2.0F : 1.0F);

            SoundInstance soundInstance = cancellable && source != null
                ? new EntitySoundInstance(soundEvent, source, volume, pitch, r)
                : new SimpleSoundInstance(soundEvent.getLocation(), SoundSource.PLAYERS, volume, pitch, r, false, 0, SoundInstance.Attenuation.LINEAR, pos.x, pos.y, pos.z, false);

            if (soundInstance instanceof EntitySoundInstance following)
            {
                following.setExternalEnginePitch(enginePitch);
                if (enginePitch)
                    following.tick();
            }

            if (cancellable)
                cancellableSounds.put(instanceUUID, soundInstance);

            Minecraft.getInstance().getSoundManager().play(soundInstance);
        });
    }

    /**
     * Plays a large blast where the listener hears it: as late as sound takes to cover the distance, so a far-off
     * crash is seen before it is heard, and deeper the further away it is, as distance takes the high notes out first.
     *
     * @param loudness
     *            the size of the blast in blocks, which sets how far it carries
     */
    public static void playDistantBlast(Vec3 position, float loudness)
    {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || !Float.isFinite(loudness) || loudness <= 0F)
            return;
        float range = Math.max(MIN_BLAST_RANGE, loudness * 16F);
        double distance = minecraft.player.getEyePosition().distanceTo(position);
        if (distance > range)
            return;
        RandomSource random = RandomSource.create();
        float pitch = Mth.clamp(1F - (float) (distance / range) * 0.45F, 0.5F, 1F) * (0.9F + random.nextFloat() * 0.15F);
        SoundInstance blast = new SimpleSoundInstance(PlatformSounds.genericExplode().getLocation(), SoundSource.BLOCKS, getVolumeFromRange(range, false), pitch, random, false, 0,
            SoundInstance.Attenuation.LINEAR, position.x, position.y, position.z, false);
        minecraft.getSoundManager().playDelayed(blast, (int) (distance / SOUND_BLOCKS_PER_TICK));
    }

    public static void cancelSound(UUID instanceUUID)
    {
        if (cancellableSounds.containsKey(instanceUUID))
        {
            Minecraft.getInstance().getSoundManager().stop(cancellableSounds.get(instanceUUID));
            cancellableSounds.remove(instanceUUID);
        }
    }

    public static Optional<SoundEvent> getSoundEvent(@Nullable String sound)
    {
        if (StringUtils.isBlank(sound))
            return Optional.empty();

        if (sound.contains(":"))
        {
            ResourceLocation id = ResourceLocation.tryParse(sound);
            if (id == null)
                return Optional.empty();
            SoundEvent event = BuiltInRegistries.SOUND_EVENT.containsKey(id) ? BuiltInRegistries.SOUND_EVENT.get(id) : SoundEvent.createVariableRangeEvent(id);
            return Optional.of(event);
        }

        RegistryEntry<SoundEvent> soundEvent = FlansMod.getSoundEvent(sound).orElse(null);
        if (soundEvent == null || soundEvent.getId() == null)
        {
            FlansLog.log.debug("Could not play sound event {}", ResourceLocation.fromNamespaceAndPath(FlansMod.FLANSMOD_ID, sound));
            return Optional.empty();
        }
        return Optional.of(soundEvent.get());
    }

    /**
     * Minecraft fades a sound out linearly over 16 blocks times its volume, so a range of 16 blocks or more
     * maps to the volume that fades out at that range. Below that the volume stays at full (half when
     * silenced) instead of shrinking with the range: 1.7.10 played every sound at a fixed volume and used the
     * range only to decide who hears it, and packs such as Warfare 44 rely on short ranges like
     * {@code ReloadSoundRange 5} for sounds that should be loud close by.
     */
    public static float getVolumeFromRange(float range, boolean silenced)
    {
        float volume = Math.max(1F, range / 16F);
        return silenced ? volume / 2F : volume;
    }

    /**
     * The volume of a sound that follows an entity. Such a sound stops as soon as this client stops tracking its source,
     * and the server view distance usually puts that edge well inside the sound's range: a plane heard over 512 blocks
     * drops out at about 160 while still loud. Fading out over the distance the source can actually be heard from
     * instead makes it grow quieter all the way to that edge.
     */
    static float getFollowingVolume(Entity source, float range, boolean silenced)
    {
        return getVolumeFromRange(audibleRange(range, trackingHorizon(source), Minecraft.getInstance().options.getEffectiveRenderDistance()), silenced);
    }

    /** The sound range, cut down to how far the client can still have the source: its tracking range within the loaded chunks. */
    static float audibleRange(float range, int trackingRange, int chunkRadius)
    {
        return Math.min(range, Math.min(trackingRange, chunkRadius * 16));
    }

    /** The tracking range of the source in blocks, raised by its passengers as the server's tracker does. */
    private static int trackingHorizon(Entity source)
    {
        int range = trackingRange(source);
        for (Entity passenger : source.getIndirectPassengers())
            range = Math.max(range, trackingRange(passenger));
        return range;
    }

    private static int trackingRange(Entity entity)
    {
        int range = EntityDistancePolicy.trackingRange(entity);
        return range >= 0 ? range : entity.getType().clientTrackingRange() * 16;
    }
}
