package com.flansmodultimate.common.abilities;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Locale;

/** Which of the two opposed sides an ability belongs to. A pack may name the sides as it likes; the rules only need that they oppose each other. */
@Getter
@RequiredArgsConstructor
public enum AbilitySide
{
    NEUTRAL(0xC8C8D2), LIGHT(0x6FC3FF), DARK(0xFF5A4A);

    private final int colour;

    public AbilitySide opposite()
    {
        return switch (this)
        {
            case LIGHT -> DARK;
            case DARK -> LIGHT;
            case NEUTRAL -> NEUTRAL;
        };
    }

    public String getTranslationKey()
    {
        return "ability.flansmodultimate.side." + name().toLowerCase(Locale.ROOT);
    }
}
