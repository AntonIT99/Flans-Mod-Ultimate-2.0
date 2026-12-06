package com.flansmodultimate.common.types;

import com.flansmodultimate.common.guns.RotorcraftDroneTuning;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The Labjac drone munition keys, through the real parser, as TaP's TPV drones and the fork's rotorcraft drones author them. */
class DroneMunitionTypesTest
{
    private static final IContentProvider PACK = new ContentPack("test", Path.of("build", "test-packs", "test"));

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    private static BulletType bullet(String... lines)
    {
        BulletType type = new BulletType();
        type.read(new TypeFile("testDrone", EnumType.BULLET, PACK, List.of(lines)));
        return type;
    }

    @Test
    void tapsTpvDroneIsAManuallyGuidedTpvDroneThatDropsItsWarhead()
    {
        BulletType type = bullet("ShortName TPVdrone", "FallSpeed 0", "ManualGuidance True", "GuidedTurnRadius 50", "TVguided true", "TPVdrone true", "canDroneDrop true",
            "Submunition RPGDrone", "NumSubmunitions 1", "droneSpeed 1", "DroneDropped true");
        assertTrue(type.isTpvDrone());
        assertTrue(type.isCanDroneDrop());
        assertEquals(1F, type.getDroneSpeed());
        assertNull(type.getRotorcraftDrone());
        assertTrue(type.isDroneMunition());
        assertTrue(type.isManualGuidance());
    }

    @Test
    void roundsAreNoDroneMunitionsByDefault()
    {
        BulletType type = bullet("ShortName plain");
        assertFalse(type.isTpvDrone());
        assertFalse(type.isCanDroneDrop());
        assertNull(type.getRotorcraftDrone());
        assertFalse(type.isDroneMunition());
    }

    @Test
    void aRotorcraftDroneTakesTheForksDefaultsAndLimits()
    {
        RotorcraftDroneTuning defaults = bullet("ShortName quad", "RotorcraftDrone true").getRotorcraftDrone();
        assertNotNull(defaults, "RotorcraftDrone is the fork's short form of RotorcraftDroneFlight");
        assertEquals(1.944444F, defaults.getMaxHorizontalSpeed(), 1.0E-6F);
        assertEquals(15, defaults.getControllerGraceTicks());
        assertEquals(RotorcraftDroneTuning.LossBehavior.DESCEND, defaults.getLossBehavior());

        RotorcraftDroneTuning tuned = bullet("ShortName quad", "RotorcraftDroneFlight true", "DroneMaxHorizontalSpeed 20", "DroneGravity -1", "DroneMaxPitch 45",
            "DroneControllerGraceTicks 500", "DroneControllerLossSelfDestructTicks 0", "DroneControllerLossBehavior SelfDestruct", "DroneSideDrag 0.5").getRotorcraftDrone();
        assertNotNull(tuned);
        assertEquals(8F, tuned.getMaxHorizontalSpeed());
        assertEquals(0F, tuned.getGravity());
        assertEquals(45F, tuned.getMaxPitch());
        assertEquals(200, tuned.getControllerGraceTicks());
        assertEquals(1, tuned.getLossSelfDestructTicks());
        assertEquals(RotorcraftDroneTuning.LossBehavior.SELF_DESTRUCT, tuned.getLossBehavior());
        assertEquals(RotorcraftDroneTuning.LossBehavior.BALLISTIC, bullet("ShortName quad", "RotorcraftDrone true", "DroneControllerLossBehavior ballistic").getRotorcraftDrone().getLossBehavior());
        assertEquals(RotorcraftDroneTuning.LossBehavior.DESCEND, bullet("ShortName quad", "RotorcraftDrone true", "DroneControllerLossBehavior hover").getRotorcraftDrone().getLossBehavior(),
            "the fork keeps its default for a behaviour it does not know");
    }
}
