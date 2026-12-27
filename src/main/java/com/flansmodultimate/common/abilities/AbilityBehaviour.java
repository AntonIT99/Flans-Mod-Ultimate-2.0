package com.flansmodultimate.common.abilities;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** What an ability does. Each is programmed in the mod; a pack picks one and gives it numbers, colours and sounds. */
@Getter
@RequiredArgsConstructor
public enum AbilityBehaviour
{
    /** Shoves what stands in front of the caster, and at the highest level everything around. */
    PUSH(false);

    /** Whether the ability runs for as long as its key is held, instead of acting once per press. */
    private final boolean held;
}
