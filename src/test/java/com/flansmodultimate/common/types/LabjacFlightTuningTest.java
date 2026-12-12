package com.flansmodultimate.common.types;

import com.flansmodultimate.common.driveables.physics.RealWorldVehicleSpec;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The Labjac flight keys our realistic flight model can read: control boosts, wing area and climb rate. */
class LabjacFlightTuningTest
{
    private static final IContentProvider PACK = new ContentPack("test", Path.of("build", "test-packs", "test"));

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    private static PlaneType plane(String... lines)
    {
        PlaneType type = new PlaneType();
        type.read(new TypeFile("testPlane", EnumType.PLANE, PACK, List.of(lines)));
        return type;
    }

    @Test
    void boostsScaleBothDirectionsOfTheirAxis()
    {
        PlaneType jet = plane("Driver 0 0 0", "LookUpSpeed 0.87", "LookDownSpeed 1", "RollLeftSpeed 1.58", "RollRightSpeed 1.58", "TurnLeftSpeed 1.8", "TurnRightSpeed 1.8",
            "pitchBoost 1.5", "rollBoost 2", "yawBoost 0.5");
        assertEquals(1.305F, jet.getLookUpModifier(), 1.0E-5F);
        assertEquals(1.5F, jet.getLookDownModifier(), 1.0E-5F);
        assertEquals(3.16F, jet.getRollLeftModifier(), 1.0E-5F);
        assertEquals(3.16F, jet.getRollRightModifier(), 1.0E-5F);
        assertEquals(0.9F, jet.getTurnLeftModifier(), 1.0E-5F);
        assertEquals(0.9F, jet.getTurnRightModifier(), 1.0E-5F);

        PlaneType plain = plane("Driver 0 0 0", "RollLeftSpeed 1.2", "rollBoost 0");
        assertEquals(1.2F, plain.getRollLeftModifier(), 1.0E-5F, "an unusable boost is ignored");
    }

    @Test
    void fixedWingAreaAndClimbRateFillTheRealWorldSpec()
    {
        RealWorldVehicleSpec.Aircraft jet = plane("Driver 0 0 0", "Mode Plane", "area 38 // wing", "climbRate 341").getRealWorldSpec().aircraft();
        assertEquals(38F, jet.wingAreaM2());
        assertEquals(341F, jet.climbRateMs());

        RealWorldVehicleSpec.Aircraft authored = plane("Driver 0 0 0", "area 38", "climbRate 341", "RealWingAreaM2 27.87", "RealClimbRateMs 254").getRealWorldSpec().aircraft();
        assertEquals(27.87F, authored.wingAreaM2(), "real-world and category values win");
        assertEquals(254F, authored.climbRateMs());

        RealWorldVehicleSpec.Aircraft vtolWithRotor = plane("Driver 0 0 0", "Mode VTOL", "area 38", "RealRotorDiameterM 11.6").getRealWorldSpec().aircraft();
        assertNull(vtolWithRotor.wingAreaM2(), "a rotor disc is the lifting surface");
    }

    @Test
    void maxGAndSonicBoomAreRead()
    {
        PlaneType plain = plane("Driver 0 0 0");
        assertEquals(6F, plain.overloadLimit(), "the fork's default without a known top speed");
        assertEquals("sonicboom", plain.getSonicBoomSound());
        PlaneType tuned = plane("Driver 0 0 0", "maxG 50", "sonicBoomSound jetBoom");
        assertEquals(50F, tuned.overloadLimit());
        assertEquals("jetboom", tuned.getSonicBoomSound(), "sound names register in lower case");
        assertEquals(6F, plane("Driver 0 0 0", "maxG 0").overloadLimit(), "an unusable limit keeps the default");
    }

    @Test
    void helicoptersIgnoreTheForksFixedWingKeys()
    {
        RealWorldVehicleSpec.Aircraft heli = plane("Driver 0 0 0", "Mode Heli", "area 168", "climbRate 8").getRealWorldSpec().aircraft();
        assertNull(heli.wingAreaM2());
        assertNull(heli.climbRateMs());
        assertTrue(plane("Driver 0 0 0", "Mode Heli").getRealWorldSpec().isEmpty());
    }
}
