package com.flansmodultimate.common.species;

import com.flansmodultimate.config.ModCommonConfig;

import net.minecraft.world.entity.player.Player;

/**
 * What a player may do with the armors that are the body of a species, such as those of droids.
 *
 * @param free
 *            whether they get an armor they do not carry
 * @param anyEra
 *            whether an armor of an era that is not allowed at the moment is open to them
 */
public record ArmorAccess(boolean free, boolean anyEra)
{
    /**
     * @param operator
     *            whether somebody with the give command makes the choice, for themselves or for the player
     */
    public static ArmorAccess of(Player player, boolean operator)
    {
        boolean unrestricted = operator || Species.ignoresEras(player);
        boolean free = switch (ModCommonConfig.freeSpeciesArmor())
        {
            case CREATIVE_AND_OPERATORS -> unrestricted;
            case EVERYONE -> true;
            case NOBODY -> false;
        };
        return new ArmorAccess(free, unrestricted);
    }
}
