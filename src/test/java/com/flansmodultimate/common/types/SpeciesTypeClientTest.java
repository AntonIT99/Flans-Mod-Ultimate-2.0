package com.flansmodultimate.common.types;

import com.flansmodultimate.config.ContentLoadingConfig;
import com.flansmodultimate.content.ContentManager;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.platform.PlatformPaths;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mockStatic;

/** What only a client reads of a species: the sheets of its skins. */
class SpeciesTypeClientTest
{
    private static final ContentPack PACK = new ContentPack("test", Path.of("build", "test-packs", "species-client"));

    @TempDir
    static Path gameFolder;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
        try (MockedStatic<PlatformPaths> paths = mockStatic(PlatformPaths.class))
        {
            paths.when(PlatformPaths::gameDir).thenReturn(gameFolder);
            paths.when(PlatformPaths::configDir).thenReturn(gameFolder.resolve("config"));
            ContentLoadingConfig.isShowAllParsingIssuesInErrorLog();
            ContentManager.getSkinsTextureReferences().put(PACK, new HashMap<>());
        }
    }

    @AfterAll
    static void forgetPack()
    {
        ContentManager.getSkinsTextureReferences().remove(PACK);
    }

    @Test
    void aSkinHasASheetForTheBodyAndOneForTheExtraParts()
    {
        SpeciesType type = species("Skin green Lizard_Green lizard_green_horns", "Skin brown lizard_brown");
        assertTrue(type.getSkinTexture("green", false).getPath().endsWith("/lizard_green.png"));
        assertTrue(type.getModelTexture("green", false).getPath().endsWith("/lizard_green_horns.png"));
        assertEquals(type.getSkinTexture("brown", false), type.getModelTexture("brown", false));
        assertEquals(type.getModelTexture("green", false), type.getTexture());
    }

    @Test
    void withoutAPickedSkinTheFirstOneIsWorn()
    {
        SpeciesType type = species("Skin green lizard_green", "Skin brown lizard_brown");
        assertEquals(type.getSkinTexture("green", false), type.getSkinTexture("", false));
    }

    @Test
    void aSpeciesWithoutSkinsKeepsThatOfThePlayer()
    {
        SpeciesType type = species("Texture horns");
        assertNull(type.getSkinTexture("", false));
        assertTrue(type.getModelTexture("", false).getPath().endsWith("/horns.png"));
    }

    @Test
    void womenCanHaveAModelOfTheirOwn()
    {
        SpeciesType type = species("Model Lizard", "FemaleBody Slim", "FemaleModel LizardFemale");
        assertTrue(type.getModelClassName(false).endsWith("ModelLizard"), type.getModelClassName(false));
        assertTrue(type.getModelClassName(true).endsWith("ModelLizardFemale"), type.getModelClassName(true));

        SpeciesType same = species("Model Lizard", "FemaleBody Wide");
        assertEquals(same.getModelClassName(false), same.getModelClassName(true));
        SpeciesType noWomen = species("Model Lizard", "FemaleModel LizardFemale");
        assertEquals(noWomen.getModelClassName(false), noWomen.getModelClassName(true));
    }

    @Test
    void womenCanHaveSkinsOfTheirOwn()
    {
        SpeciesType type = species("Skin green lizard_green lizard_green_horns", "Skin brown lizard_brown", "FemaleBody Slim", "FemaleSkin green lizard_green_female lizard_green_female_horns");
        assertTrue(type.getSkinTexture("green", true).getPath().endsWith("/lizard_green_female.png"));
        assertTrue(type.getModelTexture("green", true).getPath().endsWith("/lizard_green_female_horns.png"));
        assertTrue(type.getSkinTexture("green", false).getPath().endsWith("/lizard_green.png"));
        assertEquals(type.getSkinTexture("brown", false), type.getSkinTexture("brown", true), "The skin of men, as there is no other");
        assertEquals(type.getSkinTexture("green", true), type.getSkinTexture("", true), "The first skin, but that of women");
    }

    @Test
    void aSkinOfWomenNeedsTheSameSkinForMen()
    {
        SpeciesType type = species("Skin green lizard_green", "FemaleBody Slim", "FemaleSkin blue lizard_blue_female");
        assertEquals(List.of("green"), List.copyOf(type.getSkinNames()));
        assertEquals(type.getSkinTexture("green", false), type.getSkinTexture("blue", true));
        SpeciesType noWomen = species("Skin green lizard_green", "FemaleSkin green lizard_green_female");
        assertEquals(noWomen.getSkinTexture("green", false), noWomen.getSkinTexture("green", true));
    }

    private static SpeciesType species(String... lines)
    {
        TypeFile file = new TypeFile("speciesClientTest", EnumType.SPECIES, PACK, List.of(lines));
        SpeciesType type = new SpeciesType();
        type.load(file);
        type.readClient(file);
        return type;
    }
}
