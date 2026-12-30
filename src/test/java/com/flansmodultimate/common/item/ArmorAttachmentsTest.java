package com.flansmodultimate.common.item;

import com.flansmodultimate.common.paintjob.Paintjob;
import com.flansmodultimate.common.types.ArmorAttachmentType;
import com.flansmodultimate.common.types.ArmorPatch;
import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.PaintedType;
import com.flansmodultimate.common.types.PlayerClass;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.content.ContentManager;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.platform.PlatformPaths;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.flansmodultimate.platform.item.ItemStackData;
import com.flansmodultimate.util.DynamicReference;
import com.flansmodultimate.util.ModUtils;
import org.joml.Vector3f;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** What an armour piece wears on its points; the attachments are named like the vanilla items that stand in for theirs. */
class ArmorAttachmentsTest
{
    private static final ContentPack PACK = new ContentPack("Attachment Test", Path.of("build/test-packs/armor-attachments"));

    @TempDir
    static Path gameFolder;
    private static MockedStatic<ContentManager> content;
    private static MockedStatic<ModUtils> utils;
    private static MockedStatic<JetpackAttachment> jetpacks;
    private static HolderLookup.Provider registries;
    private static ArmorAttachmentType red;
    private static ArmorAttachmentType white;
    private static ArmorAttachmentType badge;
    private static ArmorAttachmentType strangeBadge;
    private static ArmorType tunic;
    private static ArmorType whiteTunic;
    private static ArmorType backTunic;
    private static ArmorAttachmentType pouch;
    private static ArmorAttachmentType helmetLamp;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
        registries = ItemStackData.builtInRegistries();
        try (MockedStatic<PlatformPaths> paths = mockStatic(PlatformPaths.class))
        {
            paths.when(PlatformPaths::gameDir).thenReturn(gameFolder);
            paths.when(PlatformPaths::configDir).thenReturn(gameFolder.resolve("config"));
            content = mockStatic(ContentManager.class);
        }
        content.when(() -> ContentManager.getShortnameAliasInContentPack(anyString(), any())).thenAnswer(call -> call.getArgument(0));
        content.when(ContentManager::getShortnameReferences).thenReturn(Map.of(PACK, Map.of("tunic", new DynamicReference("tunic"), "suffixrank", new DynamicReference("suffixrank"), "suffixdivision", new DynamicReference("suffixdivision"),
            "suffixcufftitle", new DynamicReference("suffixcufftitle"), "suffixinfantry", new DynamicReference("suffixinfantry"),
            "suffixarmoured", new DynamicReference("suffixarmoured"))));

        red = attachment("red_dye", "Point Piping", "Tint 200 30 300");
        white = attachment("white_dye", "Point piping", "Tint 255 255 255");
        badge = attachment("gold_nugget", "Point breast", "Patch M36 badge 10 20 30 40", "Patch m40 badge40 1 2 3 4");
        strangeBadge = attachment("iron_nugget", "Point breast", "Patch m40 badge40 1 2 3 4");
        String[] points = {"AttachmentPoint piping", "AttachmentPoint Breast 2", "TintMask Piping mask 690 30 330 40", "AttachmentLayout M36"};
        tunic = armor("attachmentTunic", points);
        List<String> withDefault = new ArrayList<>(List.of(points));
        withDefault.addAll(List.of("DefaultAttachment white_dye", "DefaultAttachment iron_nugget"));
        whiteTunic = armor("attachmentTunicWhite", withDefault.toArray(String[]::new));

        pouch = attachment("leather", "Point back", "Model test.Pouch");
        helmetLamp = attachment("torch", "Point piping", "Model test.Lamp", "ModelScale 0.5", "ModelOffset M36 1 -2.5 3", "ModelOffset m40 1 two 3", "ModelOnLayout Helmet test.HelmetLamp");
        backTunic = armor("attachmentTunicBack", "AttachmentPoint piping", "AttachmentPoint back", "AttachmentLayout m36", "TintMask Piping mask 690 30 330 40");

        // An elytra stands in for the jetpack, which needs a registered item of its own in the game.
        ArmorType jetpack = armor("attachmentJetpack", "Jetpack true");
        jetpacks = mockStatic(JetpackAttachment.class, CALLS_REAL_METHODS);
        jetpacks.when(() -> JetpackAttachment.jetpackOf(any())).thenAnswer(call -> call.<CompoundTag>getArgument(0).getString("id").equals("minecraft:elytra") ? jetpack : null);

