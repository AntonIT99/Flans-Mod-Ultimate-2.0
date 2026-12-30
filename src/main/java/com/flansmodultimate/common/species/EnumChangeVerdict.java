package com.flansmodultimate.common.species;

import com.flansmodultimate.config.EnumSpeciesChanges;

import net.minecraft.network.chat.Component;

import java.util.Locale;

/** Whether a player may change their species at the moment, or why not. */
public enum EnumChangeVerdict
{
    ALLOWED,
    IN_ROUND,
    /** The server leaves changes to blocks and operators. */
    DISABLED,
    /** The next change comes with the next death. */
    AFTER_DEATH,
    /** The one change every player has is used up. */
    USED_UP;

    static EnumChangeVerdict of(EnumSpeciesChanges rule, SpeciesSavedData.Uses uses)
    {
        return switch (rule)
        {
            case ANYTIME -> ALLOWED;
            case AFTER_DEATH -> uses.diedSince() ? ALLOWED : AFTER_DEATH;
            case FIRST_JOIN -> uses.used() ? USED_UP : ALLOWED;
            case DISABLED -> DISABLED;
        };
    }

    /** The reason for a refusal. */
    public Component text()
    {
        return Component.translatable("message.flansmodultimate.species.refused." + name().toLowerCase(Locale.ROOT));
    }
}
