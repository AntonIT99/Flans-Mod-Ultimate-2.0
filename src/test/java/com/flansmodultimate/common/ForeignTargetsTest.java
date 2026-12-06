package com.flansmodultimate.common;

import com.flansmodultimate.common.ForeignTargets.RoundClass;
import com.flansmodultimate.common.driveables.armor.EnumArmorFacing;
import com.flansmodultimate.config.ForeignMappings;
import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

/** How Flan's rounds are presented to other mods' vehicles and armour. */
class ForeignTargetsTest
{
    @Test
    void roundsAreSortedByPenetration()
    {
        assertEquals(RoundClass.SMALL_ARMS, ForeignTargets.classify(8F, false, 20D, 100D));
        assertEquals(RoundClass.ARMOUR_PIERCING, ForeignTargets.classify(20F, false, 20D, 100D));
        assertEquals(RoundClass.ARMOUR_PIERCING, ForeignTargets.classify(99F, false, 20D, 100D));
        assertEquals(RoundClass.SHELL, ForeignTargets.classify(100F, false, 20D, 100D));
    }

    @Test
    void shapedChargesAreShellsOnceTheyPierceArmour()
    {
        assertEquals(RoundClass.SHELL, ForeignTargets.classify(60F, true, 20D, 100D));
        assertEquals(RoundClass.SMALL_ARMS, ForeignTargets.classify(5F, true, 20D, 100D));
    }

    @Test
    void unratedRoundsKeepTheirOwnDamageType()
    {
        assertNull(ForeignTargets.classify(0F, false, 20D, 100D));
        assertNull(ForeignTargets.classify(-1F, true, 20D, 100D));
        assertNull(ForeignTargets.classify(Float.NaN, false, 20D, 100D));
    }

    @Test
    void bulletResistanceOfBothModsReducesDamage()
    {
        assertEquals(10F, ForeignTargets.resisted(10F, 0D, 0D));
        assertEquals(5F, ForeignTargets.resisted(10F, 0.5D, 0D), 1.0E-5F);
        assertEquals(2F, ForeignTargets.resisted(10F, 0D, 1D), 1.0E-5F, "Superb Warfare stops four fifths at most");
        assertEquals(1F, ForeignTargets.resisted(10F, 0.5D, 1D), 1.0E-5F);
        assertEquals(10F, ForeignTargets.resisted(10F, Double.NaN, -3D));
        assertEquals(0F, ForeignTargets.resisted(10F, 7D, 0D));
    }

    @Test
    void mappedVehiclesAreStruckOnTheFaceTheRoundMeets()
    {
        ForeignMappings.VehicleProfile tank = new ForeignMappings.VehicleProfile(50000F, 600F, 80F, 40F, 30F, 20F);
        // Yaw 0 looks along +Z, so a round flying towards -Z strikes the front.
        assertEquals(EnumArmorFacing.FRONT, ForeignTargets.armorHit(tank, new Vec3(0D, 0D, -3D), 0F, 80D).facing());
        assertEquals(600F, ForeignTargets.armorHit(tank, new Vec3(0D, 0D, -3D), 0F, 80D).effectiveArmorMm(), 0.01F);
        assertEquals(EnumArmorFacing.REAR, ForeignTargets.armorHit(tank, new Vec3(0D, 0D, 3D), 0F, 80D).facing());
        assertEquals(EnumArmorFacing.TOP, ForeignTargets.armorHit(tank, new Vec3(0D, -1D, 0D), 0F, 80D).facing());
        assertEquals(80F, ForeignTargets.armorHit(tank, new Vec3(1D, 0D, 0D), 0F, 80D).effectiveArmorMm(), 0.01F);
        // Turned to face +X (yaw -90), the same round now strikes the rear.
        assertEquals(EnumArmorFacing.REAR, ForeignTargets.armorHit(tank, new Vec3(1D, 0D, 0D), -90F, 80D).facing());
    }

    @Test
    void obliqueHitsMeetMoreArmourUpToTheGrazingCap()
    {
        ForeignMappings.VehicleProfile tank = new ForeignMappings.VehicleProfile(50000F, 100F, 100F, 100F, 0F, 0F);
        float oblique = ForeignTargets.armorHit(tank, new Vec3(0.5D, 0D, -1D), 0F, 80D).effectiveArmorMm();
        assertEquals(100F / Math.cos(Math.atan(0.5D)), oblique, 0.05F);
        assertEquals(100F / Math.cos(Math.toRadians(10D)), ForeignTargets.armorHit(tank, new Vec3(0.5D, 0D, -1D), 0F, 10D).effectiveArmorMm(), 0.05F);
        assertFalse(ForeignTargets.armorHit(tank, new Vec3(0D, -1D, 0D), 0F, 80D).isArmoured());
    }
}
