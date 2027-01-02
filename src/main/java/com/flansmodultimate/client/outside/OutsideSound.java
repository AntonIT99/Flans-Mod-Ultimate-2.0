package com.flansmodultimate.client.outside;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;

/** A sound in the world around a ship as it is heard in the rooms: from where it is as the ship lies, and through the hull. */
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class OutsideSound implements TickableSoundInstance
{
    /** What the hull leaves of the loudness. */
    private static final float THROUGH_HULL = 0.6F;
    /** How much further away things sound. */
    private static final double FURTHER = 1.5D;

    /** Finds what plays by the sound it stands for. */
    private static final Map<SoundInstance, WeakReference<OutsideSound>> PLAYING = new WeakHashMap<>();

    private final SoundInstance sound;
    private boolean started;
    private boolean stopped;

    /** @return what to play in place of a sound, which is the sound itself unless it is one of the world outside */
    @Nullable
    public static SoundInstance heardInside(@Nullable SoundInstance sound)
    {
        if (sound == null || sound instanceof OutsideSound || !OutsideScene.isActive() || sound.isRelative())
            return sound;
        OutsideSound heard = new OutsideSound(sound);
        PLAYING.put(sound, new WeakReference<>(heard));
        return heard;
    }

    private static SoundInstance playing(SoundInstance sound)
    {
        WeakReference<OutsideSound> heard = PLAYING.get(sound);
        OutsideSound outside = heard == null ? null : heard.get();
        return outside == null ? sound : outside;
    }

    public static boolean isPlaying(SoundInstance sound)
    {
        return Minecraft.getInstance().getSoundManager().isActive(playing(sound));
    }

    public static void stop(SoundInstance sound)
    {
        Minecraft.getInstance().getSoundManager().stop(playing(sound));
    }

    @Override
    public void tick()
    {
        started = true;
        stopped |= !OutsideScene.isOpen();
        if (!stopped && sound instanceof TickableSoundInstance changing)
            OutsideScene.run(changing::tick);
    }

    @Override
    public boolean isStopped()
    {
        return stopped || sound instanceof TickableSoundInstance changing && changing.isStopped();
    }

    private Vec3 place()
    {
        return OutsideScene.heardAt(new Vec3(sound.getX(), sound.getY(), sound.getZ()), FURTHER);
    }

    @Override
    public double getX()
    {
        return place().x;
    }

    @Override
    public double getY()
    {
        return place().y;
    }

    @Override
    public double getZ()
    {
        return place().z;
    }

    @Override
    public float getVolume()
    {
        float volume = sound.getVolume();
        // At the start, more than full volume tells how far a sound carries.
        return started || volume <= 1F ? Math.min(1F, volume) * THROUGH_HULL : volume;
    }

    // As the sound has it

    @Override
    public @NotNull ResourceLocation getLocation()
    {
        return sound.getLocation();
    }

    @Override
    public @Nullable WeighedSoundEvents resolve(@NotNull SoundManager manager)
    {
        // It starts now, even if it has been ticked while it waited.
        started = false;
        return sound.resolve(manager);
    }

    @Override
    public @NotNull Sound getSound()
    {
        return sound.getSound();
    }

    @Override
    public @NotNull SoundSource getSource()
    {
        return sound.getSource();
    }

    @Override
    public boolean isLooping()
    {
        return sound.isLooping();
    }

    @Override
    public boolean isRelative()
    {
        return false;
    }

    @Override
    public int getDelay()
    {
        return sound.getDelay();
    }

    @Override
    public float getPitch()
    {
        return sound.getPitch();
    }

    @Override
    public @NotNull Attenuation getAttenuation()
    {
        return sound.getAttenuation();
    }

    @Override
    public boolean canStartSilent()
    {
        return sound.canStartSilent();
    }

    @Override
    public boolean canPlaySound()
    {
        return sound.canPlaySound();
    }
}
