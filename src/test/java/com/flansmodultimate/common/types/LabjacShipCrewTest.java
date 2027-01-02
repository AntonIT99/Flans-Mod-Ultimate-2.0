package com.flansmodultimate.common.types;

import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** The Labjac ship crew keys. */
class LabjacShipCrewTest
{
    private static final IContentProvider PACK = new ContentPack("test", Path.of("build", "test-packs", "test"));
    private static final String BOW = "SetupCrewedPart bow 2000 0 0 0 16 16 16 5 160";
    private static final String STERN = "SetuCrewedpPart stern 1000 0 0 0 16 16 16 5 70";
    private static final String CORE = "SetupPart core 5000 0 0 0 16 16 16";

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void aShipReadsItsCrewFromTheCrewedParts()
    {
        VehicleType ship = vehicle("EpicShip true", BOW, STERN, CORE, "damageVsCrew 0.05");
        assertEquals(Map.of(EnumDriveablePart.BOW, 160, EnumDriveablePart.STERN, 70), ship.getCrewComplements());
        assertEquals(100F, ship.crewLossOverHealth(EnumDriveablePart.BOW), 0.001F);
        assertEquals(1000F, vehicle("EpicShip true", BOW).crewLossOverHealth(EnumDriveablePart.BOW), 0.001F, "half a man per point when not authored");
    }

    @Test
    void onlyShipsAndCrewDrivenMachinesHaveACrew()
    {
        assertTrue(vehicle(BOW).getCrewComplements().isEmpty());
        assertTrue(vehicle("EpicShip true", "mobileInfantry true", BOW).getCrewComplements().isEmpty());
        assertTrue(vehicle("EpicShip true", CORE).getCrewComplements().isEmpty());
        assertEquals(1, vehicle("crewEngine true", BOW).getCrewComplements().size());
    }

    @Test
    void shipsAndSubmarinesSinkWhenTheirHullBreaksAndAListIsOptional()
    {
        assertTrue(vehicle("EpicShip true").isSinkable());
        assertTrue(vehicle("CanDive true").isSinkable());
        assertFalse(vehicle(BOW).isSinkable());
        assertFalse(vehicle("EpicShip true").isFloodingList());
        assertTrue(vehicle("EpicShip true", "FloodingList true").isFloodingList());
    }

    private static VehicleType vehicle(String... lines)
    {
        List<String> all = new ArrayList<>(List.of("ShortName testCrew"));
        all.addAll(List.of(lines));
        VehicleType type = new VehicleType();
        type.load(new TypeFile("ship", EnumType.VEHICLE, PACK, all));
        return type;
    }
}
