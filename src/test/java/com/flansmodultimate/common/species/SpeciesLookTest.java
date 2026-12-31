package com.flansmodultimate.common.species;

import com.flansmodultimate.common.abilities.AbilityAlignment;
import com.flansmodultimate.common.types.ArmourVariants;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.SpeciesType;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.config.ContentLoadingConfig;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.platform.PlatformPaths;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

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

    @Test
    void whatBelongsToASideNeedsAPlayerWhoLeansToIt()
    {
        SpeciesType type = species("lookTestSided", "Skin red red", "OptionGroup eyes Required", "Option eyes plain eyes_plain", "OptionGroup dark_eyes Side=Dark Glow Offset=0,-0.5,0 Default=none Chance=0",
            "Option dark_eyes yellow dark_yellow Attachment=TestYellowEyes Hides=eyes", "OptionGroup hat", "Option hat hood hood");
        SpeciesOptions options = type.getOptions();
        SpeciesLook look = look("dark_eyes=yellow,hat=hood");
        assertSame(look, options.allowed(look, () -> new AbilityAlignment(1, 2)));
        SpeciesLook light = options.allowed(look, () -> new AbilityAlignment(2, 1));
        assertEquals(Set.of("hat"), light.options().keySet());
        assertEquals(light, options.allowed(look, () -> new AbilityAlignment(0, 0)));
        assertSame(light, options.allowed(light, () -> fail("nothing of it depends on a side")));

        assertTrue(options.isGlowing());
        assertEquals(List.of(new SpeciesOptions.Worn("TestYellowEyes", new Vector3f(0F, -0.5F, 0F))), options.worn(look));
        assertEquals(List.of(), options.worn(light));
        assertFalse(options.isWorn("hat"));
        assertEquals(Set.of("dark_eyes"), look.withoutPaint(options::isWorn).options().keySet());
        assertEquals(List.of("dark_yellow", "hood"), options.layers(look).stream().map(layer -> layer.entry().skinLayer()).toList());
    }

    private static SpeciesType withImplants(String shortName, String chance)
    {
        return species(shortName, "Skin red " + shortName + "_red", "OptionSet implants Chance=" + chance, "OptionGroup right_arm Set=implants Chance=60", "Option right_arm plated r_plated Style=plated",
            "Option right_arm gold r_gold Style=gold", "OptionColor right_arm grey 808080", "OptionColor right_arm red C02020", "OptionGroup left_arm Set=implants Chance=60 ColorsOf=right_arm",
            "Option left_arm plated l_plated Style=plated", "Option left_arm gold l_gold Style=gold", "OptionGroup eye Set=implants Chance=20", "Option eye lens lens", "OptionGroup hat Chance=0", "Option hat hood hood");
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

    /** The human is not read from a file of its own, and its model could not be loaded without these. */
    @Test
    void theHumanHasRenderOptions()
    {
        assertNotNull(SpeciesType.human().getRenderOptions());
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
        assertSame(BodyState.HUMAN, new SpeciesChoice("human", "", look("hair=long")).resolve(), "nothing is painted on the own skin");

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
    void womenKeepTheirOwnSkinWithTheArmsItWasMadeFor()
    {
        SpeciesChoice choice = SpeciesChoice.parse(new SpeciesChoice("human", "", look("female,size=2,hair=long")).text());
        BodyState own = choice.resolve();
        assertTrue(own.isHuman());
        assertFalse(own.hasSkin());
        assertTrue(own.isFemaleInOwnSkin());
        assertFalse(own.hasSlimArms());
        assertEquals("female,size=2", own.look().text());

        BodyState created = new SpeciesChoice("human", "ivory", look("female")).resolve();
        assertFalse(created.isFemaleInOwnSkin());
        assertTrue(created.hasSlimArms());
        assertFalse(BodyState.HUMAN.isFemaleInOwnSkin());
        assertFalse(zabrak.withLook("red", look("female")).isFemaleInOwnSkin());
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

    @Test
    void aRandomLookHasNothingOfASetOrMatchingThings()
    {
        SpeciesType type = withImplants("lookTestImplants", "30");
        assertEquals(Map.of("implants", 30), type.getOptions().sets());
        RandomSource random = RandomSource.create(6);
        int wearers = 0;
        int single = 0;
        for (int i = 0; i < 2000; i++)
        {
            Map<String, SpeciesLook.Pick> options = type.randomLook(random).options();
            assertTrue(options.get("hat").isNothing());
            List<String> worn = Stream.of("right_arm", "left_arm", "eye").filter(group -> !options.get(group).isNothing()).toList();
            wearers += worn.isEmpty() ? 0 : 1;
            single += worn.size() == 1 ? 1 : 0;
            if (worn.contains("right_arm") && worn.contains("left_arm"))
                assertEquals(options.get("right_arm").name(), options.get("left_arm").name(), "the arms go together");
        }
        assertEquals(600, wearers, 80);
        assertTrue(single > 0 && single < wearers);
        for (int i = 0; i < 200; i++)
        {
            assertTrue(type.randomLook(random, Map.of("implants", 0)).options().values().stream().allMatch(SpeciesLook.Pick::isNothing));
            assertFalse(type.randomLook(random, Map.of("implants", 100)).options().values().stream().allMatch(SpeciesLook.Pick::isNothing));
        }
    }

    @Test
    void ownColoursReplaceThoseOfTheOtherSpecies()
    {
        SpeciesOptions.Group hair = species("lookTestBlueHair", "Skin blue blue", "OptionGroup hair From=human", "OptionColor hair blue 3E62B0").getOptions().group("hair");
        assertEquals(Set.of("blue"), hair.colours().keySet());
        assertEquals(Set.of("short", "long"), hair.entries().keySet());
    }

    @Test
    void aSetIsBorrowedWithItsGroups()
    {
        withImplants("lookTestLender", "40");
        SpeciesType borrower = species("lookTestBorrower", "Skin red borrower_red", "OptionGroup right_arm From=lookTestLender", "OptionGroup eye From=lookTestLender Set=eyes");
        assertEquals(Map.of("implants", 40, "eyes", 50), borrower.getOptions().sets());
        assertEquals(Map.of("implants", 5), species("lookTestRarely", "OptionSet implants Chance=5", "OptionSet unused Chance=5", "OptionGroup right_arm From=lookTestLender").getOptions().sets());
    }

    @Test
    void aPickedSkinSurvivesBeingWrittenInLowerCase()
    {
        String address = "https://i.imgur.com/AbCdZ12.png?a=B,c;d%2F";
        SpeciesLook look = new SpeciesLook(true, 2, Map.of("hair", new SpeciesLook.Pick("long", "brown"))).withTexture(address + "#part");
        String text = look.text();
        assertEquals(text.toLowerCase(Locale.ROOT), text);
        assertFalse(text.contains(";"));
        assertEquals(look, SpeciesLook.parse(text));
        assertEquals("https://i.imgur.com/AbCdZ12.png?a=B%2cc%3bd%2F", look.texture());
        assertEquals(look, SpeciesChoice.parse(new SpeciesChoice("twilek", "blue", look).text()).look());
        assertEquals("https://i.imgur.com/AbC.png", SpeciesLook.parse("texture=https://i.imgur.com/AbC.png").texture());

        assertFalse(look.isDefault());
        assertEquals("", look.onlyPaint().texture());
        assertEquals(look.texture(), look.withoutPaint(group -> false).withFemale(false).withSize(0).with("hair", null).texture());
    }

    @Test
    void onlySkinsHaveANameThatIsKept()
    {
        assertEquals("customnpcs:textures/entity/humanmale/steve.png", SkinTexture.of("customnpcs:textures/entity/humanmale/Steve.png"));
        for (String none : new String[] {"", "steve", "minecraft:textures/steve.jpg", "minecraft:sounds/steve.png", "file:///c:/steve.png", "https://", "https://user@example.com/a.png", "https://example.com/a b.png",
            "https://example.com/" + "a".repeat(SkinTexture.MAX_LENGTH)})
            assertEquals("", SkinTexture.of(none), none);
    }

    @Test
    void theServerListsTheSitesOfSkins()
    {
        List<String> hosts = List.of("imgur.com");
        assertTrue(SkinTexture.isAllowed("https://i.imgur.com/a.png", hosts));
        assertTrue(SkinTexture.isAllowed("https://IMGUR.com/a.png", hosts));
        assertFalse(SkinTexture.isAllowed("https://notimgur.com/a.png", hosts));
        assertFalse(SkinTexture.isAllowed("https://imgur.com.example.org/a.png", hosts));
        assertFalse(SkinTexture.isAllowed("https://i.imgur.com/a.png", List.of()));
        assertTrue(SkinTexture.isAllowed("https://example.org/a.png", List.of(SkinTexture.ANY_HOST)));
        assertTrue(SkinTexture.isAllowed("flansmod:textures/skins/a.png", List.of()));
        assertTrue(SkinTexture.isHostEntry("*"));
        assertTrue(SkinTexture.isHostEntry("i.imgur.com"));
        assertFalse(SkinTexture.isHostEntry("https://i.imgur.com"));
    }

    @Test
    void aPickedSkinTakesThePlaceOfTheOwnOne()
    {
        String address = "https://i.imgur.com/a.png";
        BodyState human = new SpeciesChoice("human", "ivory", look("female,hair=long").withTexture(address)).resolve();
        assertTrue(human.isHuman());
        assertEquals("", human.skin(), "a human brings a skin along or has one of the species");
        assertTrue(human.hasTexture());
        assertTrue(human.hasSkin());
        assertTrue(human.look().female());
        assertTrue(human.look().options().isEmpty());

        BodyState other = zabrak.withLook("red", look("").withTexture(address));
        assertEquals("red", other.skin(), "what is seen where the picked skin is missing");
        assertEquals(address, other.look().texture());

        SpeciesLook blocked = look("").withTexture("https://example.org/a.png");
        assertFalse(zabrak.withLook("red", blocked).hasTexture());
        assertSame(BodyState.HUMAN, new SpeciesChoice("human", "", blocked).resolve());
        assertNotNull(SpeciesChanges.blockedSite("https://example.org/a.png"));
    }
}
