package com.flansmodultimate.common.abilities;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Locale;

/** Where an ability comes from, which decides over the rules it follows besides those of all abilities. */
@Getter
@RequiredArgsConstructor
public enum AbilityKind
{
    /** A power such as those of the Force: it belongs to a side, earns points of it and is raised with them. */
    POWER(true),
    /** Built into a machine or worn equipment: it has neither a side nor levels, earns and costs no points, and no book of powers teaches it. */
    DEVICE(false);

    /** Whether abilities of this kind have a side, points and levels. */
    private final boolean trained;

    public String getTranslationKey()
    {
        return "ability.flansmodultimate.kind." + name().toLowerCase(Locale.ROOT);
    }
}
