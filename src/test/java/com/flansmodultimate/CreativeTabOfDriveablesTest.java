package com.flansmodultimate;

import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.PlaneType;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.content.ContentPack;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Every plane is in exactly one of the tabs for driveables. */
class CreativeTabOfDriveablesTest
{
    @ParameterizedTest
    @CsvSource({"Name Jet, planes", "CanReachOrbit True, spaceships", "CanReachOrbit True;CanClimbToOrbit False, planes",
        "CanReachOrbit True;CanClimbToOrbit False;HyperdriveClass 1, spaceships", "EpicShip True, ships", "CanReachOrbit True;EpicShip True, spaceships"})
    void aPlaneIsInOneTab(String lines, String tab)
    {
        PlaneType plane = read(lines.split(";"));
        List<String> tabs = Stream.of(FlansModCreativeTabs.TAB_PLANES, FlansModCreativeTabs.TAB_SPACESHIPS, FlansModCreativeTabs.TAB_SHIPS)
            .filter(name -> FlansModCreativeTabs.belongsInTab(name, plane)).toList();
        assertEquals(List.of(tab), tabs);
    }

    private static PlaneType read(String... lines)
    {
        List<String> definition = Stream.concat(Stream.of("ShortName plane", "Driver 0 0 0"), Stream.of(lines)).toList();
        PlaneType type = new PlaneType();
        type.load(new TypeFile("plane", EnumType.PLANE, new ContentPack("test", Path.of("build", "test-packs", "test")), definition));
        return type;
    }
}
