package com.flansmodultimate.common;

import com.flansmodultimate.common.ForeignTargets.RoundClass;
import com.flansmodultimate.common.driveables.armor.ArmorPlate;
import com.flansmodultimate.common.driveables.armor.EnumArmorFacing;
import com.flansmodultimate.config.ForeignMappings;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

/** How Flan's rounds are presented to other mods' vehicles and armour. */
class ForeignTargetsTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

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
        ForeignMappings.VehicleProfile tank = new ForeignMappings.VehicleProfile(50000F, new ForeignMappings.Armor(600F, 80F, 40F, 30F, 20F), new ForeignMappings.Armor(900F, 300F, 60F, 40F, 0F));
        // Yaw 0 looks along +Z, so a round flying towards -Z strikes the front.
        assertEquals(EnumArmorFacing.FRONT, ForeignTargets.armorHit(tank, new Vec3(0D, 0D, -3D), 0F, 80D, false).facing());
        assertEquals(600F, ForeignTargets.armorHit(tank, new Vec3(0D, 0D, -3D), 0F, 80D, false).effectiveArmorMm(), 0.01F);
        assertEquals(EnumArmorFacing.REAR, ForeignTargets.armorHit(tank, new Vec3(0D, 0D, 3D), 0F, 80D, false).facing());
        assertEquals(EnumArmorFacing.TOP, ForeignTargets.armorHit(tank, new Vec3(0D, -1D, 0D), 0F, 80D, false).facing());
        assertEquals(80F, ForeignTargets.armorHit(tank, new Vec3(1D, 0D, 0D), 0F, 80D, false).effectiveArmorMm(), 0.01F);
        // Turned to face +X (yaw -90), the same round now strikes the rear.
        assertEquals(EnumArmorFacing.REAR, ForeignTargets.armorHit(tank, new Vec3(1D, 0D, 0D), -90F, 80D, false).facing());
    }

    @Test
    void obliqueHitsMeetMoreArmourUpToTheGrazingCap()
    {
        ForeignMappings.VehicleProfile tank = new ForeignMappings.VehicleProfile(50000F, new ForeignMappings.Armor(100F, 100F, 100F, 0F, 0F), null);
        float oblique = ForeignTargets.armorHit(tank, new Vec3(0.5D, 0D, -1D), 0F, 80D, false).effectiveArmorMm();
        assertEquals(100F / Math.cos(Math.atan(0.5D)), oblique, 0.05F);
        assertEquals(100F / Math.cos(Math.toRadians(10D)), ForeignTargets.armorHit(tank, new Vec3(0.5D, 0D, -1D), 0F, 10D, false).effectiveArmorMm(), 0.05F);
        assertFalse(ForeignTargets.armorHit(tank, new Vec3(0D, -1D, 0D), 0F, 80D, false).isArmoured());
    }

    @Test
    void aSlopedPlateIsThickerAlongTheLineOfFire()
    {
        ArmorPlate glacis = new ArmorPlate(50F, 60F);
        ForeignMappings.Armor hull = new ForeignMappings.Armor(glacis, ArmorPlate.UNARMOURED, glacis, ArmorPlate.UNARMOURED, ArmorPlate.UNARMOURED);
        ForeignMappings.VehicleProfile tank = new ForeignMappings.VehicleProfile(30000F, hull, null);
        assertEquals(100F, ForeignTargets.armorHit(tank, new Vec3(0D, 0D, -3D), 0F, 80D, false).effectiveArmorMm(), 0.05F);
        assertEquals(100F, ForeignTargets.armorHit(tank, new Vec3(0D, 0D, 3D), 0F, 80D, false).effectiveArmorMm(), 0.05F);
        assertEquals(50F, ForeignTargets.armorHit(tank, new Vec3(0D, 0D, -3D), 0F, 0D, false).effectiveArmorMm(), 0.05F, "a blast works on the plate itself");
    }

    @Test
    void theUpperPartOfAMappedVehicleIsItsTurret()
    {
        ForeignMappings.VehicleProfile tank = new ForeignMappings.VehicleProfile(50000F, new ForeignMappings.Armor(600F, 80F, 40F, 30F, 20F), new ForeignMappings.Armor(900F, 300F, 60F, 40F, 0F));
        ForeignMappings.VehicleProfile carrier = new ForeignMappings.VehicleProfile(12000F, new ForeignMappings.Armor(20F, 10F, 10F, 6F, 6F), null);
        assertFalse(ForeignTargets.onTurret(64D, 2D, 64.5D));
        assertTrue(ForeignTargets.onTurret(64D, 2D, 65.4D));
        assertFalse(ForeignTargets.onTurret(64D, 0D, 65D));
        assertEquals(900F, ForeignTargets.armorHit(tank, new Vec3(0D, 0D, -3D), 0F, 80D, true).effectiveArmorMm(), 0.01F);
        assertEquals(20F, ForeignTargets.armorHit(carrier, new Vec3(0D, 0D, -3D), 0F, 80D, true).effectiveArmorMm(), 0.01F, "a vehicle without turret armour is hull all over");
        assertEquals(20F, tank.armorMm(EnumArmorFacing.BOTTOM, true));
    }
}
