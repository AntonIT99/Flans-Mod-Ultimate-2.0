package com.flansmodultimate;

import com.flansmodultimate.api.content.IContentType;
import com.flansmodultimate.api.driveables.IDriveableType;
import com.flansmodultimate.apocalyse.ApocalypseContent;
import com.flansmodultimate.common.creative.ArmorSets;
import com.flansmodultimate.common.driveables.DriveableData;
import com.flansmodultimate.common.driveables.EnumWeaponType;
import com.flansmodultimate.common.item.*;
import com.flansmodultimate.common.paintjob.Paintjob;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.PaintedType;
import com.flansmodultimate.common.types.PlaneType;
import com.flansmodultimate.config.ModApocalypseConfig;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.hooks.ClientHooks;
import com.google.common.base.Suppliers;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class FlansModCreativeTabs
{
    public static final String TAB_GENERAL = "general";
    public static final String TAB_ARMORS = "armors";
    public static final String TAB_ARMOR_ATTACHMENTS = "armor_attachments";
    public static final String TAB_ATTACHMENTS = "attachments";
    public static final String TAB_VEHICLE_ATTACHMENTS = "vehicle_attachments";
    public static final String TAB_GUNS = "guns";
    public static final String TAB_GRENADES = "grenades";
    public static final String TAB_TOOLS = "tools";
    public static final String TAB_BOMBS_AND_SHELLS = "bombs_and_shells";
    public static final String TAB_AA_GUNS = "aaguns";
    public static final String TAB_MECHAS = "mechas";
    public static final String TAB_PLANES = "planes";
    public static final String TAB_SPACESHIPS = "spaceships";
    public static final String TAB_VEHICLES = "vehicles";
    public static final String TAB_SHIPS = "ships";
    public static final String TAB_PARTS = "parts";
    public static final String TAB_BLOCKS = "blocks";
    public static final String TAB_ABILITIES = "abilities";

    /** The tabs other mods added, in the order they were registered. */
    private static final List<AddedTab> ADDED_TABS = new CopyOnWriteArrayList<>();

    /** A tab of another mod, which takes its items away from the standard tabs. */
    record AddedTab(String name, List<Predicate<IContentType>> sections)
    {
        /** @return the number of the first section that accepts a definition, or -1 */
        int sectionOf(IContentType type)
        {
            for (int i = 0; i < sections.size(); i++)
            {
                if (sections.get(i).test(type))
                    return i;
            }
            return -1;
        }
    }

    /** Mods are constructed in parallel and some before this one, so it only relies on the registry, which takes tabs until it is filled. */
    public static synchronized void registerAddedTab(String name, Component title, Supplier<ItemStack> icon, List<Predicate<IContentType>> sections)
    {
        if (sections.isEmpty())
            throw new IllegalArgumentException("Creative tab without sections: " + name);
        if (ADDED_TABS.stream().anyMatch(tab -> tab.name().equals(name)))
            throw new IllegalArgumentException("Creative tab registered twice: " + name);

        AddedTab tab = new AddedTab(name, List.copyOf(sections));
        // The items are only known once the content packs are read, which may be after this call.
        Supplier<List<Supplier<? extends Item>>> items = Suppliers.memoize(() -> sortBySection(tab, FlansMod.getItems()));
        FlansModRegistries.creativeModeTabRegistry.register(name, () -> CreativeModeTab.builder().title(title).icon(icon).withSearchBar().withTabsBefore(tabKey(TAB_PARTS))
            .displayItems(displayItemsWithPaintjobsGenerator(name, items)).build());
        ADDED_TABS.add(tab);
    }

    private static List<Supplier<? extends Item>> sortBySection(AddedTab tab, List<? extends Supplier<? extends Item>> items)
    {
        List<Supplier<? extends Item>> sorted = sortForCreativeTab(items.stream().filter(ro -> getAddedTab(ro.get(), ADDED_TABS) == tab).toList());
        sorted.sort(Comparator.comparingInt(ro -> tab.sectionOf(((IFlanItem<?>) ro.get()).getConfigType())));
        return sorted;
    }

    @Nullable
    private static AddedTab getAddedTab(Item item, List<AddedTab> tabs)
    {
        return item instanceof IFlanItem<?> flanItem ? findAddedTab(flanItem.getConfigType(), tabs) : null;
    }

    /** @return the first of the tabs that asks for a definition, or null when it stays in the standard tabs */
    @Nullable
    static AddedTab findAddedTab(IContentType type, List<AddedTab> tabs)
    {
        return tabs.stream().filter(tab -> tab.sectionOf(type) >= 0).findFirst().orElse(null);
    }

    private static ResourceKey<CreativeModeTab> tabKey(String name)
    {
        return ResourceKey.create(Registries.CREATIVE_MODE_TAB, ResourceLocation.fromNamespaceAndPath(FlansMod.MOD_ID, name));
    }

    @SuppressWarnings("unchecked")
    static void registerCreativeModeTabs()
    {
        ResourceKey<CreativeModeTab> creativeTabMainKey = ResourceKey.create(Registries.CREATIVE_MODE_TAB, ResourceLocation.fromNamespaceAndPath(FlansMod.MOD_ID, TAB_GENERAL));
        ResourceKey<CreativeModeTab>[] creativeTabsFlansModReloadedKey = new ResourceKey[]{
            ResourceKey.create(Registries.CREATIVE_MODE_TAB, ResourceLocation.fromNamespaceAndPath(FlansMod.FLANSMOD_ID, "creative_tab_guns")),
            ResourceKey.create(Registries.CREATIVE_MODE_TAB, ResourceLocation.fromNamespaceAndPath(FlansMod.FLANSMOD_ID, "creative_tab_modifiers")),
            ResourceKey.create(Registries.CREATIVE_MODE_TAB, ResourceLocation.fromNamespaceAndPath(FlansMod.FLANSMOD_ID, "creative_tab_parts")),
            ResourceKey.create(Registries.CREATIVE_MODE_TAB, ResourceLocation.fromNamespaceAndPath(FlansMod.FLANSMOD_ID, "creative_tab_bullets"))};

        List<Supplier<? extends Item>> generalItemList = new ArrayList<>();
        generalItemList.add(FlansModItems.handbook);
        generalItemList.add(FlansModItems.gunWorkbenchItem);
        generalItemList.add(FlansModItems.vehicleCraftingTableItem);
        generalItemList.add(FlansModItems.paintjobTableItem);
        generalItemList.add(FlansModItems.ammoBenchItem);
        generalItemList.add(FlansModItems.rainbowPaintcan);
        generalItemList.add(FlansModItems.gunpowderBlockItem);
        generalItemList.add(FlansModItems.flagpoleItem);
        generalItemList.add(FlansModItems.capturePointItem);
        generalItemList.add(FlansModItems.teamBannerItem);
        generalItemList.add(FlansModItems.playerSpawnerItem);
        generalItemList.add(FlansModItems.itemSpawnerItem);
        generalItemList.add(FlansModItems.vehicleSpawnerItem);
        generalItemList.add(FlansModItems.opStick);
        generalItemList.add(FlansModItems.recruitmentOrders);
        if (ModApocalypseConfig.apocalypseEnabled())
        {
            generalItemList.add(ApocalypseContent.SULPHUR);
            generalItemList.add(ApocalypseContent.BLOCK_SULPHUR_ITEM);
            generalItemList.add(ApocalypseContent.BLOCK_LAB_STONE_ITEM);
            generalItemList.add(ApocalypseContent.BLOCK_POWER_CUBE_ITEM);
            generalItemList.add(ApocalypseContent.SULPHURIC_ACID_BUCKET);
        }
        generalItemList.addAll(FlansMod.getItems(EnumSet.of(EnumType.ITEM_HOLDER, EnumType.ARMOR_BOX, EnumType.GUN_BOX, EnumType.BOT)));

        BiConsumer<String, Supplier<CreativeModeTab>> registerTab = FlansModRegistries.creativeModeTabRegistry::register;
        registerCreativeTab(registerTab, TAB_GENERAL, generalItemList, Collections.emptyList(), CreativeModeTabs.SPAWN_EGGS, creativeTabsFlansModReloadedKey);
        registerCreativeTab(registerTab, TAB_ARMORS, FlansMod.getItems(EnumType.ARMOR), List.of(EnumType.ARMOR), creativeTabMainKey, creativeTabsFlansModReloadedKey);
        // Few packs have armour attachments, and without any the tab would be empty.
        List<? extends Supplier<? extends Item>> armorAttachments = FlansMod.getItems(EnumType.ARMOR_ATTACHMENT);
        if (!armorAttachments.isEmpty())
            registerCreativeTab(registerTab, TAB_ARMOR_ATTACHMENTS, armorAttachments, List.of(EnumType.ARMOR_ATTACHMENT),
                ResourceKey.create(Registries.CREATIVE_MODE_TAB, ResourceLocation.fromNamespaceAndPath(FlansMod.MOD_ID, TAB_ARMORS)), creativeTabsFlansModReloadedKey);
        registerCreativeTab(registerTab, TAB_ATTACHMENTS, FlansMod.getItems(EnumType.ATTACHMENT), List.of(EnumType.ATTACHMENT), creativeTabMainKey, creativeTabsFlansModReloadedKey);
        registerCreativeTab(registerTab, TAB_GUNS, FlansMod.getItems(EnumSet.of(EnumType.GUN, EnumType.BULLET)), List.of(EnumType.GUN), creativeTabMainKey, creativeTabsFlansModReloadedKey);
        registerCreativeTab(registerTab, TAB_GRENADES, FlansMod.getItems(EnumType.GRENADE), List.of(EnumType.GRENADE), creativeTabMainKey, creativeTabsFlansModReloadedKey);
        registerCreativeTab(registerTab, TAB_TOOLS, FlansMod.getItems(EnumSet.of(EnumType.TOOL, EnumType.GLOVE)), List.of(EnumType.TOOL, EnumType.GLOVE), creativeTabMainKey,
            creativeTabsFlansModReloadedKey);
        registerCreativeTab(registerTab, TAB_BOMBS_AND_SHELLS, FlansMod.getItems(EnumSet.of(EnumType.BULLET)), List.of(EnumType.BULLET), creativeTabMainKey, creativeTabsFlansModReloadedKey);
        registerCreativeTab(registerTab, TAB_AA_GUNS, FlansMod.getItems(EnumType.AA_GUN), List.of(EnumType.AA_GUN), creativeTabMainKey, creativeTabsFlansModReloadedKey);
        registerCreativeTab(registerTab, TAB_MECHAS, FlansMod.getItems(EnumSet.of(EnumType.MECHA, EnumType.MECHA_ITEM)), List.of(EnumType.MECHA), creativeTabMainKey, creativeTabsFlansModReloadedKey);
        registerCreativeTab(registerTab, TAB_PLANES, FlansMod.getItems(EnumSet.of(EnumType.PLANE)), List.of(EnumType.PLANE), creativeTabMainKey, creativeTabsFlansModReloadedKey);
        // Few packs have spaceships. The game hides the tab when it is empty.
        registerCreativeTab(registerTab, TAB_SPACESHIPS, FlansMod.getItems(EnumSet.of(EnumType.PLANE)), List.of(EnumType.PLANE), tabKey(TAB_PLANES), creativeTabsFlansModReloadedKey);
        registerCreativeTab(registerTab, TAB_VEHICLES, FlansMod.getItems(EnumSet.of(EnumType.VEHICLE)), List.of(EnumType.VEHICLE), tabKey(TAB_SPACESHIPS), creativeTabsFlansModReloadedKey);
        ResourceKey<CreativeModeTab> vehiclesKey = ResourceKey.create(Registries.CREATIVE_MODE_TAB, ResourceLocation.fromNamespaceAndPath(FlansMod.MOD_ID, TAB_VEHICLES));
        registerCreativeTab(registerTab, TAB_SHIPS, FlansMod.getItems(EnumSet.of(EnumType.VEHICLE, EnumType.PLANE)), List.of(EnumType.VEHICLE, EnumType.PLANE), vehiclesKey,
            creativeTabsFlansModReloadedKey);
        // Few packs have vehicle attachments, and without any the tab would be empty.
        List<? extends Supplier<? extends Item>> vehicleAttachments = FlansMod.getItems(EnumType.VEHICLE_ATTACHMENT);
        if (!vehicleAttachments.isEmpty())
            registerCreativeTab(registerTab, TAB_VEHICLE_ATTACHMENTS, vehicleAttachments, List.of(EnumType.VEHICLE_ATTACHMENT), vehiclesKey, creativeTabsFlansModReloadedKey);
        ResourceKey<CreativeModeTab> shipsKey = ResourceKey.create(Registries.CREATIVE_MODE_TAB, ResourceLocation.fromNamespaceAndPath(FlansMod.MOD_ID, TAB_SHIPS));
        List<Supplier<? extends Item>> parts = new ArrayList<>(FlansModItems.cartridges.values());
        parts.addAll(FlansMod.getItems(EnumSet.of(EnumType.PART)));
        registerCreativeTab(registerTab, TAB_PARTS, parts, List.of(EnumType.PART), shipsKey, creativeTabsFlansModReloadedKey);
        ResourceKey<CreativeModeTab> partsKey = ResourceKey.create(Registries.CREATIVE_MODE_TAB, ResourceLocation.fromNamespaceAndPath(FlansMod.MOD_ID, TAB_PARTS));
        // Few packs have blocks, and without any the tab would be empty.
        List<? extends Supplier<? extends Item>> blocks = FlansMod.getItems(EnumType.BLOCK);
        if (!blocks.isEmpty())
            registerCreativeTab(registerTab, TAB_BLOCKS, blocks, List.of(EnumType.BLOCK), partsKey, creativeTabsFlansModReloadedKey);
        // Few packs have abilities, and without any the tab would be empty.
        List<? extends Supplier<? extends Item>> abilities = FlansMod.getItems(EnumSet.of(EnumType.ABILITY, EnumType.ABILITY_BOOK));
        if (!abilities.isEmpty())
            registerCreativeTab(registerTab, TAB_ABILITIES, abilities, List.of(EnumType.ABILITY), partsKey, creativeTabsFlansModReloadedKey);
    }

    @SafeVarargs
    private static void registerCreativeTab(BiConsumer<String, Supplier<CreativeModeTab>> tabRegistrar, String tabName, List<? extends Supplier<? extends Item>> itemsForTab,
        List<EnumType> typesForIcon, ResourceKey<CreativeModeTab> beforeTab, ResourceKey<CreativeModeTab>... afterTab)
    {
        tabRegistrar.accept(tabName,
            () -> CreativeModeTab.builder().title(Component.translatable("creativetab." + FlansMod.MOD_ID + "." + tabName)).icon(createIcon(tabName, itemsForTab, typesForIcon)).withSearchBar()
                .withTabsBefore(beforeTab).withTabsAfter(afterTab).displayItems(displayItemsWithPaintjobsGenerator(tabName,
                    // The tab's items are fixed once registration ends; the tab is rebuilt on every world join.
                    Suppliers.memoize(() -> sortForCreativeTab(itemsForTab.stream().filter(ro -> belongsInTab(tabName, ro.get())).toList())))).build());
    }

    private static Supplier<ItemStack> createIcon(String tabName, List<? extends Supplier<? extends Item>> itemsForTab, List<EnumType> typesForIcons)
    {
        return () ->
        {
            if (tabName.equals(TAB_GENERAL))
                return new ItemStack(FlansModItems.gunWorkbenchItem.get());

            List<? extends Supplier<? extends Item>> itemsForIcon = itemsForTab.stream().filter(ro ->
            {
                if (!belongsInTab(tabName, ro.get()))
                    return false;
                for (EnumType type : typesForIcons)
                {
                    Class<?> itemClass = type.getItemClass();
                    if (itemClass != null && itemClass.isInstance(ro.get()))
                        return true;
                }
                return false;
            }).toList();

            if (itemsForIcon.isEmpty())
                return new ItemStack(Items.WHITE_WOOL);

            return new ItemStack(itemsForIcon.get(ThreadLocalRandom.current().nextInt(0, itemsForIcon.size())).get());
        };
    }

    private static CreativeModeTab.DisplayItemsGenerator displayItemsWithPaintjobsGenerator(String tabName, Supplier<List<Supplier<? extends Item>>> sortedItems)
    {
        boolean onlyGunAmmo = tabName.equals(TAB_GUNS);
        boolean onlyVehicleAmmo = tabName.equals(TAB_BOMBS_AND_SHELLS);

        return (parameters, output) ->
        {
            for (Supplier<? extends Item> ro : sortedItems.get())
            {
                Item item = ro.get();

                if (item instanceof BulletItem bi && (onlyGunAmmo && !EnumWeaponType.TAB_GUNS_TYPES.contains(bi.getConfigType().getWeaponType())
                    || onlyVehicleAmmo && !EnumWeaponType.TAB_DRIVEABLES_TYPES.contains(bi.getConfigType().getWeaponType())))
                    continue;
                // An era restriction on the viewing player hides what they could not use anyway.
                if (item instanceof IFlanItem<?> flanItem && ClientHooks.ERA.isHidden(flanItem.getConfigType()))
                    continue;

                output.accept(createCreativeStack(new ItemStack(item)));
                acceptBare(output, item, new ItemStack(item), 0);

                // The other combinations of a weapon that is put together from parts; the item without data is the first one.
                if (item instanceof GunItem gunItem)
                    gunItem.getConfigType().getWeaponParts().getPresets().stream().skip(1)
                        .forEach(preset -> output.accept(createCreativeStack(PaintedType.of(gunItem.getConfigType(), preset).createStack())));

                // Pieces that were items of their own before they became this one with attachments, such as the helmets of foreign volunteers.
                if (item instanceof CustomArmorItem armorItem)
                    armorItem.getConfigType().getReadyMade().forEach(piece -> output.accept(piece.createStack()));

                // Armour comes in too many colours for the tab to stay readable; the paintjob table has them.
                if (ModCommonConfig.get().addAllPaintjobsToCreative() && item instanceof IPaintableItem<?> paintableItem && !(item instanceof CustomArmorItem))
                {
                    for (Paintjob pj : paintableItem.getPaintableType().getPaintjobs().values())
                    {
                        if (pj.isDefault())
                            continue;
                        output.accept(createCreativeStack(paintableItem.makePaintjobStack(pj)));
                        acceptBare(output, item, paintableItem.makePaintjobStack(pj), pj.getId());
                    }
                }
            }
        };
    }

    /** Lists a vehicle that comes with attachments a second time without them. */
    private static void acceptBare(CreativeModeTab.Output output, Item item, ItemStack stack, int paintjobId)
    {
        if (item instanceof DriveableItem<?, ?> driveableItem && !driveableItem.getConfigType().getDefaultAttachments(paintjobId).isEmpty())
            output.accept(createCreativeStack(VehicleAttachments.strip(stack)));
    }

    private static boolean belongsInTab(String tabName, Item item)
    {
        if (getAddedTab(item, ADDED_TABS) != null)
            return false;
        return !(item instanceof DriveableItem<?, ?> driveable) || belongsInTab(tabName, driveable.getConfigType());
    }

    /** @return whether a tab shows a driveable; each is in one of the tabs for planes, spaceships, vehicles and ships only */
    static boolean belongsInTab(String tabName, IDriveableType type)
    {
        // What others have to carry to orbit is no spaceship, unless it can jump from there
        boolean spaceship = type instanceof PlaneType plane && plane.isCanReachOrbit() && (plane.isCanClimbToOrbit() || plane.getHyperdriveClass() > 0F);
        return switch (tabName)
        {
            case TAB_SPACESHIPS -> spaceship;
            case TAB_SHIPS -> !spaceship && type.isShip();
            case TAB_VEHICLES, TAB_PLANES -> !spaceship && !type.isShip();
            default -> true;
        };
    }

    private static ItemStack createCreativeStack(ItemStack stack)
    {
        return stack.getItem() instanceof DriveableItem<?, ?> driveableItem ? DriveableData.fillUpNew(driveableItem.getConfigType(), stack) : stack;
    }

    private static List<Supplier<? extends Item>> sortForCreativeTab(List<? extends Supplier<? extends Item>> itemsForTab)
    {
        List<Supplier<? extends Item>> sorted = new ArrayList<>(itemsForTab);
        Comparator<Supplier<? extends Item>> cmp = Comparator
            // 1) content pack name (case-insensitive)
            .comparing((Supplier<? extends Item> ro) -> getPackName(ro.get()), Comparator.nullsFirst(String.CASE_INSENSITIVE_ORDER))
            // 2) item type (EnumType)
            .thenComparing(ro -> getPackType(ro.get()), Comparator.nullsFirst(Comparator.naturalOrder()))
            // 3) armor by set and from head to feet, with the pieces without a set last
            .thenComparing(ro -> getArmorSet(ro.get())).thenComparing(ro -> getArmorSlot(ro.get()))
            // 4) registry name (alphabetical)
            .thenComparing(ro -> getRegistryName(ro.get()), Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));
        sorted.sort(cmp);
        return sorted;
    }

    private static String getPackName(Item item)
    {
        if (item instanceof IFlanItem<?> flanItem)
        {
            return flanItem.getConfigType().getContentPack().getName();
        }
        return null;
    }

    private static EnumType getPackType(Item item)
    {
        if (item instanceof IFlanItem<?> flanItem)
        {
            return flanItem.getConfigType().getType();
        }
        return null;
    }

    private static int getArmorSet(Item item)
    {
        return item instanceof CustomArmorItem armorItem ? ArmorSets.getSet(armorItem.getConfigType()) : 0;
    }

    private static int getArmorSlot(Item item)
    {
        return item instanceof CustomArmorItem armorItem ? ArmorSets.getSlot(armorItem.getConfigType()) : 0;
    }

    private static String getRegistryName(Item item)
    {
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(item);
        return key.toString();
    }
}
