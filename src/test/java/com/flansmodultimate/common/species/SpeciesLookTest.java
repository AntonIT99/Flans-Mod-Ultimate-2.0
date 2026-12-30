package com.flansmodultimate.common.species;

import com.flansmodultimate.common.types.ArmourVariants;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.SpeciesType;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.config.ContentLoadingConfig;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.platform.PlatformPaths;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SpeciesLookTest
{
    private static final String PART = "cnpc.hair=moreplayermodels:parts/head/hair_long.json@5a3b1c";

    @TempDir
    static Path gameFolder;

    private static SpeciesType zabrak;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
        try (MockedStatic<PlatformPaths> paths = mockStatic(PlatformPaths.class))
        {
            paths.when(PlatformPaths::gameDir).thenReturn(gameFolder);
            paths.when(PlatformPaths::configDir).thenReturn(gameFolder.resolve("config"));
            ContentLoadingConfig.isShowAllParsingIssuesInErrorLog();
        }
        // Borrows from humans, whose definition loads later.
        zabrak = species("lookTestZabrak", "Skin red zabrak_red", "FemaleBody Slim zabrak_female", "SizeRange 4", "OptionGroup eyes Required", "Option eyes plain eyes_plain",
            "OptionColor eyes yellow E0C020", "OptionColor eyes red C02020", "OptionGroup hair From=human Default=none", "OptionGroup tattoos ColorsOf=eyes Chance=0",
            "Option tattoos lines tattoo_lines", "Option tattoos bands tattoo_bands Female", "OptionGroup hat", "Option hat hood hood_skin hood_model Hides=hair,tattoos");
        species("Human", "FemaleBody Slim", "Skin ivory human_ivory", "Skin dark human_dark", "OptionGroup hair Default=short@brown", "Option hair short hair_short", "Option hair long hair_long hair_long_model",
            "OptionColor hair black 101010", "OptionColor hair brown 5A3B1C", "OptionGroup beard ColorsOf=hair", "Option beard full beard_full Male");
    }

    private static SpeciesType species(String shortName, String... lines)
    {
        List<String> text = new java.util.ArrayList<>(List.of("ShortName " + shortName, "Name " + shortName));
        text.addAll(List.of(lines));
        SpeciesType type = new SpeciesType();
        type.load(new TypeFile(shortName + ".txt", EnumType.SPECIES, mock(ContentPack.class), text));
        return type;
    }

    private static SpeciesLook look(String text)
    {
        return SpeciesLook.parse(text);
    }

    private static List<String> layers(SpeciesType type, String look)
    {
        return type.getOptions().layers(type.clean(look(look))).stream().map(layer -> layer.entry().name()).toList();
    }

    @Test
    void aLookIsWrittenAsOneWordAndReadBack()
    {
        SpeciesLook look = look("female,size=-3,hair=long@brown,hat=none," + PART);
        assertTrue(look.female());
        assertEquals(-3, look.size());
        assertEquals(new SpeciesLook.Pick("long", "brown"), look.options().get("hair"));
        assertEquals(look, look(look.text()));
        assertEquals("", SpeciesLook.DEFAULT.text());
        assertSame(SpeciesLook.DEFAULT, look("x".repeat(SpeciesLook.MAX_TEXT + 1)));
    }

    @Test
    void aUniformKeepsTheLookOfItsSpecies()
    {
        SpeciesChoice choice = new SpeciesChoice("looktestzabrak", "red", look("female,size=2,eyes=plain@red,hat=hood," + PART));
        assertEquals(choice, SpeciesChoice.parse(choice.text()));
        String uniform = ArmourVariants.withSpecies("Forest;hat=fieldcap", choice);
        assertEquals(choice, ArmourVariants.speciesOf(uniform));
        assertEquals("Forest;hat=fieldcap", ArmourVariants.withSpecies(uniform, null));
        assertEquals("fieldcap", ArmourVariants.piecesOf(uniform).get(EquipmentSlot.HEAD));
    }

    @Test
    void whatTheSpeciesDoesNotHaveIsLeftOut()
    {
        SpeciesLook cleaned = zabrak.clean(look("size=30,eyes=none,hair=long@purple,wings=big,tattoos=bands," + PART + ",cnpc.hat=a:b@nocolour"));
        assertEquals(4, cleaned.size());
        assertEquals(Set.of("hair", "cnpc.hair"), cleaned.options().keySet());
        assertEquals("", cleaned.options().get("hair").colour());
        assertEquals(Set.of("tattoos"), zabrak.clean(look("female,tattoos=bands")).options().keySet());
    }

    @Test
    void optionsAreBorrowedAndHideOneAnother()
    {
        assertEquals(List.of("plain"), layers(zabrak, ""), "borrowed, but with a default of its own");
        assertEquals(List.of("plain", "long", "lines"), layers(zabrak, "hair=long,tattoos=lines"));
        assertEquals(List.of("plain", "hood"), layers(zabrak, "hair=long,tattoos=lines,hat=hood"));
        assertEquals(List.of("short"), layers(SpeciesType.human(), ""));
        assertEquals("red", zabrak.getOptions().colour(look("eyes=plain@red"), zabrak.getOptions().group("tattoos")), "follows the eyes");
        assertEquals("brown", SpeciesType.human().getOptions().colour(SpeciesLook.DEFAULT, SpeciesType.human().getOptions().group("beard")));
    }

    @Test
    void aBodyIsSlimAndSized()
    {
        BodyState female = zabrak.withLook("red", look("female,size=4"));
        assertTrue(female.hasSlimArms());
        assertEquals(zabrak.getBody().height() * 1.04F, female.body().height(), 1E-4F);
        assertFalse(zabrak.withLook("red", SpeciesLook.DEFAULT).hasSlimArms());
    }

    @Test
    void humansKeepTheirOwnSkinUntilTheyTakeAnother()
    {
        assertNull(SpeciesType.find("human"));
        assertSame(BodyState.HUMAN, new SpeciesChoice("human", "").resolve());
        assertSame(BodyState.HUMAN, new SpeciesChoice("human", "", look("female,hair=long")).resolve(), "nothing is painted on the own skin");

        BodyState taller = new SpeciesChoice("human", "", look("size=3,hair=long")).resolve();
        assertTrue(taller.isHuman());
        assertFalse(taller.hasSkin());
        assertEquals("size=3", taller.look().text());
        assertEquals(PART, new SpeciesChoice("human", "", look(PART)).resolve().look().text());

        BodyState created = new SpeciesChoice("human", "ivory", look("hair=long")).resolve();
        assertTrue(created.isHuman());
        assertTrue(created.hasSkin());
        assertFalse(new SpeciesChoice("human", "ivory").isHuman());
    }

    @Test
    void aRandomLookKeepsToTheChancesAndTheBody()
    {
        RandomSource random = RandomSource.create(5);
        Set<String> hair = new HashSet<>();
        for (int i = 0; i < 200; i++)
        {
            SpeciesLook drawn = zabrak.randomLook(random);
            assertEquals(drawn, zabrak.clean(drawn));
            assertTrue(drawn.options().get("tattoos").isNothing());
            assertFalse(drawn.options().get("eyes").isNothing());
            hair.add(drawn.options().get("hair").name());
            if (SpeciesType.human().randomLook(true, random).options().get("beard").name().equals("full"))
                fail("the beard is for men");
        }
        assertEquals(Set.of("none", "short", "long"), hair);
    }
}
