package com.flansmodultimate.common.types;

import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The Labjac launch delay, pilot-aimed bank, munition sound and bulletproof grenade keys. */
class LabjacLaunchKeysTest
{
    private static final IContentProvider PACK = new ContentPack("test", Path.of("build", "test-packs", "test"));

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void readsTheLaunchDelayOfEachBank()
    {
        VehicleType plain = load(new VehicleType(), EnumType.VEHICLE);
        assertEquals(0, plain.launchDelay(false));
        assertEquals(0, plain.launchDelay(true));
        VehicleType shared = load(new VehicleType(), EnumType.VEHICLE, "LaunchDelay 20", "LaunchDelaySecondary 14");
        assertEquals(20, shared.launchDelay(false));
        assertEquals(14, shared.launchDelay(true));
        assertEquals(0, load(new VehicleType(), EnumType.VEHICLE, "LaunchDelayPrimary -5").launchDelay(false));
    }

    @Test
    void onlyTheNamedBankFollowsThePilotsEyes()
    {
        PlaneType spotter = load(new PlaneType(), EnumType.PLANE, "planeCoaxSecondary true");
        assertFalse(spotter.isPilotAimed(false));
        assertTrue(spotter.isPilotAimed(true));
    }

    @Test
    void readsTheSoundOfARoundOnItsWay()
    {
        BulletType plain = load(new BulletType(), EnumType.BULLET);
        assertEquals("", plain.getFlightSound());
        assertEquals("", load(new BulletType(), EnumType.BULLET, "Noise None").getFlightSound());
        BulletType drone = load(new BulletType(), EnumType.BULLET, "Noise DroneFly", "NoiseLength 60");
        assertEquals("dronefly", drone.getFlightSound().toLowerCase(java.util.Locale.ROOT));
        assertEquals(60, drone.getFlightSoundLength());
        assertEquals(1, load(new BulletType(), EnumType.BULLET, "NoiseLength 0").getFlightSoundLength());
    }

    @Test
    void readsBulletProofGrenades()
    {
        assertFalse(load(new GrenadeType(), EnumType.GRENADE).isBulletProof());
        assertTrue(load(new GrenadeType(), EnumType.GRENADE, "BulletProof true").isBulletProof());
    }

    private static <T extends InfoType> T load(T type, EnumType kind, String... lines)
    {
        List<String> all = new ArrayList<>(List.of("ShortName testLaunch"));
        all.addAll(List.of(lines));
        type.load(new TypeFile("launch", kind, PACK, all));
        return type;
    }
}
