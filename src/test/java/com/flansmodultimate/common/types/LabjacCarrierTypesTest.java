package com.flansmodultimate.common.types;

import com.flansmodultimate.common.driveables.CarrierDocking;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The Labjac carrier keys, through the real parser, as the Tyrants and Plebeians ships and aircraft author them. */
class LabjacCarrierTypesTest
{
    private static final IContentProvider PACK = new ContentPack("test", Path.of("build", "test-packs", "test"));

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void aCarrierDeclaresItsDeckSpotsAndWeightLimit()
    {
        VehicleType type = new VehicleType();
        type.read(new TypeFile("testCarrier", EnumType.VEHICLE, PACK, List.of("Driver 82 107 49", "Passengers 3", "Passenger 1 0 55 -12 deck", "Passenger 2 150 55 -6 deck",
            "Passenger 3 300 55 0 deck", "carrier 1 true", "helipad 2 true", "hardpoint 3 true", "weightLimit 5001")));
        assertTrue(type.getSeat(1).isCarrierSpot());
        assertTrue(type.getSeat(2).isHelipad());
        assertTrue(type.getSeat(3).isHardpoint());
        assertFalse(CarrierDocking.isSpot(type.getSeat(0)), "the driver seat stays a seat");
        assertEquals(3, type.countAircraftSpots());
        assertEquals(5001, type.getWeightLimit());
    }

    @Test
    void aShipWithoutAWeightLimitTakesTheForksFiveTonnes()
    {
        VehicleType type = new VehicleType();
        type.read(new TypeFile("testDestroyer", EnumType.VEHICLE, PACK, List.of("Driver 0 0 0", "Passengers 1", "Passenger 1 0 0 0 core", "helipad 1 true")));
        assertEquals(CarrierDocking.DEFAULT_WEIGHT_LIMIT, type.getWeightLimit());
        assertEquals(1, type.countAircraftSpots());
    }

    @Test
    void aCarrierAircraftCarriesItsMassAndCapabilities()
    {
        PlaneType type = new PlaneType();
        type.read(new TypeFile("testPlane", EnumType.PLANE, PACK, List.of("Driver 0 0 0", "mass 350", "carrierLandable true")));
        CarrierDocking.Aircraft traits = type.getDockingTraits();
        assertEquals(350F, traits.mass());
        assertTrue(traits.carrierLandable());
        assertFalse(traits.helipadLandable());
        assertTrue(traits.dockable());
    }

    @Test
    void helicoptersAndParasitesAreDockableAndUnauthoredMassIsTheForksFourTonnes()
    {
        PlaneType helicopter = new PlaneType();
        helicopter.read(new TypeFile("testHeli", EnumType.PLANE, PACK, List.of("Driver 0 0 0", "Mode Heli", "helipadLandable true")));
        assertTrue(helicopter.getDockingTraits().helipadLandable());
        assertEquals(CarrierDocking.DEFAULT_AIRCRAFT_MASS, helicopter.getDockingTraits().mass());

        PlaneType parasite = new PlaneType();
        parasite.read(new TypeFile("testGoblin", EnumType.PLANE, PACK, List.of("Driver 0 0 0", "parasitePlane true")));
        assertTrue(parasite.getDockingTraits().parasite());
        assertTrue(parasite.getDockingTraits().dockable());

        PlaneType landPlane = new PlaneType();
        landPlane.read(new TypeFile("testBomber", EnumType.PLANE, PACK, List.of("Driver 0 0 0")));
        assertFalse(landPlane.getDockingTraits().dockable());
    }
}
