package com.flansmodultimate.common.species;

import com.flansmodultimate.common.types.SpeciesType;
import org.jetbrains.annotations.Nullable;

/**
 * Added to every living entity: what its species has done to it so far. The entity's size is asked for while the entity is
 * still being constructed and has no armor slots yet, so it is read from here and never worked out on the spot.
 */
public interface ISpeciesHolder
{
    /** The body the entity's collision box follows, or null for its own. */
    @Nullable
    SpeciesBody flansmodultimateCollisionBody();

    void flansmodultimateSetCollisionBody(@Nullable SpeciesBody body);

    /** The species whose health, speed and knockback the entity has, or null for none. */
    @Nullable
    SpeciesType flansmodultimateTraitSpecies();

    void flansmodultimateSetTraitSpecies(@Nullable SpeciesType species);
}
