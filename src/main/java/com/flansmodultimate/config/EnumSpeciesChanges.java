package com.flansmodultimate.config;

/** The server's rule for when players may change their species by command or on the selection screen. Blocks are not affected. */
public enum EnumSpeciesChanges
{
    /** At any time outside rounds. */
    ANYTIME,
    /** Once after every death. */
    AFTER_DEATH,
    /** Once, which the game asks for when the player joins for the first time. */
    FIRST_JOIN,
    /** Never: only blocks, operators, classes and worn armor change a species. */
    DISABLED
}
