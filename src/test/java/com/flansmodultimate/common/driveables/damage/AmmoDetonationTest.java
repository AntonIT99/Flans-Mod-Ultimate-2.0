package com.flansmodultimate.common.driveables.damage;

import com.flansmodultimate.common.driveables.EnumDriveablePart;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class AmmoDetonationTest
{
    private static final WreckLoad FULL = new WreckLoad(1F, 0F);
    private static final WreckLoad HALF = new WreckLoad(0.5F, 1F);
    private static final WreckLoad EMPTY = new WreckLoad(0F, 1F);

    @Test
    void theChanceGrowsWithTheDamageAndTheLoad()
    {
        assertEquals(AmmoDetonation.FULL_LOAD_CHANCE, AmmoDetonation.ignitionChance(FULL, 500F, 200F), 1E-6F);
        assertEquals(AmmoDetonation.FULL_LOAD_CHANCE / 4F, AmmoDetonation.ignitionChance(FULL, 50F, 200F), 1E-6F);
        assertEquals(AmmoDetonation.FULL_LOAD_CHANCE / 8F, AmmoDetonation.ignitionChance(HALF, 50F, 200F), 1E-6F);
        assertEquals(AmmoDetonation.ignitionChance(FULL, 50F, 200F), 50F * AmmoDetonation.ignitionChance(FULL, 1F, 200F), 1E-5F, "many small hits add up to one large one");
    }

    @Test
    void nothingGoesOffWithoutAmmunitionOrDamage()
    {
        assertEquals(0F, AmmoDetonation.ignitionChance(EMPTY, 200F, 200F));
        assertEquals(0F, AmmoDetonation.ignitionChance(FULL, 0F, 200F));
        assertEquals(0F, AmmoDetonation.ignitionChance(FULL, Float.NaN, 200F));
        assertEquals(0F, AmmoDetonation.ignitionChance(FULL, 10F, 0F));
    }

    @Test
    void onlyHullAndTurretHoldAmmunition()
    {
        assertEquals(EnumDriveablePart.CORE, AmmoDetonation.burningPart(PartDamageKind.STRUCTURE));
        assertEquals(EnumDriveablePart.TURRET, AmmoDetonation.burningPart(PartDamageKind.TURRET));
        assertNull(AmmoDetonation.burningPart(PartDamageKind.ARMOR));
        assertNull(AmmoDetonation.burningPart(PartDamageKind.RUNNING_GEAR));
    }

    @Test
    void theBlastFollowsTheLoad()
    {
        assertEquals(1F, AmmoDetonation.blastShare(FULL));
        assertEquals(AmmoDetonation.EMPTY_BLAST_SHARE, AmmoDetonation.blastShare(EMPTY));
        assertEquals(0.7F, AmmoDetonation.roundChargeKg(0.7F, 4F));
        assertEquals(AmmoDetonation.UNKNOWN_CHARGE_KG, AmmoDetonation.roundChargeKg(0F, 4F));
        assertEquals(0F, AmmoDetonation.roundChargeKg(0F, 0F), "a solid shot has no charge");
        assertEquals(0F, AmmoDetonation.burstChargeKg(0F));
        assertEquals(1.4F, AmmoDetonation.burstChargeKg(14F), 1E-5F);
        assertEquals(AmmoDetonation.MAX_BURST_KG, AmmoDetonation.burstChargeKg(5000F), "a cargo of bombs has its limit");
        assertTrue(AmmoDetonation.decidesBlast(DriveableDamageClass.TANK));
        assertFalse(AmmoDetonation.decidesBlast(DriveableDamageClass.PLANE));
    }

    @Test
    void namedMagazinesHoldAllTheAmmunition()
    {
        Set<EnumDriveablePart> magazines = EnumSet.of(EnumDriveablePart.CITADEL);
        assertEquals(EnumDriveablePart.CITADEL, AmmoDetonation.burningPart(EnumDriveablePart.CITADEL, PartDamageKind.ARMOR, magazines));
        assertNull(AmmoDetonation.burningPart(EnumDriveablePart.CORE, PartDamageKind.STRUCTURE, magazines));
        assertEquals(EnumDriveablePart.CORE, AmmoDetonation.burningPart(EnumDriveablePart.BOW, PartDamageKind.STRUCTURE, EnumSet.noneOf(EnumDriveablePart.class)));
    }

    @Test
    void aMagazineGoesUpHarderThanBurningAmmunitionButWithinBounds()
    {
        assertEquals(50F, AmmoDetonation.magazineChargeKg(100F));
        assertEquals(AmmoDetonation.MAX_MAGAZINE_KG, AmmoDetonation.magazineChargeKg(1.0E6F));
        assertEquals(0F, AmmoDetonation.magazineChargeKg(0F));
        assertEquals(0F, AmmoDetonation.magazineChargeKg(Float.NaN));
        assertTrue(AmmoDetonation.magazineChargeKg(20F) > AmmoDetonation.burstChargeKg(20F));
    }
}
