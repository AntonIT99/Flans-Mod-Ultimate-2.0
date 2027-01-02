package com.flansmodultimate.common.driveables.damage;

import com.flansmodultimate.common.driveables.EnumDriveablePart;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.util.Mth;

import java.util.Set;

/**
 * What the ammunition aboard a ground vehicle or ship does to it: a hit that gets through can set it off, and how much
 * of it is left decides how hard the vehicle goes up.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AmmoDetonation
{
    /** Chance that a full load is set off by the time hits have used up all the hit points of a part, in however many hits. */
    static final float FULL_LOAD_CHANCE = 0.4F;
    /** Share of the authored death explosion that is left of a vehicle with nothing aboard. */
    static final float EMPTY_BLAST_SHARE = 0.25F;
    /** Share of the explosives aboard that goes off at once; the rest burns or cooks off round by round. */
    static final float BURST_SHARE = 0.1F;
    /** Heaviest burst in kg TNT, whatever is stacked in the cargo. */
    static final float MAX_BURST_KG = 25F;
    /** Share of the explosives aboard that goes off at once with a magazine, and the heaviest burst of one in kg TNT. */
    static final float MAGAZINE_SHARE = 0.5F;
    static final float MAX_MAGAZINE_KG = 100F;
    /** Charge in kg TNT assumed of an explosive round whose definition gives only a radius. */
    static final float UNKNOWN_CHARGE_KG = 0.5F;

    /**
     * @param damage
     *            hit points the part lost to the hit
     * @return the chance that the hit sets the ammunition off. It grows with the damage, so a machine gun is no more likely
     *     to do it than a single shell that costs the part as much.
     */
    public static float ignitionChance(WreckLoad load, float damage, float maxHealth)
    {
        if (!load.cooksOff() || Float.isNaN(damage) || damage <= 0F || maxHealth <= 0F)
            return 0F;
        return FULL_LOAD_CHANCE * load.ammunition() * Math.min(1F, damage / maxHealth);
    }

    /**
     * @param magazines
     *            the parts the definition keeps the ammunition in; empty leaves it behind hull and turret
     * @return the part whose ammunition a hit on this one may set off, or null when there is none behind it
     */
    @Nullable
    public static EnumDriveablePart burningPart(EnumDriveablePart hit, PartDamageKind kind, Set<EnumDriveablePart> magazines)
    {
        if (magazines.isEmpty())
            return burningPart(kind);
        return magazines.contains(hit) ? hit : null;
    }

    /** @return the part that burns when the ammunition behind a hit part of this kind goes up, or null when there is none behind it */
    @Nullable
    public static EnumDriveablePart burningPart(PartDamageKind hit)
    {
        return switch (hit)
        {
            case STRUCTURE -> EnumDriveablePart.CORE;
            case TURRET -> EnumDriveablePart.TURRET;
            default -> null;
        };
    }

    /** @return whether the ammunition decides how a machine of this class goes up; aircraft go up with their fuel */
    public static boolean decidesBlast(DriveableDamageClass damageClass)
    {
        return damageClass == DriveableDamageClass.TANK || damageClass == DriveableDamageClass.GROUND || damageClass == DriveableDamageClass.SHIP;
    }

    /** @return the share of the authored death explosion, in reach and damage, that this load gives; a full load gives all of it */
    public static float blastShare(WreckLoad load)
    {
        return Mth.lerp(load.ammunition(), EMPTY_BLAST_SHARE, 1F);
    }

    /** @return the charge in kg TNT of a round with this explosive mass, or with only a blast radius to go by */
    public static float roundChargeKg(float explosiveMassKg, float explosionRadius)
    {
        if (explosiveMassKg > 0F)
            return explosiveMassKg;
        return explosionRadius > 0F ? UNKNOWN_CHARGE_KG : 0F;
    }

    /** @return the charge in kg TNT that goes off at once, of the explosives aboard */
    public static float burstChargeKg(float explosivesAboardKg)
    {
        return Float.isFinite(explosivesAboardKg) && explosivesAboardKg > 0F ? Math.min(MAX_BURST_KG, explosivesAboardKg * BURST_SHARE) : 0F;
    }

    /** @return the charge in kg TNT that goes off at once when a magazine blows up, of the explosives aboard */
    public static float magazineChargeKg(float explosivesAboardKg)
    {
        return Float.isFinite(explosivesAboardKg) && explosivesAboardKg > 0F ? Math.min(MAX_MAGAZINE_KG, explosivesAboardKg * MAGAZINE_SHARE) : 0F;
    }
}
