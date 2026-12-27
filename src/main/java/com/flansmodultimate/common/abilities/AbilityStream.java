package com.flansmodultimate.common.abilities;

import java.util.List;

/** What an ability does while its key is held. Server side. */
interface AbilityStream
{
    /** Once per tick, the first time with 1. */
    void tick(int age);

    /** Whom it reaches at the moment, which the clients draw. */
    List<AbilityLink> getLinks();

    /** @return whether something ended it that has nothing to do with the energy */
    default boolean isInterrupted()
    {
        return false;
    }

    /** Once, after the caster let it go or something ended it. */
    default void end()
    {}
}
