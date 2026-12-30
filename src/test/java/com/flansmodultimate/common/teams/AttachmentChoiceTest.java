package com.flansmodultimate.common.teams;

import com.flansmodultimate.common.teams.editor.EditedPlayerClass;
import com.flansmodultimate.common.types.ArmorAttachmentType;
import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.common.types.ArmourVariants;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.PlayerClass;
import com.flansmodultimate.common.types.SpeciesType;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.content.ContentManager;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.platform.PlatformPaths;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.flansmodultimate.util.DynamicReference;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mockStatic;

/** What a player can put on the points of the uniform of a class. */
class AttachmentChoiceTest
{
    private static final ContentPack PACK = new ContentPack("Choice Test", Path.of("build/test-packs/attachment-choice"));
    private static final ContentPack OTHER_PACK = new ContentPack("Other Choice Test", Path.of("build/test-packs/attachment-choice-other"));

    /** The names of the items by the names their definitions give them. */
    private static final Map<String, DynamicReference> REGISTERED = new HashMap<>();

    @TempDir
    static Path gameFolder;
    private static MockedStatic<ContentManager> content;
    private static ArmorAttachmentType infantry;
    private static ArmorAttachmentType signals;
    private static ArmorAttachmentType ribbon;
    private static ArmorAttachmentType badge;
    private static ArmorAttachmentType foreign;
    private static ArmorType tunic;
    private static ArmorType foreignTunic;
    private static PlayerClass open;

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
        content.when(ContentManager::getShortnameReferences).thenReturn(Map.of(PACK, REGISTERED, OTHER_PACK, REGISTERED));

