package com.flansmodultimate.common.types;

import com.flansmodultimate.common.guns.FlyOverTopAttack;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The Labjac energy blade, ramming ship, airship, fly-over top attack and smoke grenade keys. */
class LabjacBladesAndShipsTest
{
    private static final IContentProvider PACK = new ContentPack("test", Path.of("build", "test-packs", "test"));

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void anEnergyBladeFrightensNobodyItMisses()
    {
        BulletType plain = bullet();
        assertFalse(plain.isSwordEnergy());
        assertTrue(plain.getSuppression() > 0F);
        BulletType blade = bullet("SwordEnergy true", "Suppression 20");
        assertTrue(blade.isSwordEnergy());
        assertEquals(0F, blade.getSuppression());
    }

    @Test
    void onlyAnOperatorGuidedMissileFliesOver()
    {
        assertNull(bullet("FlyOverTopAttack true").getFlyOverTopAttack());
        assertNull(bullet("ManualGuidance true").getFlyOverTopAttack());
        assertNull(bullet("ManualGuidance true", "TVguided true", "FlyOverTopAttack true").getFlyOverTopAttack());
        assertEquals(new FlyOverTopAttack(35F, 3F, 3.5F, 1.5F, 0.12F), bullet("ManualGuidance true", "FlyOverTopAttack true").getFlyOverTopAttack());
        assertEquals(new FlyOverTopAttack(40F, 2F, 4F, 1.25F, 0.1F), bullet("EnableSACLOS true", "FlyOverTopAttack true", "FlyOverTopAttackAcquireRange 40", "FlyOverTopAttackCorridor 2",
            "FlyOverTopAttackClearance 4", "FlyOverTopAttackDetonationWindow 1.25", "FlyOverTopAttackTurnRate 0.10").getFlyOverTopAttack());
    }

    @Test
    void readsTheVehicleKeys()
    {
        VehicleType plain = vehicle();
        assertFalse(plain.isAirship() || plain.isNeedsThrottle() || plain.isCanStab());
        assertEquals(269F, plain.getMaxAltitude());
        VehicleType ship = vehicle("airship true", "maxAltitude 300", "needsThrottle True", "canStab true");
        assertTrue(ship.isAirship() && ship.isNeedsThrottle() && ship.isCanStab());
        assertEquals(300F, ship.getMaxAltitude());
    }

    @Test
    void readsTheSmokeBurst()
    {
        GrenadeType smoke = new GrenadeType();
        smoke.load(new TypeFile("smoke", EnumType.GRENADE, PACK, List.of("ShortName testSmokerino", "smokerino true")));
        assertTrue(smoke.isSmokerino());
        assertFalse(new GrenadeType().isSmokerino());
    }

    private static BulletType bullet(String... lines)
    {
        BulletType type = new BulletType();
        type.load(new TypeFile("blade", EnumType.BULLET, PACK, withName("testBlade", lines)));
        return type;
    }

    private static VehicleType vehicle(String... lines)
    {
        VehicleType type = new VehicleType();
        type.load(new TypeFile("ship", EnumType.VEHICLE, PACK, withName("testShip", lines)));
        return type;
    }

    private static List<String> withName(String name, String... lines)
    {
        List<String> all = new ArrayList<>(List.of("ShortName " + name));
        all.addAll(List.of(lines));
        return all;
    }
}
