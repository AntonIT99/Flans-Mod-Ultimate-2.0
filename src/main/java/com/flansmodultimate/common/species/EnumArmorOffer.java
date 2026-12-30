package com.flansmodultimate.common.species;

/** Whether a player can put on an armor that is the body of a species, or what is missing. */
public enum EnumArmorOffer
{
    AVAILABLE,
    /** They neither carry it nor get it for free. */
    ITEM_NEEDED,
    /** The eras allowed at the moment leave it out. */
    WRONG_ERA
}
