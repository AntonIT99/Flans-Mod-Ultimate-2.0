package com.flansmodultimate.common.species;

import com.flansmodultimate.api.species.FlansSpecies;
import com.flansmodultimate.api.species.PlayableSpecies;
import com.flansmodultimate.common.item.CustomArmorItem;
import com.flansmodultimate.common.teams.editor.EditedPlayerClass;
import com.flansmodultimate.common.teams.editor.EditorDescriptions;
import com.flansmodultimate.common.teams.editor.EditorSchema;
import com.flansmodultimate.common.teams.editor.SpeciesFields;
import com.flansmodultimate.common.teams.editor.TeamEditorStore;
import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.common.types.ArmourVariants;
import com.flansmodultimate.common.types.BotType;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.PlayerClass;
import com.flansmodultimate.common.types.SpeciesType;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.config.ContentLoadingConfig;
import com.flansmodultimate.content.ContentManager;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.platform.PlatformPaths;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.flansmodultimate.util.DynamicReference;
import com.flansmodultimate.util.ModUtils;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class ClassSpeciesTest
{
    private static final ContentPack PACK = new ContentPack("Class Species Test", Path.of("build/test-packs/class-species"));
    private static final Predicate<InfoType> ALL = type -> true;
    private static final SpeciesChoice BLUE = new SpeciesChoice("classtesttwilek", "blue");
    private static final SpeciesChoice GREEN = new SpeciesChoice("classtesttwilek", "green");
    private static final SpeciesChoice BATTLE_DROID = new SpeciesChoice("classtestdroid", "classtestb1");
    private static final SpeciesChoice ASSASSIN_DROID = new SpeciesChoice("classtestdroid", "classtesthk47");

    /** The names of the items by the names their definitions give them. */
    private static final Map<String, DynamicReference> REGISTERED = new HashMap<>();

    @TempDir
    static Path gameFolder;
    private static MockedStatic<ContentManager> content;
    private static ArmorType battleDroid;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
        try (MockedStatic<PlatformPaths> paths = mockStatic(PlatformPaths.class))
        {
            paths.when(PlatformPaths::gameDir).thenReturn(gameFolder);
            paths.when(PlatformPaths::configDir).thenReturn(gameFolder.resolve("config"));
            ContentLoadingConfig.isShowAllParsingIssuesInErrorLog();
            content = mockStatic(ContentManager.class);
        }
        content.when(() -> ContentManager.getShortnameAliasInContentPack(anyString(), any())).thenAnswer(call -> call.getArgument(0));
        content.when(ContentManager::getShortnameReferences).thenReturn(Map.of(PACK, REGISTERED));
        load(new SpeciesType(), "classtesttwilek", EnumType.SPECIES, "Skin blue twilek_blue", "Skin green twilek_green", "Skin red twilek_red");
        load(new SpeciesType(), "Human", EnumType.SPECIES, "Skin ivory human_ivory", "Skin dark human_dark", "OptionSet implants Chance=5", "OptionGroup cyber_arm Set=implants", "Option cyber_arm plated plated");
        load(new SpeciesType(), "classtestzabrak", EnumType.SPECIES, "Skin red zabrak_red", "OptionGroup cyber_arm From=human");
        load(new SpeciesType(), "classtestwookiee", EnumType.SPECIES, "Height 2.1");
        load(new SpeciesType(), "classtestdroid", EnumType.SPECIES, "Body Armor", "NeedsAir False");
        battleDroid = load(new ArmorType(), "classtestb1", EnumType.ARMOR, "Type Hat", "Species classtestdroid");
        load(new ArmorType(), "classtesthk47", EnumType.ARMOR, "Type Hat", "Species classtestdroid");
        load(new ArmorType(), "classtesthelmet", EnumType.ARMOR, "Type Hat");
    }

    @AfterAll
    static void releaseContentManager()
    {
        InfoType.getInfoTypes().values().removeIf(type -> type.getContentPack() == PACK);
        content.close();
    }

    private static <T extends InfoType> T load(T type, String name, EnumType kind, String... lines)
    {
        List<String> all = new ArrayList<>(List.of("ShortName " + name, "Name " + name));
        all.addAll(List.of(lines));
        type.load(new TypeFile(name, kind, PACK, all));
        if (kind == EnumType.ARMOR)
        {
            type.onItemRegistration(name);
            REGISTERED.put(type.getOriginalShortName(), new DynamicReference(name));
        }
        return type;
    }

    private static PlayerClass playerClass(String name, String... lines)
    {
        return load(new PlayerClass(), name, EnumType.PLAYER_CLASS, lines);
    }

    private static ClassSpecies species(String... lines)
    {
        return ClassSpecies.read(new TypeFile("classSpecies", EnumType.PLAYER_CLASS, PACK, List.of(lines)), PACK);
    }

    private static Map<SpeciesChoice, Integer> draw(ClassSpecies species, Predicate<InfoType> allowed)
    {
        RandomSource random = RandomSource.create(7L);
        List<SpeciesChoice> drawn = new ArrayList<>();
        for (int i = 0; i < 2000; i++)
            species.choose(null, allowed, random).ifPresent(drawn::add);
        Map<SpeciesChoice, Integer> counts = new HashMap<>();
        new HashSet<>(drawn).forEach(choice -> counts.put(choice, Collections.frequency(drawn, choice)));
        return counts;
    }

    @Test
    void linesNameASpeciesItsWeightAndItsLooks()
    {
        ClassSpecies species = species("Species human 80", "Species ClassTestTwilek 20 Blue green", "Species classtestwookiee", "Species classtestdroid classtestB1");
        assertEquals(List.of(new ClassSpecies.Entry("human", 80, List.of()), new ClassSpecies.Entry("classtesttwilek", 20, List.of("blue", "green")),
            new ClassSpecies.Entry("classtestwookiee", 1, List.of()), new ClassSpecies.Entry("classtestdroid", 1, List.of("classtestb1"))), species.describe());
        assertEquals(List.of(SpeciesChoice.HUMAN, BLUE, GREEN, new SpeciesChoice("classtestwookiee", ""), BATTLE_DROID), species.getChoices());
        assertEquals(ClassSpecies.MAX_WEIGHT, species("Species human 99999999999").describe().get(0).weight());
        assertSame(ClassSpecies.NONE, species("Name x"));
    }

    @Test
    void aBodyNamesItsSpeciesWhichSaysWhetherItNeedsAir()
    {
        CustomArmorItem item = mock(CustomArmorItem.class);
        when(item.getConfigType()).thenReturn(battleDroid);
        ItemStack body = mock(ItemStack.class);
        when(body.getItem()).thenReturn(item);
        String worn = FlansSpecies.ofBody(body);
        assertEquals("classtestdroid/classtestb1", worn);
        assertFalse(FlansSpecies.needsAir(worn));
        assertTrue(FlansSpecies.needsAir("classtesttwilek/blue"));
    }

    @Test
    void withoutLooksAllOfTheSpeciesCount()
    {
        assertEquals(List.of("blue", "green", "red"), species("Species classtesttwilek").getChoices().stream().map(SpeciesChoice::skin).toList());
        assertEquals(Set.of(BATTLE_DROID, ASSASSIN_DROID), Set.copyOf(species("Species classtestdroid 5").getChoices()));
    }

    @Test
    void whatIsNotInstalledIsLeftOut()
    {
        ClassSpecies species = species("Species classtestgungan 50", "Species classtestdroid classtesthelmet classtesthk47", "Species classtesttwilek purple blue");
        assertEquals(List.of(ASSASSIN_DROID, BLUE), species.getChoices());
        assertEquals("classtestgungan", species.describe().get(0).species(), "the editor keeps the line");
        assertEquals(Optional.empty(), species("Species classtestgungan").choose(null, ALL, RandomSource.create(1L)));
    }

    @Test
    void theWeightsDecideHowOftenEachIsDrawn()
    {
        Map<SpeciesChoice, Integer> drawn = draw(species("Species human 80", "Species classtesttwilek 20 blue green", "Species classtestdroid 0"), ALL);
        assertEquals(Set.of(SpeciesChoice.HUMAN, BLUE, GREEN), drawn.keySet());
        assertEquals(1600, drawn.get(SpeciesChoice.HUMAN), 100);
        assertEquals(200, drawn.get(BLUE), 60);
        assertEquals(200, drawn.get(GREEN), 60);
    }

    @Test
    void anArmorOutsideItsEraIsNeitherDrawnNorChosen()
    {
        ClassSpecies species = species("Species classtestdroid 90", "Species classtesttwilek 10 blue");
        Predicate<InfoType> withoutBattleDroid = type -> type != battleDroid;
        assertEquals(Set.of(ASSASSIN_DROID, BLUE), draw(species, withoutBattleDroid).keySet());
        assertEquals(Optional.empty(), species.choose(BATTLE_DROID, withoutBattleDroid, null));
        assertEquals(List.of(), species.getBlockedTypes(withoutBattleDroid));
        assertEquals(List.of(battleDroid), species("Species classtestdroid classtestb1").getBlockedTypes(withoutBattleDroid));
    }

    @Test
    void aWishIsKeptIfTheClassHasTheSpecies()
    {
        ClassSpecies species = species("Species human", "Species classtesttwilek 0 blue green");
        assertEquals(Optional.of(GREEN), species.choose(new SpeciesChoice("ClassTestTwilek", "Green"), ALL, null));
        assertEquals(Optional.empty(), species.choose(new SpeciesChoice("classtesttwilek", "red"), ALL, null));
        assertEquals(Optional.of(SpeciesChoice.HUMAN), species.choose(new SpeciesChoice("classtesttwilek", "red"), ALL, RandomSource.create(2L)));
        Set<SpeciesChoice> drawn = new HashSet<>();
        RandomSource random = RandomSource.create(3L);
        for (int i = 0; i < 40; i++)
            species.choose(new SpeciesChoice("classtesttwilek", ""), ALL, random).ifPresent(drawn::add);
        assertEquals(Set.of(BLUE, GREEN), drawn, "a wish without a skin means any of them");
    }

    private static int implants(List<SpeciesChoice> drawn)
    {
        return (int) drawn.stream().map(choice -> choice.look().options().get("cyber_arm")).filter(pick -> pick != null && !pick.isNothing()).count();
    }

    @Test
    void theClassSaysHowManyHaveImplants()
    {
        ClassSpecies species = species("Species human 50 implants=20", "Species classtestzabrak implants=100 red");
        assertEquals(List.of(new ClassSpecies.Entry("human", 50, List.of(), Map.of("implants", 20)), new ClassSpecies.Entry("classtestzabrak", 1, List.of("red"), Map.of("implants", 100))), species.describe());
        SpeciesChoice ivory = new SpeciesChoice("human", "ivory");
        SpeciesChoice dark = new SpeciesChoice("human", "dark");
        assertEquals(List.of(SpeciesChoice.HUMAN, ivory, dark, new SpeciesChoice("classtestzabrak", "red")), species.getChoices());

        RandomSource random = RandomSource.create(9L);
        List<SpeciesChoice> humans = new ArrayList<>();
        ClassSpecies onlyHumans = species("Species human implants=20");
        for (int i = 0; i < 1000; i++)
            humans.add(onlyHumans.choose(null, ALL, random).orElseThrow());
        assertEquals(200, implants(humans), 50);
        assertEquals(1000 - implants(humans), Collections.frequency(humans, SpeciesChoice.HUMAN), "everyone else keeps their own skin");
        assertEquals(Set.of("", "ivory", "dark"), Set.copyOf(humans.stream().map(SpeciesChoice::skin).toList()));

        SpeciesChoice zabrak = species.choose(new SpeciesChoice("classtestzabrak", ""), ALL, random).orElseThrow();
        assertEquals(1, implants(List.of(zabrak)));
        SpeciesChoice withImplants = humans.stream().filter(choice -> !choice.isHuman()).findFirst().orElseThrow();
        assertEquals(Optional.of(withImplants), species.choose(withImplants, ALL, null), "the uniform keeps what was drawn");
        for (int i = 0; i < 20; i++)
            assertEquals(Optional.of(SpeciesChoice.HUMAN), species.choose(SpeciesChoice.HUMAN, ALL, random), "whoever wants to be human keeps their own skin");
        assertEquals(List.of(SpeciesChoice.HUMAN), species("Species human 5 implants=0 other=50 implants=many").getChoices());
        assertEquals(List.of(SpeciesChoice.HUMAN), species("Species human 5").getChoices());
    }

    @Test
    void theEditorKeepsTheChances()
    {
        PlayerClass scout = playerClass("classTestImplants", "Species human 3 implants=15");
        JsonObject described = EditorDescriptions.playerClass(scout);
        assertEquals("[{\"name\":\"human\",\"weight\":3,\"looks\":[],\"chances\":{\"implants\":15}}]", described.getAsJsonArray("species").toString());
        assertEquals(scout.getSpecies().describe(), SpeciesFields.read(described.getAsJsonArray("species"), "test").describe());
        validateSpecies("{\"name\":\"human\",\"chances\":{\"implants\":100}}");
        assertThrows(IllegalArgumentException.class, () -> validateSpecies("{\"name\":\"human\",\"chances\":{\"implants\":101}}"));
        assertThrows(IllegalArgumentException.class, () -> validateSpecies("{\"name\":\"human\",\"chances\":{\"im plants\":5}}"));
    }

    private static void validateSpecies(String entry)
    {
        JsonObject classes = JsonParser.parseString("{\"custom:implants\":{\"species\":[" + entry + "]}}").getAsJsonObject();
        EditorSchema.validate(new TeamEditorStore.Document(new JsonObject(), classes));
    }

    @Test
    void theUniformCarriesTheSpecies()
    {
        String uniform = ArmourVariants.withSpecies("Forest;hat=cap", BLUE);
        assertEquals("Forest;hat=cap;species=classtesttwilek/blue", uniform);
        assertEquals(BLUE, ArmourVariants.speciesOf(uniform));
        assertEquals(Map.of(EquipmentSlot.HEAD, "cap"), ArmourVariants.piecesOf(uniform));
        assertEquals("Forest;hat=cap", ArmourVariants.withSpecies(uniform, null));
        assertEquals("Forest;species=human", ArmourVariants.withSpecies("Forest;species=classtesttwilek/blue", SpeciesChoice.HUMAN));
        assertNull(ArmourVariants.speciesOf("Forest"));
    }

    @Test
    void aClassKeepsTheWishAndDrawsOnlyWithARandom()
    {
        PlayerClass scout = playerClass("classTestScout", "ArmourVariant Grey", "ArmourVariant Forest", "Species classtesttwilek 1 blue green", "Species human 1");
        assertEquals("Forest;species=classtesttwilek/green", scout.chooseUniform("forest;species=ClassTestTwilek/green", "", ALL, null));
        assertEquals("Grey", scout.chooseUniform(";species=classtestwookiee", "", ALL, null));
        assertEquals(SpeciesChoice.HUMAN, scout.getSpecies("Grey"));
        assertEquals("Grey;species=classtesttwilek/blue", scout.showSpecies("Grey"));
        assertEquals("Grey;species=human", scout.showSpecies("Grey;species=human"));
        assertEquals(";species=classtesttwilek/green", playerClass("classTestRarelyHuman", "Species human 0", "Species classtesttwilek 1 green").showSpecies(""));
        Set<String> drawn = new HashSet<>();
        RandomSource random = RandomSource.create(4L);
        for (int i = 0; i < 60; i++)
            drawn.add(scout.drawSpecies("Grey", "", ALL, random));
        assertEquals(Set.of("Grey;species=human", "Grey;species=classtesttwilek/blue", "Grey;species=classtesttwilek/green"), drawn);
        assertEquals("", playerClass("classTestHuman").drawSpecies("", ";species=classtesttwilek/blue", ALL, random), "a class without species has none to give");
    }

    @Test
    void theArmorOfADroidTakesThePlaceOfTheHelmet()
    {
        PlayerClass guard = playerClass("classTestGuard", "Species classtestdroid classtestb1", "Species human");
        ItemStack head = mock(ItemStack.class);
        CustomArmorItem item = mock(CustomArmorItem.class);
        when(item.getConfigType()).thenReturn(battleDroid);
        when(head.getItem()).thenReturn(item);
        try (MockedStatic<ModUtils> items = mockStatic(ModUtils.class, CALLS_REAL_METHODS))
        {
            items.when(() -> ModUtils.getItemStack(battleDroid)).thenReturn(Optional.of(head));
            assertSame(head, guard.getArmour(EquipmentSlot.HEAD, ";species=classtestdroid/classtestb1"));
            assertTrue(guard.getArmour(EquipmentSlot.CHEST, ";species=classtestdroid/classtestb1").isEmpty());
            assertTrue(guard.getArmour(EquipmentSlot.HEAD, ";species=human").isEmpty());
            assertTrue(guard.getArmour(EquipmentSlot.HEAD, "").isEmpty());
        }
    }

    @Test
    void theEditorReplacesTheSpeciesOfAClass()
    {
        PlayerClass scout = playerClass("classTestEdited", "Species ClassTestTwilek 20 Blue");
        JsonObject described = EditorDescriptions.playerClass(scout);
        assertEquals("[{\"name\":\"classtesttwilek\",\"weight\":20,\"looks\":[\"blue\"]}]", described.getAsJsonArray("species").toString());

        JsonObject patch = JsonParser.parseString("{\"species\":[{\"name\":\"human\",\"weight\":3},{\"name\":\"classtestdroid\",\"looks\":[\"classtesthk47\"]}]}").getAsJsonObject();
        assertEquals(List.of(SpeciesChoice.HUMAN, ASSASSIN_DROID), new EditedPlayerClass("classTestEdited", scout, patch).getSpecies().getChoices());
        assertEquals(List.of(BLUE), new EditedPlayerClass("classTestEdited", scout, new JsonObject()).getSpecies().getChoices());
        assertEquals(List.of(), new EditedPlayerClass("classTestEdited", scout, JsonParser.parseString("{\"species\":[]}").getAsJsonObject()).getSpecies().getChoices());
    }

    @Test
    void addonsReadTheChoicesAsText()
    {
        PlayerClass scout = playerClass("classTestApiScout", "Species human 80", "Species classtesttwilek 20 blue green");
        assertEquals(List.of("human", "classtesttwilek/blue", "classtesttwilek/green"), scout.getSpeciesChoices());
        assertEquals(List.of(), playerClass("classTestApiPlain").getSpeciesChoices());
        BotType bot = load(new BotType(), "classTestApiBot", EnumType.BOT, "Species classtestdroid classtestb1 classtesthk47");
        assertEquals(List.of("classtestdroid/classtestb1"), bot.getSpeciesChoices());

        String uniform = FlansSpecies.withSpecies("Winter;hat=fieldcap", "classtesttwilek/blue");
        assertEquals("classtesttwilek/blue", FlansSpecies.ofUniform(uniform));
        assertEquals("", FlansSpecies.ofUniform(FlansSpecies.withSpecies(uniform, "")));
        assertTrue(FlansSpecies.isHuman(""));
        assertTrue(FlansSpecies.isSameSpecies("", FlansSpecies.HUMAN));
        assertTrue(FlansSpecies.isSameSpecies("classtesttwilek/blue", "ClassTestTwilek"));
        assertFalse(FlansSpecies.isSameSpecies("classtesttwilek/blue", "human"));
    }

    @Test
    void addonsListEverySpeciesWithItsLooks()
    {
        Map<String, PlayableSpecies> all = new HashMap<>();
        FlansSpecies.getAll().forEach(species -> all.put(species.name(), species));
        assertEquals(Set.of("classtesttwilek/blue", "classtesttwilek/green", "classtesttwilek/red"), Set.copyOf(all.get("classtesttwilek").choices()));
        assertEquals(List.of("classtestwookiee"), all.get("classtestwookiee").choices());
        assertTrue(all.get("classtestdroid").worn());
        assertEquals(Set.of("classtestdroid/classtestb1", "classtestdroid/classtesthk47"), Set.copyOf(all.get("classtestdroid").choices()));
        assertEquals("Blue", FlansSpecies.getLookName("classtesttwilek/blue").getString());
        assertEquals("classtestb1", FlansSpecies.getLookName("classtestdroid/classtestb1").getString());
    }
}
