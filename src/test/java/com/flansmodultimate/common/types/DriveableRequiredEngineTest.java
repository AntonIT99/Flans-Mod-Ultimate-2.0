package com.flansmodultimate.common.types;

import com.flansmodultimate.content.ContentManager;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.platform.PlatformPaths;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mockStatic;

class DriveableRequiredEngineTest
{
    private static final ContentPack PACK = new ContentPack("test", Path.of("build", "test-packs", "required-engine"));

    @TempDir
    static Path gameFolder;
    private static MockedStatic<ContentManager> content;

    /** Looking up an engine asks the content manager, which reads the game and config folders as it initializes. */
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
        try (MockedStatic<PlatformPaths> paths = mockStatic(PlatformPaths.class))
        {
            paths.when(PlatformPaths::gameDir).thenReturn(gameFolder);
            paths.when(PlatformPaths::configDir).thenReturn(gameFolder.resolve("config"));
            content = mockStatic(ContentManager.class);
        }
        content.when(() -> ContentManager.getShortnameAliasInContentPack(anyString(), any())).thenAnswer(call -> call.getArgument(0));
    }

    @AfterAll
    static void releaseContentManager()
    {
        content.close();
    }

    @AfterEach
    void clearDefaults()
    {
        PartType.clearDefaultEngines();
    }

    @Test
    void anyFittingEngineWillDoWithoutTheKey()
    {
        PlaneType plane = plane();
        assertTrue(plane.acceptsEngine(engine("jet", "Category Engine")));
        assertTrue(plane.acceptsEngine(engine("rotary", "Category Engine")));
        assertFalse(plane.acceptsEngine(engine("wheel", "Category Wheel")));
        assertFalse(plane.acceptsEngine(engine("diesel", "Category Engine", "WorksWith Vehicle")));
    }

    @Test
    void onlyTheNamedEngineWillDoWithIt()
    {
        PlaneType plane = plane("RequiredEngine ionEngine");
        assertTrue(plane.acceptsEngine(engine("ionengine", "Category Engine", "CanBeDefaultEngine False")));
        assertFalse(plane.acceptsEngine(engine("jet", "Category Engine", "EngineSpeed 3")));
        assertFalse(plane.acceptsEngine(engine("ionengine", "Category Wheel")));
    }

    private static PlaneType plane(String... lines)
    {
        PlaneType type = new PlaneType();
        type.load(new TypeFile("plane", EnumType.PLANE, PACK, List.of(lines)));
        return type;
    }

    private static PartType engine(String shortName, String... lines)
    {
        PartType type = new PartType();
        List<String> all = new ArrayList<>(List.of(lines));
        all.add("ShortName " + shortName);
        type.load(new TypeFile(shortName, EnumType.PART, PACK, all));
        return type;
    }
}
