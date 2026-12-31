/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.equipment;

import org.jetbrains.annotations.ApiStatus;

/**
 * What an ability does at one of its levels.
 *
 * @param kind
 *            what it does
 * @param level
 *            the level these numbers are those of
 * @param held
 *            whether it runs for as long as it is held, instead of acting once
 * @param range
 *            blocks it reaches; for a leap, how far it carries over level ground, and for a barrier how far it bursts
 * @param angle
 *            degrees to either side of the line of sight it reaches, 180 for all around
 * @param targets
 *            how many it acts on at once
 * @param energy
 *            energy it costs, per second for one that is held; a user has 100 at most
 * @param cooldownTicks
 *            ticks before it can be used again
 */
@ApiStatus.Experimental
public record AbilityProperties(Kind kind, int level, boolean held, double range, float angle, int targets, float energy, int cooldownTicks)
{
    /** What an ability does. More can be added. */
    public enum Kind
    {
        /** Throws others away */
        PUSH,
        /** Drags others close */
        PULL,
        /** Takes the user far along their line of sight */
        LEAP,
        /** Lightning from the hands, at high levels a storm */
        LIGHTNING,
        /** Gives back health */
        HEAL,
        /** Lifts others by the throat, at high levels to hurl them away */
        CHOKE,
        /** Breaks off abilities of the other side and weakens those who use them */
        LIGHT,
        /** Stops shots and blasts, at high levels all around */
        BARRIER,
        /** Slows others or stops them for a while, at high levels all around */
        STASIS,
        /** Throws the switched-on blade in the main hand, which comes back by itself */
        SABER_THROW,
        /** Takes health from others and gives the user a share of it */
        DRAIN,
        /** Shakes the ground all around, which trips whoever stands on it */
        QUAKE,
        /** Hurts and dazes others, at high levels all around */
        SCREAM,
        /** Makes the user much faster for a short while */
        SPEED,
        /** Strengthens the user and their allies, at high levels also weakens enemies */
        MEDITATION,
        /** Makes the user stronger for a while and weak after it */
        RAGE,
        /** Makes mobs forget the user, at high levels fight for them; players only see blurred */
        MIND_TRICK,
        /** Lifts others and things and carries them about, at high levels vehicles too, and hurls them in the end */
        TELEKINESIS,
        /** Catches shots with the hand for energy, at high levels to throw them back in one blast */
        TUTAMINIS,
        /** An orb that flies off, pulls others in and bursts */
        DESTRUCTION,
        /** Images of the user that draw enemies, at high levels to fight them */
        PROJECTION,
        /** Makes mobs run away; players only see less and are weaker */
        FEAR,
        /** Hides the user until they attack, at high levels also while they run */
        CLOAK,
        /** Sets a mark first, and takes the user back to it with the next use */
        PHASE_WALK,
        /** Pulls allies to the user */
        RESCUE,
        /** Roots that slow others or hold their feet */
        PLANT_SURGE,
        /** Shows every living thing around, through walls too */
        FORCE_SENSE,
        /** Switches the deflector shield the user wears off and on */
        SHIELD_SWITCH
    }
}
