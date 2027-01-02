/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.entity;

import com.flansmodultimate.common.entity.HoverManoeuvreSounds;
import com.flansmodultimate.common.types.EntitySoundSupport;
import org.jetbrains.annotations.ApiStatus;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.util.OptionalInt;
import java.util.UUID;

/**
 * Server-controlled Flan audio for external living entities: looping engine clips and one-shot clips that carry as far,
 * and as loudly, as the mod's own entities. No client classes are loaded by this API.
 */
@ApiStatus.Experimental
public final class FlansEntitySounds
{
    /** Most ticks between two {@link #loopEngineSound} calls that keep a loop playing without a break. */
    public static final int ENGINE_LOOP_RENEW_TICKS = 10;

    private FlansEntitySounds()
    {}

    /**
     * Starts one clip, following the source on clients that track it. Call on the server thread and gate repeats by
     * {@link EngineSound#repeatTicks()}; the caller owns the timer and a distinct instance ID for each clip.
     *
     * @param source
     *            live emitting entity
     * @param sound
     *            engine audio, with a registered sound event ID and a finite positive radius in blocks
     * @param instance
     *            cancellation identity for this clip
     * @return whether audio was sent; false for invalid or silent sources/sound IDs; clients ignore missing audio events
     */
    public static boolean playEngineSound(Entity source, EngineSound sound, UUID instance)
    {
        return playEngineSound(source, sound, instance, false);
    }

    /**
     * Starts one sound event clip, including namespaced sounds from other mods or resource packs. Server thread only.
     *
     * @param source
     *            live emitting entity
     * @param sound
     *            audio description; unqualified paths select the flansmod namespace
     * @param instance
     *            cancellation identity
     * @param variablePitch
     *            whether clients follow {@link IEngineSoundSource#flansmodultimateEnginePitch()} during this clip
     * @return whether audio was sent
     */
    public static boolean playEngineSound(Entity source, EngineSound sound, UUID instance, boolean variablePitch)
    {
        return EntitySoundSupport.play(source, sound, instance, variablePitch);
    }

    /**
     * Plays one sound once where the source stands, heard as far and as loudly as the mod's own entities play the same
     * kind of sound: the radius both selects the listeners and sets the volume, which fades out linearly at its edge.
     * Unlike {@link #playEngineSound} the clip stays where it started rather than following the source, as a gun shot
     * does. Server thread only.
     *
     * @param source
     *            live emitting entity, which gives the position and is skipped while it is silent
     * @param sound
     *            registered sound event ID; an unqualified path selects the flansmod namespace
     * @param range
     *            audible radius in blocks, normally {@link #getRange(SoundRange)} for the sound's role
     * @param distort
     *            whether the pitch varies from clip to clip, as a gun shot's does
     * @return whether audio was sent; false for invalid or silent sources and sound IDs
     */
    // Part of the API contract, as playEngineSound's result is: an addon that falls back to its own audio needs to know.
    @SuppressWarnings("UnusedReturnValue")
    public static boolean playClip(Entity source, String sound, float range, boolean distort)
    {
        return EntitySoundSupport.playClip(source, sound, range, distort);
    }

    /**
     * Reads the radius the server gives one kind of sound, so an addon's entities are heard like the mod's own.
     * Read either side after common config synchronization.
     *
     * @param role
     *            what the sound is for
     * @return audible radius in blocks, which also sets the volume
     */
    public static float getRange(SoundRange role)
    {
        return EntitySoundSupport.range(role);
    }

    /**
     * Reads the resolved Flan sound asset's measured length, independent of authored type timer overrides. Either side after loading.
     *
     * @param sound
     *            namespaced sound event
     * @return ticks at pitch 1, or empty for unknown and non-Flan assets
     */
    public static OptionalInt getSoundLength(ResourceLocation sound)
    {
        return EntitySoundSupport.length(sound);
    }

    /**
     * @return current server ground vehicle engine sound radius in blocks, the same value as {@link #getRange(SoundRange)}
     *         for {@link SoundRange#VEHICLE}; planes use {@link SoundRange#PLANE}. Read either side after common config
     *         synchronization
     */
    public static float getDefaultEngineRange()
    {
        return EntitySoundSupport.defaultRange();
    }

    /**
     * Stops a previously started clip throughout the source's dimension, including listeners the source moved away from.
     * Server thread only. Entity removal also stops audio automatically on clients tracking the source.
     *
     * @param source
     *            emitting entity in the original dimension
     * @param instance
     *            identity passed to {@link #playEngineSound}
     */
    public static void stopEngineSound(Entity source, UUID instance)
    {
        EntitySoundSupport.stop(source, instance);
    }

    /**
     * Keeps one engine sound looping on the source for the clients tracking it. Clients loop it themselves, so it plays
     * without the breaks that repeating {@link #playEngineSound} clips leave between repetitions. Call again at least every
     * {@link #ENGINE_LOOP_RENEW_TICKS} ticks: clients stop a loop that is no longer renewed, and start it on players who
     * began tracking the source since. Passing another sound replaces the loop. Server thread only.
     *
     * @param source
     *            live emitting entity
     * @param sound
     *            engine audio, with a registered sound event ID and a finite positive radius in blocks; its repeat ticks
     *            are ignored
     * @param variablePitch
     *            whether clients follow {@link IEngineSoundSource#flansmodultimateEnginePitch()}
     * @return whether the loop was sent; false for invalid or silent sources and sound IDs
     */
    public static boolean loopEngineSound(Entity source, EngineSound sound, boolean variablePitch)
    {
        return EntitySoundSupport.loop(source, sound, variablePitch);
    }

    /** Stops the loop {@link #loopEngineSound} keeps on the source, for the clients tracking it. Server thread only. */
    public static void stopEngineLoop(Entity source)
    {
        EntitySoundSupport.stopLoop(source);
    }

    /**
     * Plays a sound to one player alone, which goes with them wherever they walk and fades out the one played before it in this
     * way. For what somebody in the cabin of a large vehicle hears. Server thread.
     *
     * @param player
     *            who hears it
     * @param sound
     *            id of the sound, with its namespace unless it is from a content pack
     */
    public static void playTo(ServerPlayer player, String sound)
    {
        HoverManoeuvreSounds.playTo(player, sound);
    }
}
