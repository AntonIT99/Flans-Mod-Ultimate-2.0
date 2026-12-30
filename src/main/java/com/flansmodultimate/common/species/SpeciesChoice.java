package com.flansmodultimate.common.species;

import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.SpeciesType;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.network.chat.Component;

import java.util.Locale;

/**
 * The species a player has chosen, or was given with a class, by name, so that one whose content pack is missing is remembered until
 * the pack returns.
 *
 * @param species
 *            unique short name of the species
 * @param skin
 *            name of the skin, or for a species that is a worn armor the short name of the armor, or an empty string for none
 */
public record SpeciesChoice(String species, String skin)
{
    public static final SpeciesChoice HUMAN = new SpeciesChoice(SpeciesType.HUMAN, StringUtils.EMPTY);

    private static final char SEPARATOR = '/';

    public SpeciesChoice
    {
        species = StringUtils.defaultIfBlank(species, SpeciesType.HUMAN);
        skin = StringUtils.defaultString(skin);
    }

    /** The choice {@link #text} stands for. */
    public static SpeciesChoice parse(String text)
    {
        return new SpeciesChoice(StringUtils.substringBefore(text, SEPARATOR), StringUtils.substringAfter(text, SEPARATOR));
    }

    /** The choice as one word, such as {@code twilek/blue}. */
    public String text()
    {
        return skin.isBlank() ? species : species + SEPARATOR + skin;
    }

    /** The armor someone has to wear to be this, or null when the species does not come from an armor or the armor is not installed. */
    @Nullable
    public ArmorType findArmor()
    {
        SpeciesType type = isHuman() ? null : SpeciesType.find(species);
        if (type == null || !type.isArmorBody() || !(InfoType.getInfoType(skin.toLowerCase(Locale.ROOT)) instanceof ArmorType armor))
            return null;
        BodyState body = armor.getBodyState();
        return body != null && body.species() == type ? armor : null;
    }

    /** The name of the species with that of its skin or armor. */
    public Component displayName()
    {
        SpeciesType type = isHuman() ? null : SpeciesType.find(species);
        if (type == null)
            return isHuman() ? Component.translatable("gui.flansmodultimate.species.human") : Component.literal(species);
        ArmorType armor = findArmor();
        if (armor != null)
            return Component.empty().append(type.getNameComponent()).append(": ").append(armor.getNameComponent());
        return skin.isBlank() ? type.getNameComponent() : Component.empty().append(type.getNameComponent()).append(": ").append(skinName(skin));
    }

    /** The name of a skin as players read it. */
    public static Component skinName(String skin)
    {
        return Component.literal(StringUtils.capitalize(skin.replace('_', ' ')));
    }

    public boolean isHuman()
    {
        return SpeciesType.HUMAN.equalsIgnoreCase(species);
    }

    /** What the choice makes of a player. A species that is not installed, or that only worn armor can give, counts as human. */
    public BodyState resolve()
    {
        if (isHuman())
            return BodyState.HUMAN;
        SpeciesType type = SpeciesType.find(species);
        return type == null || type.isArmorBody() ? BodyState.HUMAN : type.withSkin(skin);
    }
}
