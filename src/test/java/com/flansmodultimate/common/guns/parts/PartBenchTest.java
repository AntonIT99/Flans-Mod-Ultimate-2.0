package com.flansmodultimate.common.guns.parts;

import com.flansmodultimate.common.types.AttachmentType;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.GunType;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.content.ContentManager;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.platform.PlatformPaths;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.flansmodultimate.util.DynamicReference;
import com.flansmodultimate.util.ModUtils;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** Exchanging parts at the bench must neither lose nor multiply any. The parts are named like the vanilla items that stand in for theirs. */
class PartBenchTest
{
    private static final ContentPack PACK = new ContentPack("Part Bench Test", Path.of("build/test-packs/part-bench"));
    private static final Map<InfoType, Item> ITEMS = new HashMap<>();
    private static final Map<String, DynamicReference> REFERENCES = new HashMap<>();

    @TempDir
    static Path gameFolder;
    private static MockedStatic<ContentManager> content;
    private static MockedStatic<ModUtils> utils;
    private static MockedStatic<WeaponParts> weapons;
    private static WeaponParts parts;
    private static AttachmentType grip;

    private final Player player = mock(Player.class);
    private final Inventory inventory = new Inventory(player);
    private final List<ItemStack> dropped = new ArrayList<>();
    private ItemStack weapon;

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
        content.when(ContentManager::getShortnameReferences).thenReturn(Map.of(PACK, REFERENCES));
        utils = mockStatic(ModUtils.class, CALLS_REAL_METHODS);
        utils.when(() -> ModUtils.getItem(any(InfoType.class))).thenAnswer(call -> Optional.ofNullable(ITEMS.get(call.<InfoType>getArgument(0))));

        grip = load(new AttachmentType(), EnumType.ATTACHMENT, "brick", Items.BRICK, "PartSlot grip", "Texture brick", "AdvPaintJob Gold brick_gold brick_gold");
        load(new AttachmentType(), EnumType.ATTACHMENT, "stick", Items.STICK, "PartSlot emitter");
        load(new AttachmentType(), EnumType.ATTACHMENT, "diamond", Items.DIAMOND, "PartSlot crystal");
        load(new AttachmentType(), EnumType.ATTACHMENT, "redstone", Items.REDSTONE, "PartSlot crystal");
        load(new AttachmentType(), EnumType.ATTACHMENT, "spyglass", Items.SPYGLASS);
        load(new AttachmentType(), EnumType.ATTACHMENT, "arrow", Items.ARROW, "PartSlot scabbard");
        parts = load(new GunType(), EnumType.GUN, "benchSaber", Items.IRON_SWORD, "PartSlot grip", "PartSlot emitter Top", "PartSlot crystal Required", "Preset benchBlue brick stick diamond",
            "Preset benchRed brick stick redstone", "Preset benchGold brick@Gold stick redstone").getWeaponParts();

