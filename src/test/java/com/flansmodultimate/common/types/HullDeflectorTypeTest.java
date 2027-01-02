package com.flansmodultimate.common.types;

import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.content.IContentProvider;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HullDeflectorTypeTest
{
    private static final IContentProvider PACK = new ContentPack("test", Path.of("build", "test-packs", "hull-deflector"));

    @Test
    void onlyAShareOrAStrengthGivesAShield()
    {
        assertNull(shield());
        assertNull(shield("DeflectorRegions 4", "DeflectorRechargeTime 30"));
        assertNull(shield("DeflectorShare 0"));
        assertNotNull(shield("DeflectorShare 2"));
        assertNotNull(shield("DeflectorStrength 500"));
    }

    @Test
    void theStrengthIsSharedByTheSides()
    {
        assertEquals(500F, shield("DeflectorShare 2", "DeflectorRegions 4").regionStrength(1000F), 0.01F);
        assertEquals(300F, shield("DeflectorShare 2", "DeflectorStrength 600", "DeflectorRegions 2").regionStrength(1000F), 0.01F, "The strength in hit points wins");
    }

    @Test
    void theKeysOfACapitalShipAreRead()
    {
        HullDeflectorType shield = shield("DeflectorShare 2", "DeflectorRegions 4", "DeflectorRechargeTime 200", "DeflectorSolidShare 0.25", "DeflectorGenerators leftWing rightWing",
            "DeflectorColor 1 0 0");
        assertEquals(4, shield.getRegions());
        assertEquals(4000F, shield.rechargeTicks(), 0.01F);
        assertEquals(0.25F, shield.getSolidShare());
        assertEquals(List.of(EnumDriveablePart.LEFT_WING, EnumDriveablePart.RIGHT_WING), shield.getGenerators());
        assertEquals(0xFF0000, shield.getColour());
    }

    @Test
    void brokenValuesKeepTheDefaults()
    {
        HullDeflectorType shield = shield("DeflectorShare 1", "DeflectorRegions 3", "DeflectorSolidShare 7");
        assertEquals(1, shield.getRegions());
        assertEquals(1F, shield.getSolidShare());
    }

    @Test
    void roundsTellWhatTheyDoToAShield()
    {
        BulletType plain = bullet("Damage 10");
        assertEquals(1F, plain.getDeflectorDamageMultiplier());
        assertEquals(0F, plain.getDeflectorDamage());
        assertEquals(0F, plain.getDeflectorPierce());
        assertTrue(plain.isEnergyBolt());

        BulletType ion = bullet("Damage 0", "DeflectorDamage 3000", "DeflectorDamageMultiplier 2", "DeflectorPierce 0.5");
        assertEquals(3000F, ion.getDeflectorDamage());
        assertEquals(2F, ion.getDeflectorDamageMultiplier());
        assertEquals(0.5F, ion.getDeflectorPierce());
        assertFalse(bullet("Mass 6800").isEnergyBolt(), "A shell with a mass is solid");
    }

    private static HullDeflectorType shield(String... lines)
    {
        return HullDeflectorType.read(new TypeFile("testShip", EnumType.PLANE, PACK, List.of(lines)));
    }

    private static BulletType bullet(String... lines)
    {
        BulletType type = new BulletType();
        type.read(new TypeFile("testBullet", EnumType.BULLET, PACK, List.of(lines)));
        return type;
    }
}
