package com.flansmodultimate.common.abilities;

/**
 * How far a player leans to one side, worked out from the levels of all the abilities they learned. The levels of one side make
 * the abilities of the other cost more energy.
 */
public record AbilityAlignment(int lightLevels, int darkLevels)
{
    public static final AbilityAlignment NONE = new AbilityAlignment(0, 0);

    /** The share of the light and dark levels that belong to a side, 0 without any. */
    public float share(AbilitySide side)
    {
        int total = lightLevels + darkLevels;
        if (total <= 0)
            return 0F;
        return switch (side)
        {
            case LIGHT -> (float) lightLevels / total;
            case DARK -> (float) darkLevels / total;
            case NEUTRAL -> 0F;
        };
    }

    /** Whether most of the levels belong to a side. Everyone counts for the neutral one. */
    public boolean leansTo(AbilitySide side)
    {
        return side == AbilitySide.NEUTRAL || share(side) > 0.5F;
    }

    /** What the energy cost of an ability of this side is multiplied with. */
    public float costFactor(AbilitySide side)
    {
        return side == AbilitySide.NEUTRAL ? 1F : 1F + share(side.opposite());
    }

    /** @return this alignment after an ability of the side gained or, with a negative number, lost levels */
    public AbilityAlignment with(AbilitySide side, int levels)
    {
        return switch (side)
        {
            case LIGHT -> new AbilityAlignment(Math.max(0, lightLevels + levels), darkLevels);
            case DARK -> new AbilityAlignment(lightLevels, Math.max(0, darkLevels + levels));
            case NEUTRAL -> this;
        };
    }
}