        infantry = load(new ArmorAttachmentType(), EnumType.ARMOR_ATTACHMENT, PACK, "choiceInfantry", "Point collar", "Patch m36 a 1 2 3 4");
        signals = load(new ArmorAttachmentType(), EnumType.ARMOR_ATTACHMENT, PACK, "choiceSignals", "Point collar", "Patch m36 a 1 2 3 4");
        ribbon = load(new ArmorAttachmentType(), EnumType.ARMOR_ATTACHMENT, PACK, "choiceRibbon", "Point breast", "Patch m36 a 1 2 3 4");
        badge = load(new ArmorAttachmentType(), EnumType.ARMOR_ATTACHMENT, PACK, "choiceBadge", "Point breast", "Patch m36 a 1 2 3 4");
        load(new ArmorAttachmentType(), EnumType.ARMOR_ATTACHMENT, PACK, "choiceMisfit", "Point collar", "Patch m40 a 1 2 3 4");
        foreign = load(new ArmorAttachmentType(), EnumType.ARMOR_ATTACHMENT, OTHER_PACK, "choiceForeign", "Point collar", "Patch m36 a 1 2 3 4");
        String[] points = {"Type Chest", "AttachmentPoint collar", "AttachmentPoint breast 2", "AttachmentPoint back", "AttachmentLayout m36"};
        tunic = load(new ArmorType(), EnumType.ARMOR, PACK, "choiceTunic", points);
        foreignTunic = load(new ArmorType(), EnumType.ARMOR, OTHER_PACK, "choiceForeignTunic", points);
        open = playerClass("choiceOpen");
    }

    @AfterAll
    static void releaseContentManager()
    {
        content.close();
    }

    private static <T extends InfoType> T load(T type, EnumType kind, ContentPack pack, String name, String... lines)
    {
        List<String> all = new ArrayList<>(List.of("ShortName " + name, "Name " + name));
        all.addAll(List.of(lines));
        type.load(new TypeFile(name, kind, pack, all));
        if (kind != EnumType.PLAYER_CLASS)
        {
            String id = name.toLowerCase(Locale.ROOT);
            type.onItemRegistration(id);
            REGISTERED.put(type.getOriginalShortName(), new DynamicReference(id));
        }
        return type;
    }

    private static PlayerClass playerClass(String name, String... lines)
    {
        return load(new PlayerClass(), EnumType.PLAYER_CLASS, PACK, name, lines);
    }

    private static String choose(PlayerClass playerClass, String wish)
    {
        return playerClass.chooseUniform(wish, "", type -> true, null);
    }

    @Test
    void aUniformNamesAttachmentsBesidesItsPieces()
    {
        Map<EquipmentSlot, Map<String, List<String>>> attachments = Map.of(EquipmentSlot.CHEST, Map.of("collar", List.of("signals")), EquipmentSlot.HEAD, Map.of("goggles", List.of()));
        String uniform = ArmourVariants.uniform("Forest", Map.of(EquipmentSlot.HEAD, "fieldCap"), attachments);

        assertEquals("Forest;hat=fieldCap;hat.goggles=none;chest.collar=signals", uniform);
        assertEquals(attachments, ArmourVariants.attachmentsOf(uniform));
        assertEquals(Map.of(EquipmentSlot.HEAD, "fieldCap"), ArmourVariants.piecesOf(uniform), "an attachment is no piece");
        assertEquals("Forest;hat=fieldCap", ArmourVariants.withoutAttachments(uniform));
        assertEquals(Map.of(), ArmourVariants.attachmentsOf("Forest;hat=fieldCap;chest.=a;belt.collar=a;chest.collar="), "what cannot be read names nothing");
    }

    @Test
    void onePointChangesWithoutTheOthers()
    {
        String uniform = ArmourVariants.withAttachments("Forest;hat=fieldCap", EquipmentSlot.CHEST, "breast", List.of("ribbon", "badge"));
        uniform = ArmourVariants.withAttachments(uniform, EquipmentSlot.CHEST, "collar", List.of());
        assertEquals("Forest;hat=fieldCap;chest.breast=ribbon,badge;chest.collar=none", uniform);
        assertEquals("Forest;hat=fieldCap;chest.collar=none", ArmourVariants.withAttachments(uniform, EquipmentSlot.CHEST, "breast", null), "back to what the class wears");
    }

    @Test
    void theSavedClassKeepsTheAttachments()
    {
        String uniform = ";chest.breast=choiceribbon,choicebadge;chest.collar=none";
        String saved = ArmourVariants.reference("choiceOpen", uniform);
        assertEquals("choiceopen", ArmourVariants.baseOf(saved).toLowerCase(Locale.ROOT));
        assertEquals(List.of(ribbon, badge), open.getChosenAttachments(tunic, null, choose(open, ArmourVariants.uniformOf(saved))).get("breast"));
        assertEquals(List.of(), open.getChosenAttachments(tunic, null, choose(open, ArmourVariants.uniformOf(saved))).get("collar"));
    }

    @Test
    void aClassOffersWhatFitsFromItsPackOrThatOfThePiece()
    {
        assertEquals(List.of(infantry, signals), open.getAttachmentChoices(tunic, null, "collar"));
        assertEquals(List.of(foreign, infantry, signals), open.getAttachmentChoices(foreignTunic, null, "collar"));
        assertEquals(List.of(), open.getAttachmentChoices(tunic, null, "back"), "nothing goes there");
        assertEquals(List.of(), open.getAttachmentChoices(tunic, null, "goggles"), "the piece has no such point");
    }

    @Test
    void aClassCanLimitTheChoice()
    {
        PlayerClass some = playerClass("choiceSome", "AttachmentChoice choiceSignals", "AttachmentChoice breast");
        assertEquals(List.of(signals), some.getAttachmentChoices(tunic, null, "collar"));
        assertEquals(List.of(badge, ribbon), some.getAttachmentChoices(tunic, null, "breast"));
        assertEquals(";chest.collar=choicesignals", choose(some, ";chest.collar=choiceinfantry,choicesignals"));

        PlayerClass none = playerClass("choiceNone", "AttachmentChoice none");
        assertEquals(List.of(), none.getAttachmentChoices(tunic, null, "collar"));
        assertEquals("", choose(none, ";chest.collar=choicesignals"));
        assertEquals(Map.of(), none.getChosenAttachments(tunic, null, ";chest.collar=none"), "a point without a choice cannot be bared either");
        assertEquals(List.of(), new EditedPlayerClass("choicenone", none, new JsonObject()).getAttachmentChoices(tunic, null, "collar"), "the editor keeps the limits");
    }

    @Test
    void theServerIgnoresWhatIsNotOffered()
    {
        assertEquals("", choose(open, ""));
        assertEquals("", choose(open, ";chest.collar=choiceremoved"), "it no longer exists");
        assertEquals("", choose(open, ";chest.collar=choiceribbon"), "it belongs to another point");
        assertEquals("", choose(open, ";chest.collar=choicetunic"), "it is no attachment");
        assertEquals(";chest.collar=choicesignals", choose(open, ";chest.collar=choiceremoved,choicesignals"));
        assertEquals("", open.chooseUniform(";chest.collar=choicesignals", "", type -> type != signals, null), "its period is over");

        assertEquals(Map.of(), open.getChosenAttachments(tunic, null, ";chest.collar=choicemisfit"), "it has no image for this cut");
        assertEquals(Map.of(), open.getChosenAttachments(tunic, null, ";chest.collar=choiceforeign"), "it belongs to another pack");
        assertEquals(Map.of(), open.getChosenAttachments(tunic, null, ";chest.back=none"), "a jetpack is no free choice");
        assertEquals(Map.of(), open.getChosenAttachments(tunic, null, ";hat.collar=choicesignals"), "it is meant for another piece");
        assertEquals(Map.of("collar", List.of(infantry)), open.getChosenAttachments(tunic, null, ";chest.collar=choiceinfantry,choicesignals"), "the point holds one");
        assertEquals(Map.of("breast", List.of(ribbon)), open.getChosenAttachments(tunic, null, ";chest.breast=choiceribbon,choiceribbon"), "one of a kind");
    }

    @Test
    void soldiersDrawNoAttachments()
    {
        RandomSource random = RandomSource.create(3);
        for (int i = 0; i < 20; i++)
            assertEquals("", open.chooseUniform("", "", type -> true, random));
    }

    @Test
    void theServerCanSwitchTheChoiceOff()
    {
        String wish = ";chest.collar=choicesignals";
        assertEquals(new UniformChoices(List.of(), List.of(), true, List.of(), wish), UniformChoices.of(open, "", wish, true, true, type -> true));
        assertEquals(UniformChoices.NONE, UniformChoices.of(open, "", wish, false, true, type -> true));

        PlayerClass variants = playerClass("choiceVariants", "ArmourVariant Feldgrau", "ArmourVariant Forest");
        assertEquals("Forest", UniformChoices.of(variants, "", "Forest" + wish, false, true, type -> true).selected());
        assertEquals("Forest;chest.collar=choicesignals", UniformChoices.of(variants, "", "Forest" + wish, true, true, type -> true).selected());
    }

    @Test
    void theMenuOffersTheSpeciesOfAClass()
    {
        SpeciesType twilek = new SpeciesType();
        twilek.load(new TypeFile("choiceTwilek", EnumType.SPECIES, PACK, List.of("ShortName choiceTwilek", "Name Twi'lek", "Skin blue twilek_blue", "Skin green twilek_green")));
        PlayerClass scout = playerClass("choiceScout", "Species human 3", "Species choiceTwilek 1 blue green");
        String wish = ";species=choicetwilek/green";
        UniformChoices offered = UniformChoices.of(scout, "", wish, false, true, type -> true);
        assertEquals(List.of("human", "choicetwilek/blue", "choicetwilek/green"), offered.species());
        assertEquals(wish, offered.selected());
        assertEquals(List.of(), UniformChoices.of(scout, "", "", false, false, type -> true).species(), "the server can switch the choice off");
    }
}
