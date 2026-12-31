package com.flansmodultimate.common.types;

import com.flansmodultimate.api.driveables.HoverManoeuvre;
import com.flansmodultimate.config.CommonConfigSnapshot;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PlaneTypeManoeuvreSoundTest
{
    private MockedStatic<ModCommonConfig> config;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @BeforeEach
    void configure()
    {
        CommonConfigSnapshot settings = mock(CommonConfigSnapshot.class);
        when(settings.planeSoundRange()).thenReturn(200F);
        config = mockStatic(ModCommonConfig.class, CALLS_REAL_METHODS);
        config.when(ModCommonConfig::get).thenReturn(settings);
    }

    @AfterEach
    void restore()
    {
        config.close();
    }

    @Test
    void anAircraftHasNoneUnlessItNamesThem()
    {
        PlaneType plane = read();
        for (HoverManoeuvre manoeuvre : HoverManoeuvre.values())
        {
            assertEquals("", plane.getManoeuvreSound(manoeuvre));
            assertEquals(plane.getEngineSoundRange(), plane.getManoeuvreSoundRange(manoeuvre));
        }
        assertEquals(15, plane.getLandingSoundHeight());
    }

    @Test
    void eachHasItsOwnSoundAndRange()
    {
        PlaneType plane = read("TakeoffSound up", "FlyAwaySound away", "ApproachSound near", "LandingSound down", "LandingSoundRange 90", "LandingSoundHeight 200");
        assertEquals("up", plane.getManoeuvreSound(HoverManoeuvre.TAKEOFF));
        assertEquals("away", plane.getManoeuvreSound(HoverManoeuvre.FLY_AWAY));
        assertEquals("near", plane.getManoeuvreSound(HoverManoeuvre.APPROACH));
        assertEquals("down", plane.getManoeuvreSound(HoverManoeuvre.LANDING));
        assertEquals(90F, plane.getManoeuvreSoundRange(HoverManoeuvre.LANDING));
        assertEquals(plane.getEngineSoundRange(), plane.getManoeuvreSoundRange(HoverManoeuvre.TAKEOFF));
        assertEquals(PlaneType.MAX_LANDING_SOUND_HEIGHT, plane.getLandingSoundHeight());
    }

    @Test
    void anAircraftIsHeardPassingWithoutHovering()
    {
        assertEquals("", read().getFlybySound());
        PlaneType plane = read("HasHover False", "FlybySound past", "FlybySoundRange 120", "FlybySoundMinSpeed 300");
        assertEquals("past", plane.getFlybySound());
        assertEquals(120F, plane.getFlybySoundRange());
        assertEquals(300F, plane.getFlybySoundMinSpeed());
        PlaneType plain = read("FlybySound past", "FlybySoundMinSpeed -5");
        assertEquals(plain.getEngineSoundRange(), plain.getFlybySoundRange());
        assertEquals(150F, plain.getFlybySoundMinSpeed());
    }

    private static PlaneType read(String... lines)
    {
        List<String> definition = new ArrayList<>(List.of("ShortName ship", "Driver 0 0 0", "HasHover True"));
        definition.addAll(List.of(lines));
        PlaneType type = new PlaneType();
        type.read(new TypeFile("ship", EnumType.PLANE, new ContentPack("test", Path.of("build", "test-packs", "test")), definition));
        return type;
    }
}
