package com.flansmodultimate.common.factions;

import net.minecraft.resources.ResourceLocation;

/** Two factions whose order does not matter: the lower id always comes first. */
record FactionPair(ResourceLocation first, ResourceLocation second)
{
    static FactionPair of(ResourceLocation one, ResourceLocation other)
    {
        return one.compareTo(other) <= 0 ? new FactionPair(one, other) : new FactionPair(other, one);
    }
}
