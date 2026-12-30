package com.flansmodultimate.config;

/** The server's rule for who gets the armor that is the body of a species, such as a droid, without carrying it. */
public enum EnumFreeSpeciesArmor
{
    /** Players in creative mode and those who may use the give command. */
    CREATIVE_AND_OPERATORS,
    /** Every player. */
    EVERYONE,
    /** Nobody: whoever wants to be a droid has to carry its armor. */
    NOBODY
}
