package com.flansmodultimate.common.species;

import com.flansmodultimate.common.types.SpeciesType;
import org.apache.commons.lang3.StringUtils;

/**
 * The species a player has chosen, by name, so that one whose content pack is missing is remembered until the pack returns.
 *
 * @param species
 *            unique short name of the species
 * @param skin
 *            name of the skin, or an empty string for none
 */
public record SpeciesChoice(String species, String skin)
{
    public static final SpeciesChoice HUMAN = new SpeciesChoice(SpeciesType.HUMAN, StringUtils.EMPTY);

    public SpeciesChoice
    {
        species = StringUtils.defaultIfBlank(species, SpeciesType.HUMAN);
        skin = StringUtils.defaultString(skin);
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
