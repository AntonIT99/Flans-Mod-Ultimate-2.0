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
 * @param look
 *            what else they chose about their look
 */
public record SpeciesChoice(String species, String skin, SpeciesLook look)
{
    public static final SpeciesChoice HUMAN = new SpeciesChoice(SpeciesType.HUMAN, StringUtils.EMPTY);

    private static final char SEPARATOR = '/';
    private static final String KEY_HUMAN = "gui.flansmodultimate.species.human";

    public SpeciesChoice(String species, String skin)
    {
        this(species, skin, SpeciesLook.DEFAULT);
    }

    public SpeciesChoice
    {
        species = StringUtils.defaultIfBlank(species, SpeciesType.HUMAN);
        skin = StringUtils.defaultString(skin);
    }

    /** The choice {@link #text} stands for. */
    public static SpeciesChoice parse(String text)
    {
        String detail = StringUtils.substringAfter(text, SEPARATOR);
        return new SpeciesChoice(StringUtils.substringBefore(text, SEPARATOR), StringUtils.substringBefore(detail, SEPARATOR),
            SpeciesLook.parse(StringUtils.substringAfter(detail, SEPARATOR)));
    }

    /** The choice as one word, such as {@code twilek/blue} or {@code twilek/blue/female,headband=leather}. */
    public String text()
    {
        if (!look.isDefault())
            return species + SEPARATOR + skin + SEPARATOR + look.text();
        return skin.isBlank() ? species : species + SEPARATOR + skin;
    }

    /** The armor someone has to wear to be this, or null when the species does not come from an armor or the armor is not installed. */
    @Nullable
    public ArmorType findArmor()
    {
        SpeciesType type = isHumanSpecies() ? null : SpeciesType.find(species);
        if (type == null || !type.isArmorBody() || !(InfoType.getInfoType(skin.toLowerCase(Locale.ROOT)) instanceof ArmorType armor))
            return null;
        BodyState body = armor.getBodyState();
        return body != null && body.species() == type ? armor : null;
    }

    /** The name of the species with that of its skin or armor. */
    public Component displayName()
    {
        if (isHumanSpecies())
            return skin.isBlank() ? Component.translatable(KEY_HUMAN) : Component.translatable(KEY_HUMAN).append(": ").append(skinName(skin));
        SpeciesType type = SpeciesType.find(species);
        if (type == null)
            return Component.literal(species);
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

    /** Whether the player simply is themselves: a human with their own skin and nothing else chosen. */
    public boolean isHuman()
    {
        return isHumanSpecies() && skin.isBlank() && look.isDefault();
    }

    /** Whether the species is human, whatever they look like. */
    public boolean isHumanSpecies()
    {
        return SpeciesType.HUMAN.equalsIgnoreCase(species);
    }

    /** The definition of the species, or null when it is not installed. */
    @Nullable
    public SpeciesType findType()
    {
        return isHumanSpecies() ? SpeciesType.human() : SpeciesType.find(species);
    }

    public SpeciesChoice withLook(SpeciesLook newLook)
    {
        return new SpeciesChoice(species, skin, newLook);
    }

    /** What the choice makes of a player. A species that is not installed, or that only worn armor can give, counts as human. */
    public BodyState resolve()
    {
        if (isHuman())
            return BodyState.HUMAN;
        SpeciesType type = findType();
        if (type == null || type.isArmorBody())
            return BodyState.HUMAN;
        BodyState state = type.withLook(skin, look);
        // Without the content pack of their skin they are simply themselves.
        return isHumanSpecies() && state.skin().isEmpty() && state.look().isDefault() ? BodyState.HUMAN : state;
    }
}
