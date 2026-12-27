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
    HEAL(true);

    /** Whether the ability runs for as long as its key is held, instead of acting once per press. */
    private final boolean held;
}
