package com.flansmodultimate.common.species;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.api.entity.IBreathingEntity;
import com.flansmodultimate.common.types.SpeciesType;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

/** Who needs air: every living creature, but no droid, no undead and no other thing that only moves. Either side. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class Breathing
{
    /** Entities that are not alive, whatever they are to the game. */
    private static final TagKey<EntityType<?>> NEEDS_NO_AIR = TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(FlansMod.MOD_ID, "needs_no_air"));

    public static boolean needsAir(LivingEntity entity)
    {
        if (entity instanceof IBreathingEntity own)
            return own.flansmodultimateNeedsAir();
        // Undead are those whom healing harms; that covers the ones of other mods.
        return !entity.getType().is(NEEDS_NO_AIR) && !entity.isInvertedHealAndHarm() && needsAir(Species.of(entity).species());
    }

    /** Whether a species needs air; a human, who has none, does. */
    static boolean needsAir(@Nullable SpeciesType species)
    {
        return species == null || species.isNeedsAir();
    }
}