        Map<InfoType, Item> items = Map.of(red, Items.RED_DYE, white, Items.WHITE_DYE, badge, Items.GOLD_NUGGET, strangeBadge, Items.IRON_NUGGET, pouch, Items.LEATHER);
        utils = mockStatic(ModUtils.class, CALLS_REAL_METHODS);
        utils.when(() -> ModUtils.getItemStack(any(ArmorAttachmentType.class))).thenAnswer(call -> Optional.of(new ItemStack(items.get(call.<InfoType>getArgument(0)))));
    }

    @AfterAll
    static void releaseMocks()
    {
        jetpacks.close();
        utils.close();
        content.close();
    }

    private static ArmorAttachmentType attachment(String name, String... lines)
    {
        ArmorAttachmentType type = new ArmorAttachmentType();
        load(type, EnumType.ARMOR_ATTACHMENT, name, lines);
        return type;
    }

    private static ArmorType armor(String name, String... lines)
    {
        ArmorType type = new ArmorType();
        load(type, EnumType.ARMOR, name, lines);
        return type;
    }

    private static void load(InfoType type, EnumType kind, String name, String... lines)
    {
        List<String> all = new ArrayList<>(List.of("ShortName " + name, "Name " + name, "Type Body"));
        all.addAll(List.of(lines));
        type.load(new TypeFile(name, kind, PACK, all));
        type.onItemRegistration(name.toLowerCase(java.util.Locale.ROOT));
    }

    private static List<ArmorAttachmentType> worn(ItemStack armor, ArmorType type)
    {
        return ArmorAttachments.getAttached(type, ItemStackData.view(armor));
    }

    @Test
    void anAttachmentCanAddToTheNameOfThePieceThatWearsIt()
    {
        ArmorAttachmentType rank = attachment("suffixRank", "Point rank", "Tint 1 2 3", "NameSuffix Staff Sergeant");
        ArmorAttachmentType division = attachment("suffixDivision", "Point collar", "Tint 1 2 3", "NameSuffix Guard Division");
        ArmorAttachmentType cuffTitle = attachment("suffixCuffTitle", "Point cuff", "Tint 1 2 3", "NameSuffix Guard Division");
        Component name = Component.literal("Field Tunic");
        assertEquals("Field Tunic", ArmorAttachments.getName(name, List.of(red, badge), List.of()).getString());
        assertEquals("Field Tunic (Staff Sergeant)", ArmorAttachments.getName(name, List.of(badge, rank), List.of(rank)).getString());
        assertEquals("Field Tunic (Staff Sergeant, Guard Division)", ArmorAttachments.getName(name, List.of(rank, division, red, cuffTitle), List.of()).getString());
    }

    @Test
    void aBranchIsNamedAfterTheRankAndOnlyWhenItIsNotTheDefault()
    {
        ArmorAttachmentType rank = attachment("suffixRank", "Point rank", "Tint 1 2 3", "NameSuffix Staff Sergeant");
        ArmorAttachmentType infantry = attachment("suffixInfantry", "Point piping", "Tint 1 2 3", "NameSuffix Infantry", "HideDefaultNameSuffix true");
        ArmorAttachmentType armoured = attachment("suffixArmoured", "Point piping", "Tint 4 5 6", "NameSuffix Armoured Troops", "HideDefaultNameSuffix true");
        Component name = Component.literal("Field Tunic");
        assertEquals("Field Tunic", ArmorAttachments.getName(name, List.of(infantry), List.of(infantry)).getString());
        assertEquals("Field Tunic (Staff Sergeant)", ArmorAttachments.getName(name, List.of(infantry, rank), List.of(infantry)).getString());
        assertEquals("Field Tunic (Staff Sergeant, Armoured Troops)", ArmorAttachments.getName(name, List.of(armoured, rank), List.of(infantry)).getString());
        assertEquals("Field Tunic (Infantry)", ArmorAttachments.getName(name, List.of(infantry), List.of()).getString());
    }

    @Test
    void definitionsNameAPointAndWhatIsShownThere()
    {
        assertEquals("piping", red.getPoint());
        assertEquals(0xC81EFF, red.getTint(), "channels end at 255");
        assertNull(badge.getTint());
        assertEquals(new ArmorPatch.Area(10F, 20F, 30F, 40F), badge.getPatches(List.of("m36")).get(0).area());
        assertTrue(badge.getPatches(List.of("other")).isEmpty());
        assertEquals("mask", tunic.getTintMasks("piping", null).get(0).textureName());
        assertEquals(List.of("m36"), tunic.getAttachmentLayouts());
        assertEquals(EnumType.ARMOR_ATTACHMENT, EnumType.getType("armorAttachments").orElseThrow());
        assertEquals(EnumType.ARMOR_ATTACHMENT, EnumType.getType("armourAttachments").orElseThrow());
    }

    @Test
    void aPieceTakesWhatItCanShow()
    {
        assertTrue(ArmorAttachments.fits(red, tunic, null, List.of(), false));
        assertFalse(ArmorAttachments.fits(red, tunic, null, List.of(white), false), "one attachment at a point is enough");
        assertTrue(ArmorAttachments.fits(badge, tunic, null, List.of(red, badge), false), "this point takes two");
        assertFalse(ArmorAttachments.fits(badge, tunic, null, List.of(badge, badge), false));
        assertFalse(ArmorAttachments.fits(strangeBadge, tunic, null, List.of(), false), "it has no image for this layout");
        assertFalse(ArmorAttachments.fits(red, armor("attachmentPlain"), null, List.of(), false));
    }

    @Test
    void attachmentsComeOffAsTheyWentOn()
    {
        ItemStack armor = new ItemStack(Items.IRON_CHESTPLATE);
        ItemStackData.update(armor, tag -> tag.putInt("Own", 1));
        ItemStack untouched = armor.copy();
        ItemStack dyes = new ItemStack(Items.RED_DYE, 3);
        ItemStackData.update(dyes, tag -> tag.putInt("Kept", 7));

        ArmorAttachments.attach(armor, tunic, dyes, registries);
        ArmorAttachments.attach(armor, tunic, new ItemStack(Items.GOLD_NUGGET), registries);

        assertEquals(2, dyes.getCount());
        assertEquals(List.of(red, badge), worn(armor, tunic));
        assertTrue(ArmorAttachments.detachLast(armor, tunic, registries).is(Items.GOLD_NUGGET));
        ItemStack taken = ArmorAttachments.detachLast(armor, tunic, registries);
        assertEquals(1, taken.getCount());
        assertTrue(ItemStackData.isSameItemSameData(dyes, taken));
        assertTrue(ItemStackData.isSameItemSameData(untouched, armor));
        assertTrue(ArmorAttachments.detachLast(armor, tunic, registries).isEmpty());
    }

    @Test
    void attachmentsAreDrawnInTheOrderOfThePoints()
    {
        List<ArmorAttachmentType> ordered = List.of(white, badge, strangeBadge);
        assertSame(ordered, tunic.inDrawOrder(ordered));
        assertEquals(List.of(white, badge, strangeBadge), tunic.inDrawOrder(List.of(badge, white, strangeBadge)));
        assertEquals(List.of(white, strangeBadge, badge), tunic.inDrawOrder(List.of(strangeBadge, badge, white)));
        assertEquals(List.of(white, pouch), tunic.inDrawOrder(List.of(pouch, white)));
    }

    @Test
    void aDefaultAttachmentStaysOffOnceItIsTakenOff()
    {
        ItemStack armor = new ItemStack(Items.IRON_CHESTPLATE);
        assertEquals(List.of(white), worn(armor, whiteTunic), "the one that does not fit is left out");

        assertTrue(ArmorAttachments.detachLast(armor, whiteTunic, registries).is(Items.WHITE_DYE));

        assertEquals(List.of(), worn(armor, whiteTunic));
        assertTrue(ArmorAttachments.detachLast(armor, whiteTunic, registries).isEmpty());
        ArmorAttachments.attach(armor, whiteTunic, new ItemStack(Items.RED_DYE), registries);
        assertEquals(List.of(red), worn(armor, whiteTunic));
    }

    @Test
    void aMaskCanBelongToOnePaintjob()
    {
        ArmorType painted = armor("attachmentMaskPaintjobs", "AttachmentPoint piping", "PaintjobName Green", "AdvPaintJob Grey icon texture gray 1", "AdvPaintJob Black icon texture2 black 1",
            "TintMask piping straps 0 0 10 10", "TintMask piping tabs 20 0 10 10 grey", "TintMask piping lost 40 0 10 10 missing");
        assertEquals(List.of("straps"), masks(painted, "Green"));
        assertEquals(List.of("straps", "tabs"), masks(painted, "Grey"));
        assertEquals(List.of("straps"), masks(painted, "Black"));
        assertEquals(List.of(), painted.getTintMasks("breast", null));
        assertTrue(painted.takesAttachment(red, null));
    }

    @Test
    void aPaintjobCanShowAnotherCut()
    {
        ArmorType painted = armor("attachmentLayoutPaintjobs", "AttachmentPoint breast", "AttachmentLayout M36", "PaintjobName Green", "AdvPaintJob Grey icon texture gray 1", "AdvPaintJob Black icon texture2 black 1",
            "PaintjobLayout grey M40 collar", "PaintjobLayout missing m36", "DefaultAttachment iron_nugget Grey", "Replaces attachmentGreyBadge Grey iron_nugget");
        Paintjob grey = painted.findPaintjob("Grey");
        assertEquals(List.of("m40", "collar"), painted.getAttachmentLayouts(grey));
        assertEquals(List.of("m36"), painted.getAttachmentLayouts(painted.findPaintjob("Black")));
        assertEquals(List.of("m36"), painted.getAttachmentLayouts(null));

        assertTrue(ArmorAttachments.fits(strangeBadge, painted, grey, List.of(), false));
        assertFalse(ArmorAttachments.fits(strangeBadge, painted, null, List.of(), false), "it has no image for the other paintjobs");
        assertEquals(List.of(strangeBadge), painted.getDefaultAttachments(grey));
        assertEquals(List.of(strangeBadge), painted.getReplacedAttachments("attachmentgreybadge"));

        ItemStack armor = new ItemStack(Items.IRON_CHESTPLATE);
        ArmorAttachments.equip(armor, painted, strangeBadge, new ItemStack(Items.IRON_NUGGET), registries);
        assertEquals(List.of(), worn(armor, painted));
        ArmorAttachments.equip(armor, painted, badge, new ItemStack(Items.GOLD_NUGGET), registries);
        assertEquals(List.of(badge), worn(armor, painted));
    }

    private static List<String> masks(ArmorType type, String paintjob)
    {
        return type.getTintMasks("piping", type.findPaintjob(paintjob)).stream().map(ArmorPatch::textureName).toList();
    }

    @Test
    void aPaintjobCanHaveItsOwnDefault()
    {
        ArmorType painted = armor("attachmentTunicPaintjobs", "AttachmentPoint piping", "AttachmentPoint breast", "TintMask Piping mask 690 30 330 40", "AttachmentLayout M36", "AttachmentLayout M40", "PaintjobName Green",
            "AdvPaintJob Grey icon texture gray 1", "AdvPaintJob Black icon texture2 black 1", "DefaultAttachment white_dye", "DefaultAttachment red_dye grey", "DefaultAttachment gold_nugget Grey", "DefaultAttachment gold_nugget missing");
        assertEquals(List.of(white), painted.getDefaultAttachments(null));
        assertEquals(List.of(white), painted.getDefaultAttachments(painted.findPaintjob("Black")));
        assertEquals(List.of(red, badge), painted.getDefaultAttachments(painted.findPaintjob("Grey")), "it takes the place of the general one at its point");

        ItemStack armor = new ItemStack(Items.LEATHER_CHESTPLATE);
        assertEquals(List.of(white), worn(armor, painted));
        painted.applyPaintjobToStack(armor, painted.findPaintjob("Grey"));
        assertEquals(List.of(red, badge), worn(armor, painted));
        ArmorAttachments.detachLast(armor, painted, registries);
        assertEquals(List.of(red), worn(armor, painted), "the first change starts from the defaults of the paintjob");
    }

    @Test
    void anAttachmentThatNoLongerExistsStaysOnThePiece()
    {
        ItemStack armor = new ItemStack(Items.IRON_CHESTPLATE);
        ArmorAttachments.attach(armor, tunic, new ItemStack(Items.RED_DYE), registries);
        ArmorAttachments.attach(armor, tunic, new ItemStack(Items.GOLD_NUGGET), registries);
        ItemStackData.update(armor, tag ->
        {
            ListTag saved = tag.getList(ArmorAttachments.NBT_ATTACHMENTS, Tag.TAG_COMPOUND);
            saved.getCompound(1).putString("id", "flansmod:removed_badge");
        });

        assertEquals(List.of(red), worn(armor, tunic));
        assertTrue(ArmorAttachments.detachLast(armor, tunic, registries).is(Items.RED_DYE), "the one below it still comes off");
        ItemStack before = armor.copy();
        assertTrue(ArmorAttachments.detachLast(armor, tunic, registries).isEmpty());
        assertTrue(ItemStackData.isSameItemSameData(before, armor));
    }

    @Test
    void oneAttachmentCanBeTakenFromBelowTheOthers()
    {
        ItemStack armor = new ItemStack(Items.IRON_CHESTPLATE);
        ArmorAttachments.attach(armor, tunic, new ItemStack(Items.RED_DYE), registries);
        ArmorAttachments.attach(armor, tunic, new ItemStack(Items.GOLD_NUGGET), registries);

        assertTrue(ArmorAttachments.detach(armor, tunic, red, registries).is(Items.RED_DYE));
        assertEquals(List.of(badge), worn(armor, tunic));
        assertTrue(ArmorAttachments.detach(armor, tunic, red, registries).isEmpty());
    }

    @Test
    void whatALoadoutNamesReplacesTheDefaultOnly()
    {
        ItemStack armor = new ItemStack(Items.IRON_CHESTPLATE);
        ArmorAttachments.equip(armor, whiteTunic, red, new ItemStack(Items.RED_DYE), registries);
        assertEquals(List.of(red), worn(armor, whiteTunic));

        ArmorAttachments.equip(armor, whiteTunic, white, new ItemStack(Items.WHITE_DYE), registries);
        ArmorAttachments.equip(armor, whiteTunic, strangeBadge, new ItemStack(Items.IRON_NUGGET), registries);
        assertEquals(List.of(red), worn(armor, whiteTunic), "the piece's own attachment comes before that of the class, and nothing goes on that does not fit");

        ItemStack medals = new ItemStack(Items.IRON_CHESTPLATE);
        ArmorAttachments.equip(medals, whiteTunic, badge, new ItemStack(Items.GOLD_NUGGET), registries);
        assertEquals(List.of(white, badge), worn(medals, whiteTunic), "a default at another point stays");
        ArmorAttachments.equip(medals, whiteTunic, red, new ItemStack(Items.RED_DYE), registries);
        assertEquals(List.of(badge, red), worn(medals, whiteTunic), "it can still be replaced after another attachment went on");
        ArmorAttachments.equip(medals, whiteTunic, white, new ItemStack(Items.WHITE_DYE), registries);
        assertEquals(List.of(badge, red), worn(medals, whiteTunic), "what the loadout put on stays");

        ItemStack named = new ItemStack(Items.IRON_CHESTPLATE);
        ArmorAttachments.equip(named, whiteTunic, white, new ItemStack(Items.WHITE_DYE), registries);
        ArmorAttachments.equip(named, whiteTunic, red, new ItemStack(Items.RED_DYE), registries);
        assertEquals(List.of(white), worn(named, whiteTunic), "a named attachment stays, even when it is the same as the default");
    }

    @Test
    void aChoiceTakesThePlaceOfEverythingAtItsPoint()
    {
        ItemStack armor = new ItemStack(Items.IRON_CHESTPLATE);
        ArmorAttachments.equip(armor, whiteTunic, badge, new ItemStack(Items.GOLD_NUGGET), registries);

        ArmorAttachments.replace(armor, whiteTunic, "piping", List.of(red), registries);
        assertEquals(List.of(red, badge), worn(armor, whiteTunic), "it takes the place in the order too");
        ArmorAttachments.replace(armor, whiteTunic, "piping", List.of(), registries);
        assertEquals(List.of(badge), worn(armor, whiteTunic), "the default stays off");
        ArmorAttachments.replace(armor, whiteTunic, "breast", List.of(badge, strangeBadge, red, badge, badge), registries);
        assertEquals(List.of(badge, badge), worn(armor, whiteTunic), "only what fits, and as many as there is room for");
    }

    @Test
    void aChoiceLeavesTheJetpackOn()
    {
        ItemStack armor = new ItemStack(Items.IRON_CHESTPLATE);
        ArmorAttachments.attach(armor, backTunic, new ItemStack(Items.ELYTRA), registries);

        ArmorAttachments.replace(armor, backTunic, "back", List.of(), registries);
        assertNotNull(JetpackAttachment.getAttached(armor));
        ArmorAttachments.replace(armor, backTunic, "back", List.of(pouch), registries);
        assertNotNull(JetpackAttachment.getAttached(armor));
        assertEquals(List.of(), worn(armor, backTunic), "the jetpack takes the room");
    }

    @Test
    void aPieceNamesTheColoursItsTextureShows()
    {
        ArmorType painted = armor("attachmentTunicPainted", "AttachmentPoint piping", "TintMask Piping mask 690 30 330 40", "PaintedAttachment white_dye");
        assertTrue(painted.isPainted(white));
        assertFalse(painted.isPainted(red));
        assertFalse(whiteTunic.isPainted(white), "a default need not be painted");
    }

    @Test
    void anAttachmentBringsItsOwnMasksForAColour()
    {
        ArmorType straps = armor("attachmentTunicStraps", "AttachmentPoint piping", "AttachmentPoint breast", "AttachmentLayout M36", "TintMask piping strap 0 0 10 10", "TintMask piping tab 20 0 10 10");
        ArmorAttachmentType rank = attachment("attachmentRank", "Point breast", "Patch m36 cords 0 0 10 10", "TintMask Piping M36 edge 0 0 10 10", "TintMask piping m40 edge40 0 0 10 10",
            "TintMask piping m36 unreadable 0 0 10");
        assertEquals(List.of(), ArmorAttachments.getOwnTintMasks(straps.getAttachmentLayouts(), List.of(red, badge), "piping"));
        List<ArmorPatch> own = ArmorAttachments.getOwnTintMasks(straps.getAttachmentLayouts(), List.of(red, rank), "piping");
        assertEquals(List.of("edge"), names(own));
        assertEquals(List.of(), ArmorAttachments.getOwnTintMasks(straps.getAttachmentLayouts(), List.of(rank), "breast"));

        assertEquals(List.of("tab"), names(straps.getTintMasks("piping", null, own)), "the one on the same area makes way");
        assertEquals(List.of("strap", "tab"), names(straps.getTintMasks("piping", null, List.of())));
    }

    private static List<String> names(List<ArmorPatch> masks)
    {
        return masks.stream().map(ArmorPatch::textureName).toList();
    }

    @Test
    void aMergedPieceLeavesOffWhatItsDefinitionDidNotWear() throws ReflectiveOperationException
    {
        ArmorType merged = armor("attachmentTunicLess", "AttachmentPoint piping", "AttachmentPoint breast", "TintMask piping mask 690 30 330 40", "AttachmentLayout M36", "DefaultAttachment white_dye",
            "PaintjobName Green", "Replaces attachmentTunicBare Green -white_dye", "Replaces attachmentTunicOnly Green gold_nugget -white_dye", "Replaces attachmentTunicBoth Green gold_nugget");
        assertEquals(List.of("attachmenttunicbare", "attachmenttuniconly", "attachmenttunicboth"), merged.getReadyMade().stream().map(PaintedType::mergedName).toList());
        assertTrue(merged.hasReplacedAttachments("attachmenttunicbare"));
        assertEquals(List.of(badge), merged.getReplacedAttachments("attachmenttuniconly"));
        assertEquals(List.of(white), merged.getReplacedWithout("attachmenttuniconly"));

        utils.when(() -> ModUtils.getItem(merged)).thenReturn(Optional.of(Items.IRON_CHESTPLATE));
        for (Map.Entry<String, List<ArmorAttachmentType>> old : Map.of("attachmenttunicbare", List.<ArmorAttachmentType>of(), "attachmenttuniconly", List.of(badge)).entrySet())
        {
            ReplacedArmorItem item = replaced(merged, old.getKey());
            assertEquals(old.getValue(), item.getDefaultAttachments());
            assertEquals(old.getValue(), worn(item.convert(new ItemStack(Items.LEATHER_CHESTPLATE)), merged));
        }
    }

    @Test
    void aPieceHasAColourForAPointWithoutOne()
    {
        ArmorType bare = armor("attachmentTunicBare", "AttachmentPoint piping", "AttachmentPoint breast", "TintMask Piping mask 690 30 330 40", "PaintjobName Green",
            "AdvPaintJob Grey icon texture gray 1", "AdvPaintJob Black icon texture2 black 1", "BareTint Piping 1 2 300", "BareTint piping 0 0 4 grey", "BareTint breast 1 1 1",
            "BareTint piping 1 1 1 missing", "BareTint piping a b c");
        assertEquals(Set.of("piping"), bare.getBareTintPoints(), "a point without a mask shows no colour");
        assertEquals(0x0102FF, bare.getBareTint("piping", null));
        assertEquals(0x0102FF, bare.getBareTint("piping", bare.findPaintjob("Green")));
        assertEquals(4, bare.getBareTint("piping", bare.findPaintjob("Grey")));
        assertEquals(0x0102FF, bare.getBareTint("piping", bare.findPaintjob("Black")));
        assertNull(whiteTunic.getBareTint("piping", null));
    }

    @Test
    void aModelFitsTheLayoutsItHasAPlaceFor()
    {
        assertTrue(pouch.showsModel(List.of("anything")), "without places of its own it sits right everywhere");
        assertNull(pouch.getModelOffset(List.of("anything")));
        assertTrue(helmetLamp.showsModel(List.of("m36")));
        assertTrue(helmetLamp.showsModel(List.of("helmet")), "it has a model of its own for that layout");
        assertEquals("helmet", helmetLamp.findModelLayout(List.of("m36", "helmet")));
        assertNull(helmetLamp.findModelLayout(List.of("m36")));
        assertFalse(helmetLamp.showsModel(List.of("m40")), "a line that cannot be read places nothing");
        assertEquals(new Vector3f(1F, -2.5F, 3F), helmetLamp.getModelOffset(List.of("m36")));
        assertEquals(0.5F, helmetLamp.getModelScale());
        assertFalse(red.showsModel(List.of("m36")), "it has no model");
        assertTrue(ArmorAttachments.fits(pouch, backTunic, null, List.of(), false));
        assertFalse(ArmorAttachments.fits(pouch, tunic, null, List.of(), false), "the piece has no such point");
    }

    @Test
    void aPieceCanHaveSeveralLayouts()
    {
        ArmorType both = armor("attachmentTunicBoth", "AttachmentPoint piping", "AttachmentPoint breast", "AttachmentLayout Collar m40", "AttachmentLayout M36 collar");
        assertEquals(List.of("collar", "m40", "m36"), both.getAttachmentLayouts());
        assertEquals("badge40", badge.getPatches(both.getAttachmentLayouts()).get(0).textureName(), "only the images of the first layout it knows are drawn");
        assertEquals(new Vector3f(1F, -2.5F, 3F), helmetLamp.getModelOffset(both.getAttachmentLayouts()));
        assertTrue(ArmorAttachments.fits(strangeBadge, both, null, List.of(), false));
        assertTrue(ArmorAttachments.fits(helmetLamp, both, null, List.of(), false));
        assertTrue(armor("attachmentTunicNone").getAttachmentLayouts().isEmpty());
    }

    @Test
    void aJetpackIsKeptWithTheOtherAttachments()
    {
        ItemStack armor = new ItemStack(Items.IRON_CHESTPLATE);
        ItemStack untouched = armor.copy();
        ItemStack jetpack = new ItemStack(Items.ELYTRA);
        ItemStackData.update(jetpack, tag -> tag.putInt("Worn", 7));
        ItemStack original = jetpack.copy();

        ArmorAttachments.attach(armor, tunic, jetpack, registries);
        ArmorAttachments.attach(armor, tunic, new ItemStack(Items.RED_DYE), registries);

        assertTrue(jetpack.isEmpty());
        assertNotNull(JetpackAttachment.getAttached(armor));
        assertFalse(ArmorAttachments.hasRoomForJetpack(tunic, ItemStackData.view(armor)));
        assertEquals(List.of(red), worn(armor, tunic), "it is no attachment of the piece's own points");
        ItemStack taken = ArmorAttachments.detachJetpack(armor, tunic, registries);
        assertTrue(ItemStackData.isSameItemSameData(original, taken));
        assertNull(JetpackAttachment.getAttached(armor));
        assertEquals(List.of(red), worn(armor, tunic));
        assertTrue(ArmorAttachments.detachLast(armor, tunic, registries).is(Items.RED_DYE));
        assertTrue(ItemStackData.isSameItemSameData(untouched, armor));
    }

    @Test
    void aJetpackOfAnOlderVersionIsReadAndJoinsTheOthers()
    {
        ItemStack armor = withOldJetpack("minecraft:elytra");
        assertNotNull(JetpackAttachment.getAttached(armor));
        assertEquals(List.of(white), worn(armor, whiteTunic), "the defaults are still those of the definition");
        assertEquals(2, ArmorAttachments.getItems(armor, whiteTunic, registries).size());

        assertTrue(ArmorAttachments.detach(armor, whiteTunic, white, registries).is(Items.WHITE_DYE));

        assertFalse(ItemStackData.view(armor).contains(ArmorAttachments.NBT_OLD_JETPACK));
        assertNotNull(JetpackAttachment.getAttached(armor));
        assertEquals(List.of(), worn(armor, whiteTunic));
        assertTrue(ArmorAttachments.detachJetpack(armor, whiteTunic, registries).is(Items.ELYTRA));
        assertNull(JetpackAttachment.getAttached(armor));
        assertEquals(List.of(), worn(armor, whiteTunic), "what was taken off does not come back with it");
    }

    @Test
    void aJetpackThatNoLongerExistsStaysOnThePiece()
    {
        ItemStack armor = withOldJetpack("flansmod:removed_jetpack");
        ItemStack before = armor.copy();
        assertNull(JetpackAttachment.getAttached(armor));
        assertTrue(ArmorAttachments.detachJetpack(armor, tunic, registries).isEmpty());
        assertTrue(ArmorAttachments.detachLast(armor, tunic, registries).isEmpty());
        assertTrue(ItemStackData.isSameItemSameData(before, armor));

        ArmorAttachments.attach(armor, tunic, new ItemStack(Items.RED_DYE), registries);
        assertEquals("flansmod:removed_jetpack", ItemStackData.view(armor).getList(ArmorAttachments.NBT_ATTACHMENTS, Tag.TAG_COMPOUND).getCompound(0).getString("id"));
    }

    private static ItemStack withOldJetpack(String id)
    {
        ItemStack armor = new ItemStack(Items.IRON_CHESTPLATE);
        CompoundTag saved = ItemStackData.save(new ItemStack(Items.ELYTRA), registries);
        saved.putString("id", id);
        ItemStackData.update(armor, tag -> tag.put(ArmorAttachments.NBT_OLD_JETPACK, saved));
        return armor;
    }

    @Test
    void theBackTakesAJetpackOrAnAttachment()
    {
        ItemStack armor = new ItemStack(Items.IRON_CHESTPLATE);
        assertEquals(List.of("piping", "back"), ArmorAttachments.getFreePoints(backTunic, ItemStackData.view(armor)));
        ArmorAttachments.attach(armor, backTunic, new ItemStack(Items.LEATHER), registries);
        assertFalse(ArmorAttachments.hasRoomForJetpack(backTunic, ItemStackData.view(armor)));

        List<ItemStack> removed = ArmorAttachments.makeRoom(armor, backTunic, ArmorAttachments.POINT_BACK, true, registries);
        assertEquals(1, removed.size());
        assertTrue(removed.get(0).is(Items.LEATHER));
        ArmorAttachments.attach(armor, backTunic, new ItemStack(Items.ELYTRA), registries);
        assertEquals(List.of("piping"), ArmorAttachments.getFreePoints(backTunic, ItemStackData.view(armor)));
        assertFalse(ArmorAttachments.fits(pouch, backTunic, null, List.of(), true));

        removed = ArmorAttachments.makeRoom(armor, backTunic, ArmorAttachments.POINT_BACK, false, registries);
        assertEquals(1, removed.size());
        assertTrue(removed.get(0).is(Items.ELYTRA));
        assertTrue(ArmorAttachments.hasRoomForJetpack(backTunic, ItemStackData.view(armor)));
    }

    @Test
    void roomIsMadeOnlyAtAFullPoint()
    {
        ItemStack armor = new ItemStack(Items.IRON_CHESTPLATE);
        ArmorAttachments.attach(armor, tunic, new ItemStack(Items.RED_DYE), registries);
        ArmorAttachments.attach(armor, tunic, new ItemStack(Items.GOLD_NUGGET), registries);

        assertTrue(ArmorAttachments.makeRoom(armor, tunic, "breast", false, registries).isEmpty(), "one more fits");
        List<ItemStack> removed = ArmorAttachments.makeRoom(armor, tunic, "piping", false, registries);
        assertEquals(1, removed.size());
        assertTrue(removed.get(0).is(Items.RED_DYE));
        assertEquals(List.of(badge), worn(armor, tunic));
    }

    @Test
    void aJetpackOfTheLoadoutKeepsTheDefaultsReplaceable()
    {
        ItemStack armor = new ItemStack(Items.IRON_CHESTPLATE);
        ArmorAttachments.attach(armor, whiteTunic, new ItemStack(Items.ELYTRA), registries);
        ArmorAttachments.equip(armor, whiteTunic, red, new ItemStack(Items.RED_DYE), registries);

        assertEquals(List.of(red), worn(armor, whiteTunic));
        assertNotNull(JetpackAttachment.getAttached(armor));
    }

    @Test
    void aMergedPieceKeepsWhatItsDefinitionWore() throws ReflectiveOperationException
    {
        ArmorType merged = armor("attachmentTunicMerged", "AttachmentPoint piping", "AttachmentPoint Breast 2", "TintMask Piping mask 690 30 330 40", "AttachmentLayout M36", "DefaultAttachment white_dye",
            "PaintjobName Green", "Replaces attachmentTunicPlain", "Replaces attachmentTunicBadge Green gold_nugget", "Replaces attachmentTunicRed Green red_dye gold_nugget missing", "Replaces attachmentTunicTwin Green gold_nugget red_dye");
        assertFalse(merged.hasReplacedAttachments("attachmenttunicplain"));
        assertTrue(merged.hasReplacedAttachments("attachmenttunicbadge"));
        assertEquals(List.of(), merged.getReplacedAttachments("attachmenttunicplain"));
        assertEquals(List.of(red, badge), merged.getReplacedAttachments("attachmenttunicred"), "one that does not exist is left out");

        assertEquals(List.of("attachmenttunicbadge", "attachmenttunicred"), merged.getReadyMade().stream().map(PaintedType::mergedName).toList(),
            "the creative tab shows the one without attachments of its own as the piece itself, and those that look the same once");

        assertEquals(List.of(white), replaced(merged, "attachmenttunicplain").getDefaultAttachments());
        assertEquals(List.of(white, badge), replaced(merged, "attachmenttunicbadge").getDefaultAttachments());
        ReplacedArmorItem old = replaced(merged, "attachmenttunicred");
        assertEquals(List.of(red, badge), old.getDefaultAttachments(), "its own one takes the place of the default at a full point");

        utils.when(() -> ModUtils.getItem(merged)).thenReturn(Optional.of(Items.IRON_CHESTPLATE));
        assertEquals(old.getDefaultAttachments(), worn(old.convert(new ItemStack(Items.LEATHER_CHESTPLATE)), merged));
        assertFalse(ArmorAttachments.hasOwn(ItemStackData.view(replaced(merged, "attachmenttunicplain").convert(new ItemStack(Items.LEATHER_CHESTPLATE)))));

        ItemStack ofAClass = old.convert(new ItemStack(Items.LEATHER_CHESTPLATE));
        ArmorAttachments.equip(ofAClass, merged, white);
        assertEquals(List.of(badge, white), worn(ofAClass, merged), "what a class names takes the place of what the old piece wore");
        ArmorAttachments.equip(ofAClass, merged, red);
        assertEquals(List.of(badge, white), worn(ofAClass, merged), "but not of what the class named before");

        ItemStack bare = new ItemStack(Items.LEATHER_CHESTPLATE);
        ArmorAttachments.detachLast(bare, merged, registries);
        assertEquals(List.of(), worn(old.convert(bare), merged), "what a player took off stays off");
    }

    private static ReplacedArmorItem replaced(ArmorType type, String oldName) throws ReflectiveOperationException
    {
        ReplacedArmorItem item = mock(ReplacedArmorItem.class, CALLS_REAL_METHODS);
        set(item, ReplacedArmorItem.class, "paintjob", type.getDefaultPaintjob());
        set(item, ReplacedArmorItem.class, "oldName", oldName);
        set(item, ReplacedArmorItem.class.getSuperclass(), "configType", type);
        return item;
    }

    private static void set(Object target, Class<?> owner, String name, Object value) throws ReflectiveOperationException
    {
        var field = owner.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    @Test
    void loadoutsNameAttachmentsAfterAPlus()
    {
        assertEquals(List.of(tunic, red, badge), JetpackAttachment.getLoadoutTypes("attachmentTunic+red_dye+gold_nugget", PACK));

        PlayerClass gunner = new PlayerClass();
        gunner.load(new TypeFile("attachmentGunner", EnumType.PLAYER_CLASS, PACK, List.of("ShortName attachmentGunner", "Chest attachmentTunic", "ArmourAttachment red_dye", "ArmourAttachment gold_nugget For=winter,summer")));
        assertEquals(2, gunner.getArmourAttachments().size());
        assertEquals("red_dye", gunner.getArmourAttachments().get(0).attachment());
        assertEquals(List.of("winter", "summer"), gunner.getArmourAttachments().get(1).uniforms());
    }
}
