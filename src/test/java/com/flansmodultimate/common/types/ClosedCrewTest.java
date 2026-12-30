package com.flansmodultimate.common.types;

import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Which crews count as sitting behind closed hatches. */
class ClosedCrewTest
{
    private static final IContentProvider PACK = new ContentPack("test", Path.of("build", "test-packs", "test"));

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void armorOnTopClosesAVehicle()
    {
        assertTrue(vehicle("ArmorTopMm 20").isClosedCrew());
        assertTrue(vehicle("ArmorTopMm 20", "TurretArmorTopMm 15").isClosedCrew());
        assertTrue(vehicle("TurretArmorTopMm 15").isClosedCrew());
    }

    @Test
    void vehiclesWithoutArmorOnTopAreOpen()
    {
        assertFalse(vehicle().isClosedCrew(), "a truck without any armor");
        assertFalse(vehicle("ArmorFrontMm 12", "ArmorTopMm 0").isClosedCrew(), "a half-track");
        assertFalse(vehicle("ArmorTopMm 19", "TurretArmorTopMm 0").isClosedCrew(), "a tank destroyer with an open turret");
        assertFalse(vehicle("ArmorTopMm 0", "TurretArmorTopMm 6").isClosedCrew(), "a pickup with a turret");
    }

    @ParameterizedTest
    @CsvSource({"1917, false", "1935-12, false", "~1929, false", "1936-01, true", "1944, true", "Future, true", "noSuchEra, true"})
    void aircraftGoByTheirAge(String date, boolean closed)
    {
        assertEquals(closed, plane("IssueDate " + date).isClosedCrew());
    }

    @Test
    void aircraftWithoutADateAreClosed()
    {
        assertTrue(plane().isClosedCrew());
    }

    @Test
    void mechasAreOpen()
    {
        assertFalse(mecha("ArmorTopMm 20").isClosedCrew());
    }

    @Test
    void theKeyDecidesOverEverythingElse()
    {
        assertFalse(vehicle("ArmorTopMm 20", "ClosedCrew false").isClosedCrew());
        assertTrue(vehicle("ClosedCrew true").isClosedCrew());
        assertFalse(plane("ClosedCrew False").isClosedCrew());
        assertTrue(plane("IssueDate 1917", "ClosedCrew True").isClosedCrew());
        assertTrue(mecha("ClosedCrew true").isClosedCrew());
    }

    private static VehicleType vehicle(String... lines)
    {
        return load(new VehicleType(), EnumType.VEHICLE, lines);
    }

    private static PlaneType plane(String... lines)
    {
        return load(new PlaneType(), EnumType.PLANE, lines);
    }

    private static MechaType mecha(String... lines)
    {
        return load(new MechaType(), EnumType.MECHA, lines);
    }

    private static <T extends DriveableType> T load(T type, EnumType kind, String... lines)
    {
        List<String> all = new ArrayList<>(List.of("ShortName testClosedCrew"));
        all.addAll(List.of(lines));
        type.load(new TypeFile("closedCrew", kind, PACK, all));
        return type;
    }
}
