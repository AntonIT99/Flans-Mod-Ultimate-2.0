package com.flansmodultimate.common.driveables.damage;

import com.flansmodultimate.common.driveables.DriveablePart;
import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.driveables.collision.CollisionBox;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.common.types.VehicleType;
import com.flansmodultimate.content.ContentPack;
import org.junit.jupiter.api.Test;

import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class AmmoRackCookOffTest
{
    private static final ContentPack PACK = new ContentPack("test", Path.of("build", "test-packs", "ammo-rack"));

    @Test
    void burnsThePartDownOverTwiceTheCookTime()
    {
        // 40 pulses of five ticks: ten seconds for a five-second cook time
        assertEquals(10F, AmmoRackCookOff.damagePerPulse(400F, 5F));
        assertEquals(1F, AmmoRackCookOff.damagePerPulse(2F, 10F));
        assertEquals(AmmoRackCookOff.damagePerPulse(400F, 0.25F), AmmoRackCookOff.damagePerPulse(400F, Float.NaN));
    }

    @Test
    void destroyedRackBurnsTheCoreBeforeTheTurret()
    {
        Map<EnumDriveablePart, DriveablePart> parts = new EnumMap<>(EnumDriveablePart.class);
        parts.put(EnumDriveablePart.CORE, part(EnumDriveablePart.CORE, 200F));
        parts.put(EnumDriveablePart.TURRET, part(EnumDriveablePart.TURRET, 100F));
        DriveablePart hullRack = part(EnumDriveablePart.WEAK_SPOT_2, 15F);
        DriveablePart turretRack = part(EnumDriveablePart.TURRET_WEAK, 15F);
        parts.put(EnumDriveablePart.WEAK_SPOT_2, hullRack);
        parts.put(EnumDriveablePart.TURRET_WEAK, turretRack);
        assertNull(AmmoRackCookOff.burningPart(parts, false, true, null));

        turretRack.damage(15F, false);
        assertEquals(EnumDriveablePart.TURRET, AmmoRackCookOff.burningPart(parts, false, true, null));
        hullRack.damage(15F, false);
        assertEquals(EnumDriveablePart.CORE, AmmoRackCookOff.burningPart(parts, false, true, null));

        parts.get(EnumDriveablePart.CORE).damage(200F, false);
        assertEquals(EnumDriveablePart.TURRET, AmmoRackCookOff.burningPart(parts, false, true, null));
        parts.get(EnumDriveablePart.TURRET).damage(100F, false);
        assertNull(AmmoRackCookOff.burningPart(parts, false, true, null));
        assertNull(AmmoRackCookOff.burningPart(null, true, true, null));
    }

    @Test
    void anEmptyRackDoesNotBurnButALostTurretStillDoes()
    {
        Map<EnumDriveablePart, DriveablePart> parts = new EnumMap<>(EnumDriveablePart.class);
        parts.put(EnumDriveablePart.CORE, part(EnumDriveablePart.CORE, 200F));
        parts.put(EnumDriveablePart.TURRET, part(EnumDriveablePart.TURRET, 100F));
        parts.put(EnumDriveablePart.WEAK_SPOT, part(EnumDriveablePart.WEAK_SPOT, 15F));
        parts.get(EnumDriveablePart.WEAK_SPOT).damage(15F, false);
        assertNull(AmmoRackCookOff.burningPart(parts, true, false, null));
        assertNull(AmmoRackCookOff.burningPart(parts, true, false, EnumDriveablePart.TURRET));

        parts.get(EnumDriveablePart.TURRET).damage(100F, false);
        assertEquals(EnumDriveablePart.CORE, AmmoRackCookOff.burningPart(parts, true, false, null));
    }

    @Test
    void ammunitionSetOffByAHitBurnsThePartItIsIn()
    {
        Map<EnumDriveablePart, DriveablePart> parts = new EnumMap<>(EnumDriveablePart.class);
        parts.put(EnumDriveablePart.CORE, part(EnumDriveablePart.CORE, 200F));
        assertNull(AmmoRackCookOff.burningPart(parts, false, true, EnumDriveablePart.TURRET), "there is no turret to burn");
        parts.put(EnumDriveablePart.TURRET, part(EnumDriveablePart.TURRET, 100F));
        assertEquals(EnumDriveablePart.TURRET, AmmoRackCookOff.burningPart(parts, false, true, EnumDriveablePart.TURRET));
        assertEquals(EnumDriveablePart.CORE, AmmoRackCookOff.burningPart(parts, false, true, EnumDriveablePart.CORE));
    }

    @Test
    void aLostTurretBurnsTheHullOfAVehicleThatNeedsIt()
    {
        Map<EnumDriveablePart, DriveablePart> parts = new EnumMap<>(EnumDriveablePart.class);
        DriveablePart core = part(EnumDriveablePart.CORE, 200F);
        DriveablePart turret = part(EnumDriveablePart.TURRET, 100F);
        parts.put(EnumDriveablePart.CORE, core);
        assertNull(AmmoRackCookOff.burningPart(parts, true, true, null), "a vehicle without a turret has none to lose");
        parts.put(EnumDriveablePart.TURRET, part(EnumDriveablePart.TURRET, 0F));
        assertNull(AmmoRackCookOff.burningPart(parts, true, true, null), "nor has one whose turret has no health");

        parts.put(EnumDriveablePart.TURRET, turret);
        turret.damage(99F, false);
        assertNull(AmmoRackCookOff.burningPart(parts, true, true, null));
        turret.damage(1F, false);
        assertEquals(EnumDriveablePart.CORE, AmmoRackCookOff.burningPart(parts, true, true, null));
        assertNull(AmmoRackCookOff.burningPart(parts, false, true, null));

        core.damage(200F, false);
        assertNull(AmmoRackCookOff.burningPart(parts, true, true, null));
    }

    @Test
    void needsItsTurretByDefaultOnlyWithTheForksDamageModel()
    {
        assertFalse(read("SetupPart core 100 0 0 0 1 1 1", "SetupPart turret 100 0 0 0 1 1 1").isNeedsTurret(), "other packs keep their behaviour");
        assertTrue(read("SetupArmoredPart turret 100 0 0 0 1 1 1 50").isNeedsTurret());
        assertTrue(read("SetupCompositeArmoredPart turret 100 0 0 0 1 1 1 50 80").isNeedsTurret());
        assertTrue(read("SetupPart weakSpot2 15 0 0 0 1 1 1").isNeedsTurret());
        assertTrue(read("WeakspotCookTime 4").isNeedsTurret());

        assertTrue(read("needsTurret true").isNeedsTurret());
        assertFalse(read("WeakspotCookTime 4", "needsTurret false").isNeedsTurret());
        assertFalse(read("WeakspotCookTime 4", "EpicShip true").isNeedsTurret(), "a ship outlives its turrets");
    }

    @Test
    void theFireColumnCanBeSwitchedOff()
    {
        assertTrue(read().isFancyAmmoRackCookoff());
        assertFalse(read("fancyAmmoRackCookoff false").isFancyAmmoRackCookoff());
    }

    @Test
    void theFireColumnRisesWithinItsSpread()
    {
        RandomSource random = RandomSource.create(7L);
        for (int piece = 0; piece < 200; piece++)
        {
            Vec3 velocity = AmmoRackFlames.velocity(random, 0.5D, 3D);
            assertTrue(Math.abs(velocity.x) <= 0.5D && Math.abs(velocity.z) <= 0.5D);
            assertTrue(velocity.y >= 0D && velocity.y <= 3D);
        }
    }

    @Test
    void readsWeakspotCookTime()
    {
        VehicleType defaults = new VehicleType();
        defaults.load(new TypeFile("rackDefault", EnumType.VEHICLE, PACK, List.of("ShortName rackDefault")));
        assertEquals(3F, defaults.getWeakspotCookTime());
        assertFalse(defaults.isTurretStabilization());

        VehicleType tuned = new VehicleType();
        tuned.load(new TypeFile("rackTuned", EnumType.VEHICLE, PACK, List.of("ShortName rackTuned", "WeakspotCookTime 10", "TurretStabilization True")));
        assertEquals(10F, tuned.getWeakspotCookTime());
        assertTrue(tuned.isTurretStabilization());
    }

    private static VehicleType read(String... lines)
    {
        List<String> definition = new ArrayList<>(List.of("ShortName rackTest"));
        definition.addAll(List.of(lines));
        VehicleType type = new VehicleType();
        type.load(new TypeFile("rackTest", EnumType.VEHICLE, PACK, definition));
        return type;
    }

    private static DriveablePart part(EnumDriveablePart type, float health)
    {
        return new DriveablePart(type, new CollisionBox(health, 0F, 0F, 0F, 1F, 1F, 1F));
    }
}