        weapons = mockStatic(WeaponParts.class, CALLS_REAL_METHODS);
        weapons.when(() -> WeaponParts.ofWeapon(any())).thenAnswer(call -> call.<ItemStack>getArgument(0).is(Items.IRON_SWORD) ? parts : null);
        weapons.when(() -> WeaponParts.getPartType(any())).thenAnswer(call -> ITEMS.entrySet().stream()
            .filter(entry -> entry.getKey() instanceof AttachmentType type && type.isPart() && call.<ItemStack>getArgument(0).is(entry.getValue())).map(entry -> (AttachmentType) entry.getKey())
            .findFirst().orElse(null));
    }

    @AfterAll
    static void releaseMocks()
    {
        weapons.close();
        utils.close();
        content.close();
    }

    @BeforeEach
    void putAWeaponOnTheBench()
    {
        weapon = new ItemStack(Items.IRON_SWORD);
        when(player.drop(any(ItemStack.class), anyBoolean())).thenAnswer(call ->
        {
            dropped.add(call.<ItemStack>getArgument(0).copy());
            return null;
        });
    }

    private static <T extends InfoType> T load(T type, EnumType kind, String name, Item item, String... lines)
    {
        List<String> all = new ArrayList<>(List.of("ShortName " + name, "Name " + name));
        all.addAll(List.of(lines));
        String id = name.toLowerCase(Locale.ROOT);
        REFERENCES.put(id, new DynamicReference(id));
        type.load(new TypeFile(name, kind, PACK, all));
        type.onItemRegistration(id);
        ITEMS.put(type, item);
        return type;
    }

    private static ItemStack goldenGrip()
    {
        ItemStack stack = new ItemStack(Items.BRICK);
        grip.applyPaintjobToStack(stack, grip.getPaintjob(1));
        return stack;
    }

    private static boolean isGolden(ItemStack stack)
    {
        return stack.is(Items.BRICK) && grip.getPaintjobId(stack) == 1;
    }

    /** How many of this item the player, the floor and the weapon hold together. */
    private int count(Item item)
    {
        return inventory.countItem(item) + dropped.stream().filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum()
            + (int) parts.of(weapon).parts().stream().filter(part -> part.stack().is(item)).count();
    }

    private WeaponPreset preset(String name)
    {
        WeaponPreset preset = parts.findPreset(name);
        assertNotNull(preset);
        return preset;
    }

    @Test
    void anExchangedPartReturnsToTheInventory()
    {
        ItemStack crystals = new ItemStack(Items.REDSTONE, 3);
        inventory.setItem(4, crystals);
        assertTrue(PartBench.exchange(weapon, crystals, inventory));
        assertEquals(preset("benchRed"), parts.of(weapon).preset());
        assertEquals(2, crystals.getCount());
        assertEquals(3, count(Items.REDSTONE));
        assertEquals(1, inventory.countItem(Items.DIAMOND), "the part a weapon has by default is a real one");
        assertEquals(1, count(Items.DIAMOND));
    }

    @Test
    void theLastPartOfAStackMakesRoomForTheReplacedOne()
    {
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++)
            inventory.setItem(slot, new ItemStack(Items.DIRT, 64));
        ItemStack crystal = new ItemStack(Items.REDSTONE);
        inventory.setItem(9, crystal);
        assertTrue(PartBench.exchange(weapon, crystal, inventory));
        assertTrue(inventory.getItem(9).is(Items.DIAMOND));
        assertTrue(dropped.isEmpty());
    }

    @Test
    void whatDoesNotFitStaysWhereItIs()
    {
        for (Item item : List.of(Items.SPYGLASS, Items.ARROW, Items.DIRT))
        {
            ItemStack stack = new ItemStack(item, 2);
            assertFalse(PartBench.exchange(weapon, stack, inventory));
            assertEquals(2, stack.getCount());
        }
        assertFalse(PartBench.exchange(ItemStack.EMPTY, new ItemStack(Items.REDSTONE), inventory));
        assertFalse(WeaponParts.hasOwn(weapon));
        assertTrue(inventory.isEmpty());
    }

    @Test
    void takingApartReturnsEveryPartOnce()
    {
        assertTrue(PartBench.takeApart(weapon, inventory));
        assertTrue(parts.of(weapon).parts().isEmpty());
        for (Item item : List.of(Items.BRICK, Items.STICK, Items.DIAMOND))
            assertEquals(1, count(item));
        assertFalse(PartBench.takeApart(weapon, inventory), "an empty core has nothing left");
        assertEquals(1, count(Items.BRICK));
    }

    @Test
    void partsThatFindNoRoomAreDropped()
    {
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++)
            inventory.setItem(slot, new ItemStack(Items.DIRT, 64));
        assertTrue(PartBench.takeApart(weapon, inventory));
        assertEquals(3, dropped.size());
        assertEquals(1, count(Items.DIAMOND));
    }

    @Test
    void aPresetTakesOnlyThePartsTheWeaponLacks()
    {
        WeaponPreset red = preset("benchRed");
        assertEquals(List.of("crystal"), PartBench.findMissing(weapon, red, inventory).stream().map(part -> part.slot().name()).toList());
        assertFalse(PartBench.fitPreset(weapon, red, inventory, false, type -> true));
        assertFalse(WeaponParts.hasOwn(weapon));

        inventory.setItem(Inventory.SLOT_OFFHAND, new ItemStack(Items.REDSTONE));
        assertFalse(PartBench.fitPreset(weapon, red, inventory, false, type -> true), "the offhand is left alone");
        inventory.setItem(20, new ItemStack(Items.REDSTONE, 2));
        inventory.setItem(21, new ItemStack(Items.BRICK));
        assertFalse(PartBench.fitPreset(weapon, red, inventory, false, type -> !type.getOriginalShortName().equals("redstone")), "not in this era");
        assertTrue(PartBench.fitPreset(weapon, red, inventory, false, type -> true));
        assertEquals(red, parts.of(weapon).preset());
        assertEquals(3, count(Items.REDSTONE));
        assertEquals(1, inventory.getItem(20).getCount());
        assertEquals(1, inventory.getItem(21).getCount(), "the weapon has this grip already");
        assertEquals(1, inventory.countItem(Items.DIAMOND));
        assertFalse(PartBench.fitPreset(weapon, red, inventory, false, type -> true), "nothing to change");
    }

    @Test
    void aPresetNeedsItsPartsInTheRightPaintjob()
    {
        WeaponPreset gold = preset("benchGold");
        inventory.setItem(0, new ItemStack(Items.REDSTONE));
        inventory.setItem(1, new ItemStack(Items.BRICK, 5));
        assertEquals(List.of("grip"), PartBench.findMissing(weapon, gold, inventory).stream().map(part -> part.slot().name()).toList());
        inventory.setItem(2, goldenGrip());
        assertTrue(PartBench.fitPreset(weapon, gold, inventory, false, type -> true));
        assertEquals(gold, parts.of(weapon).preset());
        assertTrue(inventory.items.stream().noneMatch(PartBenchTest::isGolden), "the painted grip is in the weapon");
        assertEquals(7, count(Items.BRICK));

        assertTrue(PartBench.takeApart(weapon, inventory));
        assertEquals(1, inventory.items.stream().filter(PartBenchTest::isGolden).mapToInt(ItemStack::getCount).sum(), "a part keeps its paintjob");
    }

    @Test
    void presetsAreFreeInCreativeMode()
    {
        assertTrue(PartBench.fitPreset(weapon, preset("benchGold"), inventory, true, type -> true));
        assertEquals(preset("benchGold"), parts.of(weapon).preset());
        assertTrue(inventory.isEmpty());
    }

    @Test
    void theSlotsShowThePartsOfTheWeapon()
    {
        int[] changes = {0};
        PartContainer container = new PartContainer(() -> weapon, () -> changes[0]++);
        assertTrue(container.getItem(0).is(Items.BRICK));
        assertTrue(container.getItem(2).is(Items.DIAMOND));
        assertNull(container.getPartSlot(3));
        assertTrue(container.getItem(3).isEmpty());
        assertTrue(container.canPlaceItem(2, new ItemStack(Items.REDSTONE)));
        assertFalse(container.canPlaceItem(1, new ItemStack(Items.REDSTONE)));
        assertFalse(container.canPlaceItem(3, new ItemStack(Items.REDSTONE)));

        for (int slot = 0; slot < PartContainer.SIZE; slot++)
            container.setItem(slot, container.getItem(slot));
        assertFalse(WeaponParts.hasOwn(weapon), "writing what is there changes nothing");
        container.setItem(1, new ItemStack(Items.REDSTONE));
        container.setItem(3, new ItemStack(Items.REDSTONE));
        assertEquals(0, changes[0]);

        container.setItem(2, new ItemStack(Items.REDSTONE));
        assertEquals(1, changes[0]);
        assertEquals(preset("benchRed"), parts.of(weapon).preset());
        assertTrue(container.removeItem(2, 1).is(Items.REDSTONE));
        assertTrue(container.removeItem(2, 1).isEmpty());
        assertEquals(2, changes[0]);
        container.clearContent();
        assertTrue(container.isEmpty());
        assertTrue(parts.of(weapon).parts().isEmpty());

        weapon = ItemStack.EMPTY;
        assertNull(container.getPartSlot(0));
        assertTrue(container.isEmpty());
    }
}
