package com.flansmodultimate.common.item;

import com.flansmodultimate.common.types.ArmorAttachmentType;
import com.flansmodultimate.common.types.ArmorPatch;
import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.PlayerClass;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.content.ContentManager;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.platform.PlatformPaths;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.flansmodultimate.platform.item.ItemStackData;
import com.flansmodultimate.util.DynamicReference;
import com.flansmodultimate.util.ModUtils;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import net.minecraft.core.HolderLookup;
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
    private static HolderLookup.Provider registries;
    private static ArmorAttachmentType red;
    private static ArmorAttachmentType white;
    private static ArmorAttachmentType badge;
    private static ArmorAttachmentType strangeBadge;
    private static ArmorType tunic;
    private static ArmorType whiteTunic;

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
        content.when(ContentManager::getShortnameReferences).thenReturn(Map.of(PACK, Map.of("tunic", new DynamicReference("tunic"))));

        red = attachment("red_dye", "Point Piping", "Tint 200 30 300");
        white = attachment("white_dye", "Point piping", "Tint 255 255 255");
        badge = attachment("gold_nugget", "Point breast", "Patch M36 badge 10 20 30 40", "Patch m40 badge40 1 2 3 4");
        strangeBadge = attachment("iron_nugget", "Point breast", "Patch m40 badge40 1 2 3 4");
        String[] points = {"AttachmentPoint piping", "AttachmentPoint Breast 2", "TintMask Piping mask 690 30 330 40", "AttachmentLayout M36"};
        tunic = armor("attachmentTunic", points);
        List<String> withDefault = new ArrayList<>(List.of(points));
        withDefault.addAll(List.of("DefaultAttachment white_dye", "DefaultAttachment iron_nugget"));
        whiteTunic = armor("attachmentTunicWhite", withDefault.toArray(String[]::new));

        Map<InfoType, Item> items = Map.of(red, Items.RED_DYE, white, Items.WHITE_DYE, badge, Items.GOLD_NUGGET, strangeBadge, Items.IRON_NUGGET);
        utils = mockStatic(ModUtils.class, CALLS_REAL_METHODS);
        utils.when(() -> ModUtils.getItemStack(any(ArmorAttachmentType.class))).thenAnswer(call -> Optional.of(new ItemStack(items.get(call.<InfoType>getArgument(0)))));
    }

    @AfterAll
    static void releaseMocks()
    {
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
    void definitionsNameAPointAndWhatIsShownThere()
    {
        assertEquals("piping", red.getPoint());
        assertEquals(0xC81EFF, red.getTint(), "channels end at 255");
        assertNull(badge.getTint());
        assertEquals(new ArmorPatch.Area(10F, 20F, 30F, 40F), badge.getPatches("m36").get(0).area());
        assertTrue(badge.getPatches("other").isEmpty());
        assertEquals("mask", tunic.getTintMasks("piping").get(0).textureName());
        assertEquals("m36", tunic.getAttachmentLayout());
        assertEquals(EnumType.ARMOR_ATTACHMENT, EnumType.getType("armorAttachments").orElseThrow());
        assertEquals(EnumType.ARMOR_ATTACHMENT, EnumType.getType("armourAttachments").orElseThrow());
    }

    @Test
    void aPieceTakesWhatItCanShow()
    {
        assertTrue(ArmorAttachments.fits(red, tunic, List.of()));
        assertFalse(ArmorAttachments.fits(red, tunic, List.of(white)), "one attachment at a point is enough");
        assertTrue(ArmorAttachments.fits(badge, tunic, List.of(red, badge)), "this point takes two");
        assertFalse(ArmorAttachments.fits(badge, tunic, List.of(badge, badge)));
        assertFalse(ArmorAttachments.fits(strangeBadge, tunic, List.of()), "it has no image for this layout");
        assertFalse(ArmorAttachments.fits(red, armor("attachmentPlain"), List.of()));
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
