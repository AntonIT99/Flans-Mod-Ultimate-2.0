package com.flansmodultimate.common.driveables;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiPredicate;

/**
 * The surroundings that hurt a crew in the open although a driveable otherwise protects its riders, such as the missing
 * air of a planet. Mods that know such places register them; a closed crew is safe from all of them.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CrewHazards
{
    private static final List<BiPredicate<LivingEntity, DamageSource>> HAZARDS = new CopyOnWriteArrayList<>();

    /** Registers a test for damage that the surroundings of an entity do to it. It is asked on both sides. */
    public static void register(BiPredicate<LivingEntity, DamageSource> hazard)
    {
        HAZARDS.add(Objects.requireNonNull(hazard));
    }

    /** Whether this damage comes from the surroundings and reaches the rider, who sits in the open. */
    public static boolean reaches(LivingEntity rider, DamageSource source)
    {
        return !HAZARDS.isEmpty() && !ClosedCrew.shelters(rider) && HAZARDS.stream().anyMatch(hazard -> hazard.test(rider, source));
    }
}
