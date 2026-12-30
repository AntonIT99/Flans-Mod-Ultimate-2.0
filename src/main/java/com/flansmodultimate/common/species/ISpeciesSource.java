package com.flansmodultimate.common.species;

/** An entity that can be of a species of its own, other than a player, whose species {@link SpeciesChoices} keeps. */
public interface ISpeciesSource
{
    /** What the entity is without counting its armor. */
    BodyState flansmodultimateOwnSpecies();
}
