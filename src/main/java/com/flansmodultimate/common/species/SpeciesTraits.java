package com.flansmodultimate.common.species;

import com.flansmodultimate.api.equipment.IEquipmentPolicy;
import com.flansmodultimate.common.types.SpeciesType;
import com.flansmodultimate.platform.entity.EntityPlatform;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.LivingEntity;

/**
 * Gives living entities the health, speed and knockback resistance of their species. The other traits are asked for where
 * they matter, next to those of armor. Server side.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SpeciesTraits
{
    public static void tick(LivingEntity entity)
    {
        ISpeciesHolder holder = (ISpeciesHolder) entity;
        SpeciesType species = Species.of(entity).species();
        // The health is saved with the entity, so one that was saved as another species still has it.
        if (species == holder.flansmodultimateTraitSpecies() && (species != null || !EntityPlatform.hasSpeciesHealth(entity)))
            return;
        holder.flansmodultimateSetTraitSpecies(species);

        float before = entity.getMaxHealth();
        float share = before > 0F ? Math.min(1F, entity.getHealth() / before) : 1F;
        if (species == null)
            EntityPlatform.setSpeciesAttributes(entity, 1F, 1F, 0F);
        // The health and speed of a Custom NPC are what its editor says.
        else if (entity instanceof IEquipmentPolicy)
            EntityPlatform.setSpeciesAttributes(entity, 1F, 1F, species.getKnockbackModifier());
        else
            EntityPlatform.setSpeciesAttributes(entity, species.getHealthModifier(), species.getMoveSpeedModifier(), species.getKnockbackModifier());
        // Being hurt stays being hurt as badly, so that changing back and forth heals nobody.
        if (entity.isAlive() && entity.getMaxHealth() != before)
            entity.setHealth(share * entity.getMaxHealth());
    }

    /** Whether someone has less health as the first species than as the second. Null stands for none. */
    public static boolean isFrailer(@Nullable SpeciesType species, @Nullable SpeciesType than)
    {
        return healthModifier(species) < healthModifier(than);
    }

    private static float healthModifier(@Nullable SpeciesType species)
    {
        return species == null ? 1F : species.getHealthModifier();
    }

    /** A maximum health set for everyone in hit points, as it is for this entity with the health of its species. */
    public static float maximumHealth(LivingEntity entity, float maximum)
    {
        SpeciesType species;
        // A Custom NPC is given this before its first tick.
        if (entity instanceof IEquipmentPolicy)
            species = Species.of(entity).species();
        else
            species = entity instanceof ISpeciesHolder holder ? holder.flansmodultimateTraitSpecies() : null;
        return maximum * healthModifier(species);
    }
}
