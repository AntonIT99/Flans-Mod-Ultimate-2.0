package com.flansmodultimate.common.types;

import com.flansmodultimate.common.item.IPaintableItem;
import com.flansmodultimate.common.item.JetpackAttachment;
import com.flansmodultimate.common.item.ReplacedArmorItem;
import com.flansmodultimate.common.paintjob.Paintjob;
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

import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** Armour pieces in several colours, how definitions name them, and what becomes of the pieces merged into them. */
class ArmorPaintjobsTest
{
    private static final ContentPack PACK = new ContentPack("Paintjob Test", Path.of("build/test-packs/armor-paintjobs"));

    @TempDir
    static Path gameFolder;
    private static MockedStatic<ContentManager> content;
    private static ArmorType tunic;
    private static ArmorType jetpack;

    /** Looking up a piece asks the content manager, which reads the game and config folders as it initializes. */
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
        content.when(ContentManager::getShortnameReferences).thenReturn(Map.of(PACK, Map.of("painttunicfeldgrau", new DynamicReference("painttunicfeldgrau"))));

        tunic = armor("paintTunicFeldgrau", "Icon tunicGreen", "ArmourTexture tunicGreenTexture", "PaintjobName Feldgrau", "AdvPaintJob Steingrau tunicGray tunicGrayTexture gray 1",
            "AdvPaintJob Field_Blue tunicBlue tunicBlueTexture", "Replaces paintTunic Steingrau", "Replaces paintTunicOld");
        jetpack = armor("paintJetpack");
        tunic.getReplacedNames()
            .forEach((oldName, paintjob) -> InfoType.registerReplacement(oldName, new PaintedType(tunic, paintjob.isBlank() ? tunic.getDefaultPaintjob() : tunic.findPaintjob(paintjob))));
    }

    @AfterAll
    static void releaseContentManager()
    {
        content.close();
    }

    private static ArmorType armor(String name, String... lines)
    {
        List<String> all = new ArrayList<>(List.of("ShortName " + name, "Name " + name, "Type Body"));
        all.addAll(List.of(lines));
        ArmorType type = new ArmorType();
        type.load(new TypeFile(name, EnumType.ARMOR, PACK, all));
        type.onItemRegistration(type.getOriginalShortName().toLowerCase(Locale.ROOT));
        return type;
    }

    private static Paintjob paintjobOf(String reference)
    {
        PaintedType painted = PaintedType.resolve(reference, PACK);
        assertNotNull(painted, reference);
        assertSame(tunic, painted.type());
        return painted.paintjob();
    }

    @Test
    void thePieceItselfIsTheFirstPaintjob()
    {
        assertEquals(3, tunic.getPaintjobs().size());
        assertEquals("Feldgrau", tunic.getDefaultPaintjob().getDisplayName());
        assertEquals("tunicgreentexture", tunic.getDefaultPaintjob().getTextureName().toLowerCase(Locale.ROOT));
        assertEquals(1, tunic.findPaintjob("steingrau").getId());
        assertSame(tunic.findPaintjob("Steingrau"), tunic.findPaintjob("tunicGrayTexture"));
        assertNull(tunic.findPaintjob("pink"));
        assertEquals(1, jetpack.getPaintjobs().size());
        assertEquals("", jetpack.getDefaultPaintjob().getDisplayName());
    }

    @Test
    void aTranslatedNameIsShownForAPaintjob()
    {
        TranslatableContents contents = assertInstanceOf(TranslatableContents.class, tunic.findPaintjob("Steingrau").getDisplayText().getContents());
        assertEquals("paintjob.flansmod.steingrau", contents.getKey());
        assertEquals("Steingrau", contents.getFallback());
        assertEquals("", jetpack.getDefaultPaintjob().getDisplayText().getString());
    }

    @Test
    void referencesNameAPieceInAColour()
    {
        assertEquals(0, paintjobOf("paintTunicFeldgrau").getId());
        assertEquals(1, paintjobOf("paintTunicFeldgrau@STEINGRAU").getId());
        assertEquals(2, paintjobOf("paintTunicFeldgrau@Field_Blue").getId());
        assertEquals(0, paintjobOf("paintTunicFeldgrau@pink").getId(), "an unknown colour leaves the piece itself");
        assertNull(PaintedType.resolve("paintMissing@Steingrau", PACK));
        assertEquals("painttunicfeldgrau", new PaintedType(tunic, tunic.getDefaultPaintjob()).reference());
        assertEquals(1, paintjobOf(new PaintedType(tunic, tunic.findPaintjob("Steingrau")).reference()).getId());
        PaintedType merged = new PaintedType(tunic, tunic.findPaintjob("Steingrau"), "painttunicshield");
        assertEquals("painttunicshield", merged.reference(), "the plain colour would lose what the old piece wore");
        assertNotEquals(new PaintedType(tunic, tunic.findPaintjob("Steingrau")), merged);
        assertEquals("painttunicfeldgrau@steingrau", PaintedType.sanitize("paintTunicFeldgrau@Steingrau"));
    }

    @Test
    void theNameOfAMergedPieceStandsForItsColour()
    {
        assertEquals(Map.of("painttunic", "Steingrau", "painttunicold", ""), tunic.getReplacedNames());
        assertSame(tunic, InfoType.getInfoType("paintTunic", PACK));
        assertSame(tunic, InfoType.getInfoType("flansmod:paintTunic", PACK));
        assertEquals(1, paintjobOf("paintTunic").getId());
        assertEquals(0, paintjobOf("paintTunicOld").getId());
        assertEquals(0, paintjobOf("paintTunic@Feldgrau").getId(), "a colour written out wins");
        assertTrue(PaintedType.isSame("paintTunic", "paintTunicFeldgrau@Steingrau", PACK));
        assertFalse(PaintedType.isSame("paintTunic", "paintTunicFeldgrau", PACK));
        assertFalse(PaintedType.isSame("paintMissing", "paintOther", PACK));
    }

    @Test
    void aPaintedPieceCanCarryAJetpack()
    {
        assertEquals(List.of(tunic, jetpack), JetpackAttachment.getLoadoutTypes("paintTunicFeldgrau@Steingrau+paintJetpack", PACK));
        assertEquals(List.of(tunic, jetpack), JetpackAttachment.getLoadoutTypes("paintTunic+paintJetpack", PACK));
        assertEquals(List.of(tunic), JetpackAttachment.getLoadoutTypes("paintTunicFeldgrau@Steingrau", PACK));
    }

    @Test
    void classesOfferColoursOfOnePiece()
    {
        PlayerClass rifleman = new PlayerClass();
        rifleman.load(new TypeFile("paintRifleman", EnumType.PLAYER_CLASS, PACK,
            List.of("ShortName paintRifleman", "Chest paintTunicFeldgrau", "ArmourOption Chest=paintTunic Chest=paintTunicFeldgrau@Field_Blue Chest=paintTunicOld")));
        assertEquals(List.of("paintTunic", "paintTunicFeldgrau@Field_Blue"), rifleman.getArmourOptions(EquipmentSlot.CHEST, "").stream().map(ArmourOption::piece).toList(),
            "the old name of the piece the class wears anyway is no choice");
        String blue = ArmourVariants.uniform("", Map.of(EquipmentSlot.CHEST, "paintTunicFeldgrau@Field_Blue"));
        assertEquals(blue, rifleman.chooseUniform(blue, "", type -> true, null));
    }

    @Test
    void anotherItemKeepsEverythingAStackCarries()
    {
        ItemStack old = new ItemStack(Items.LEATHER_CHESTPLATE);
        old.setDamageValue(7);
        ItemStackData.update(old, tag -> tag.putString("jetpack", "attached"));
        assertEquals("attached", ItemStackData.viewSaved(ItemStackData.saveBuiltIn(old)).getString("jetpack"));

        ItemStack changed = ItemStackData.withItem(old, Items.IRON_CHESTPLATE);
        assertSame(Items.IRON_CHESTPLATE, changed.getItem());
        assertEquals(1, changed.getCount());
        assertEquals(7, changed.getDamageValue());
        assertEquals("attached", ItemStackData.view(changed).getString("jetpack"));
    }

    @Test
    void aMergedPieceTurnsIntoTheOtherOneInItsColourOnceAPlayerHasIt() throws ReflectiveOperationException
    {
        ReplacedArmorItem item = mock(ReplacedArmorItem.class, CALLS_REAL_METHODS);
        set(item, ReplacedArmorItem.class, "paintjob", tunic.findPaintjob("Steingrau"));
        set(item, ReplacedArmorItem.class.getSuperclass(), "configType", tunic);

        ItemStack untouched = new ItemStack(Items.LEATHER_CHESTPLATE);
        untouched.setDamageValue(7);
        assertEquals(1, item.getPaintjob(untouched).getId());
        ItemStack repainted = untouched.copy();
        tunic.applyPaintjobToStack(repainted, tunic.findPaintjob("Field_Blue"));
        assertEquals(2, item.getPaintjob(repainted).getId());

        Player player = mock(Player.class);
        Inventory inventory = new Inventory(player);
        when(player.getInventory()).thenReturn(inventory);
        int chest = inventory.items.size() + EquipmentSlot.CHEST.getIndex();
        inventory.setItem(chest, untouched);
        inventory.setItem(3, repainted);
        try (MockedStatic<ModUtils> utils = mockStatic(ModUtils.class))
        {
            utils.when(() -> ModUtils.getItem(tunic)).thenReturn(Optional.of(Items.IRON_CHESTPLATE));
            Level level = mock(Level.class);
            item.inventoryTick(untouched, level, player, EquipmentSlot.CHEST.getIndex(), false);
            item.inventoryTick(repainted, level, player, 3, false);
        }
        assertSame(Items.IRON_CHESTPLATE, inventory.getItem(chest).getItem());
        assertEquals(7, inventory.getItem(chest).getDamageValue());
        assertEquals(1, ItemStackData.view(inventory.getItem(chest)).getInt(IPaintableItem.NBT_PAINTJOB_ID));
        assertSame(Items.IRON_CHESTPLATE, inventory.getItem(3).getItem());
        assertEquals(2, ItemStackData.view(inventory.getItem(3)).getInt(IPaintableItem.NBT_PAINTJOB_ID));
    }

    private static void set(Object target, Class<?> owner, String name, Object value) throws ReflectiveOperationException
    {
        var field = owner.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}
