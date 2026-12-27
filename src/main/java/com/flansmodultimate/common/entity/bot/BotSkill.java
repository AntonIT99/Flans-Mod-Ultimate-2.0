package com.flansmodultimate.common.entity.bot;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.network.chat.Component;

import java.util.Arrays;
import java.util.Locale;

/** How well a soldier recruited from a player class fights, as the intelligence content-pack bot types give in {@code IQlevel}. */
@RequiredArgsConstructor
public enum BotSkill
{
    RECRUIT(60F), REGULAR(100F), VETERAN(160F), ELITE(230F);

    @Getter
    private final float intelligence;

    public Component getDisplayName()
    {
        return Component.translatable("gui.flansmodultimate.recruitment.skill." + getId());
    }

    public String getId()
    {
        return name().toLowerCase(Locale.ROOT);
    }

    /** @return the skill of that name, or {@link #REGULAR} for an unknown one */
    public static BotSkill byId(@Nullable String id)
    {
        return Arrays.stream(values()).filter(skill -> skill.getId().equalsIgnoreCase(id)).findFirst().orElse(REGULAR);
    }
}
