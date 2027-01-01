package com.flansmodultimate.common.types;

import com.flansmodultimate.common.teams.editor.EditedPlayerClass;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class PlayerClassMountTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    private static PlayerClass read(String... lines)
    {
        PlayerClass type = new PlayerClass();
        type.read(new TypeFile("testClass", EnumType.PLAYER_CLASS, new ContentPack("test", Path.of("build", "test-packs", "mounts")), List.of(lines)));
        return type;
    }

    @Test
    void aClassNamesTheVehicleItArrivesIn()
    {
        PlaneType plane = mock(PlaneType.class);
        when(plane.getShortName()).thenReturn("testmount");
        PlayerClass rider = read("ShortName rider", "Mount TestMount");
        try (MockedStatic<InfoType> types = mockStatic(InfoType.class))
        {
            types.when(() -> InfoType.getInfoType(eq("TestMount"), any())).thenReturn(plane);
            assertEquals(Optional.of("testmount"), rider.getMount());
            assertSame(plane, rider.getMountType().orElseThrow());
            assertSame(plane, new EditedPlayerClass("custom:edited", rider, new JsonObject()).getMountType().orElseThrow());
            assertTrue(new EditedPlayerClass("custom:new", null, new JsonObject()).getMountType().isEmpty());
        }
    }

    @Test
    void aClassWithoutAVehicleOrWithSomethingElseStaysOnFoot()
    {
        assertTrue(read("ShortName foot").getMount().isEmpty());
        PlayerClass wrong = read("ShortName wrong", "Mount testgun");
        GunType gun = mock(GunType.class);
        try (MockedStatic<InfoType> types = mockStatic(InfoType.class))
        {
            types.when(() -> InfoType.getInfoType(eq("testgun"), any())).thenReturn(gun);
            assertTrue(wrong.getMount().isEmpty());
        }
    }
}
