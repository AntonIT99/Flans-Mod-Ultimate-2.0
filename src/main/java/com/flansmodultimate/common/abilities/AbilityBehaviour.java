package com.flansmodultimate.common.abilities;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** What an ability does. Each is programmed in the mod; a pack picks one and gives it numbers, colours and sounds. */
@Getter
@RequiredArgsConstructor
public enum AbilityBehaviour
{
    /** Shoves what stands in front of the caster, and at the highest level everything around. */
    PUSH(false),
    /** Draws what stands in front of the caster to them, and at the highest level everything around. */
    PULL(false),
    /** Takes the caster far and high along their line of sight, and at high levels throws back whoever stands where they land. */
    LEAP(false),
    /** Lightning from the hands at whoever stands in front, and a storm at the highest levels. */
    LIGHTNING(true),
    /** Gives back health to the caster and later to allies too. */
    HEAL(true),
    /** Lifts whoever stands in front by the throat, and at high levels hurls them away in the end. */
    CHOKE(true),
    /** Breaks off abilities of the other side and weakens those who use them. */
    LIGHT(false),
    /** A shell that stops shots and blasts for as long as it lasts, at high levels all around. */
    BARRIER(true),
    /** Slows whoever it is cast on, from a level on stops them altogether, and at high levels everything around, shots included. */
    STASIS(false),
    /** Throws the switched-on blade in the main hand, which comes back by itself, at high levels after circling the caster. */
    SABER_THROW(false),
    /** Draws the life out of others and gives the caster a share of it, at high levels all around. */
    DRAIN(true),
    /** Shakes the ground around the caster in one shock after the other, at high levels so hard that it throws others into the air. */
    QUAKE(true),
    /** A scream whose wave hurts, throws back and dazes, and at high levels goes all around. */
    SCREAM(false),
    /** Makes the caster much faster for a short while. */
    SPEED(false),
    /** Strengthens the caster and later their allies, and at high levels weakens the enemies around. */
    MEDITATION(false),
    /** Makes the caster stronger and faster for a while, and weak after it. */
    RAGE(false),
    /** Makes mobs and NPCs forget the caster, and at high levels fight for them. */
    MIND_TRICK(false),
    /** Lifts a creature or a thing and carries it along the line of sight, later also a vehicle, and hurls it in the end. */
    TELEKINESIS(true),
    /** Catches shots with the hand and turns them into energy, at high levels to throw all of it back in one blast. */
    TUTAMINIS(true),
    /** A dark orb that flies off, pulls in whoever is near where it stops, and bursts. */
    DESTRUCTION(false),
    /** Images of the caster that draw their enemies, walk along with them and at high levels fight. */
    PROJECTION(false),
    /** Makes mobs run away; players keep control of themselves, but their view darkens and their blows get weaker. */
    FEAR(false),
    /** Hides the caster for as long as it is held and they attack nobody, at high levels also while they run. */
    CLOAK(true),
    /** Sets a mark and takes the caster back to it with the next use. */
    PHASE_WALK(false),
    /** Pulls allies out of a fight to the caster, at high levels all around and behind a shield. */
    RESCUE(false),
    /** Roots that grow out of the ground and slow or hold the feet of whoever stands there. */
    PLANT_SURGE(false),
    /** Shows the caster every living thing around, through walls too, and at high levels what threatens them. */
    FORCE_SENSE(false),
    /** Switches the deflector shield the caster wears off and on. */
    SHIELD_SWITCH(false);

    /** Whether the ability runs for as long as its key is held, instead of acting once per press. */
    private final boolean held;
}
