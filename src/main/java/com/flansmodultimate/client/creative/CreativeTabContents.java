package com.flansmodultimate.client.creative;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.FlansModCreativeTabs;
import com.flansmodultimate.common.creative.ArmorSets;
import com.flansmodultimate.common.item.CustomArmorItem;
import com.flansmodultimate.common.item.IFlanItem;
import com.flansmodultimate.common.item.IPaintableItem;
import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.common.types.GunType;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Decides what the creative screen shows of the mod's own tabs: the items of the chosen content pack in the chosen order, with armor and guns in rows of sets and factions in blocks. Only the screen's list
 * changes, never the tab itself, because tabs refuse empty stacks and other mods read them.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CreativeTabContents
{
    /** Stands for the items that come from the mod itself. */
    private static final String NO_PACK = "Flan's Mod Ultimate";

    /** The content pack whose items are shown in all tabs of the mod until the game closes, or null for every pack. */
    @Getter @Setter @Nullable
    private static String chosenPack;
    /** The order of all tabs of the mod until the game closes. */
    @Getter @Setter
    private static CreativeSortOrder sortOrder = CreativeSortOrder.SETS;

    /** Whether all tabs of the mod show the painted versions of items until the game closes. */
    @Getter @Setter
    private static boolean paintjobsShown = true;

    public static boolean isOwnTab(CreativeModeTab tab)
    {
        ResourceLocation key = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
        return key != null && key.getNamespace().equals(FlansMod.MOD_ID);
    }

    /** @return the content packs with items in the tab in alphabetical order, each with the number of its items that are shown */
    public static Map<String, Integer> countItems(CreativeModeTab tab)
    {
        Map<String, Integer> packs = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (ItemStack stack : tab.getDisplayItems())
        {
            if (isShown(stack))
                packs.merge(packOf(stack), 1, Integer::sum);
        }
        return packs;
    }

    /** @return whether the tab has painted items, shown or not */
    public static boolean hasPaintjobs(CreativeModeTab tab)
    {
        return tab.getDisplayItems().stream().anyMatch(CreativeTabContents::isPainted);
    }

    /** @return whether a stack is not one of the hidden painted versions */
    static boolean isShown(ItemStack stack)
    {
        return paintjobsShown || !isPainted(stack);
    }

    /** Armor never counts: the tab only has its plain and ready-made pieces, whose colours belong to them. */
    private static boolean isPainted(ItemStack stack)
    {
        return stack.getItem() instanceof IPaintableItem<?> item && !(item instanceof CustomArmorItem) && !item.getPaintjob(stack).isDefault();
    }

    /** Changes the items the screen is about to show for one of the mod's tabs, whether all of the tab or what a search found. */
    public static void arrange(CreativeModeTab tab, boolean searching, List<ItemStack> items)
    {
        List<ItemStack> shown = CreativeTabSorter.sorted(tab, sortOrder);
        if (searching)
        {
            Set<ItemStack> found = Collections.newSetFromMap(new IdentityHashMap<>());
            found.addAll(items);
            List<ItemStack> results = new ArrayList<>(items.size());
            shown.stream().filter(found::remove).forEach(results::add);
            // A search can still know items from before the tab was built anew
            items.stream().filter(stack -> found.contains(stack) && isShown(stack)).forEach(results::add);
            shown = results;
        }
        // Search results stay close together
        else if (sortOrder == CreativeSortOrder.FACTION || sortOrder == CreativeSortOrder.SETS && hasSets(tab))
        {
            replace(items, CreativeTabSorter.rows(tab, sortOrder, chosenPack == null ? "" : chosenPack, () ->
            {
                List<ItemStack> original = ofChosenPack(CreativeTabSorter.sorted(tab, CreativeSortOrder.SETS));
                return sortOrder == CreativeSortOrder.FACTION ? arrangeByFaction(original) : arrangeInSets(tab, original);
            }));
            return;
        }
        shown = ofChosenPack(shown);
        replace(items, shown);
    }

    private static List<ItemStack> ofChosenPack(List<ItemStack> items)
    {
        return chosenPack == null ? items : items.stream().filter(stack -> chosenPack.equalsIgnoreCase(packOf(stack))).toList();
    }

    private static List<ItemStack> arrangeByFaction(List<ItemStack> items)
    {
        return FactionTabLayout.arrange(CreativeTabSorter.groupByFaction(items), (stack, issued) ->
        {
            ItemStack shown = issued == null ? ItemStack.EMPTY : issued.createStack();
            return shown.isEmpty() ? stack : shown;
        }, ItemStack.EMPTY);
    }

    private static List<ItemStack> arrangeInSets(CreativeModeTab tab, List<ItemStack> items)
    {
        return isTab(tab, FlansModCreativeTabs.TAB_ARMORS) ? arrangeArmor(items) : GunTabLayout.arrange(items, CreativeTabContents::packOf, CreativeTabSorter::typeOf, GunType.class::isInstance,
            type -> ((GunType) type).getAmmoTypes(), ItemStack.EMPTY);
    }

    private static List<ItemStack> arrangeArmor(List<ItemStack> items)
    {
        // The first stack of an item is its plain version, the ready-made ones follow it
        Map<ArmorType, ItemStack> stacks = new HashMap<>();
        for (ItemStack stack : items)
        {
            if (stack.getItem() instanceof CustomArmorItem item)
                stacks.putIfAbsent(item.getConfigType(), stack);
        }
        return ArmorTabLayout.arrange(items, CreativeTabContents::placeOf, set ->
        {
            Map<Integer, ItemStack> bySlot = new TreeMap<>();
            for (ArmorType type : ArmorSets.getShownPieces(set))
            {
                // Pieces of an era that is hidden from the player are not in the tab
                if (stacks.containsKey(type))
                    bySlot.put(ArmorSets.getSlot(type), stacks.get(type).copy());
            }
            return bySlot;
        }, ItemStack.EMPTY);
    }

    static void replace(List<ItemStack> items, Collection<ItemStack> replacement)
    {
        items.clear();
        items.addAll(replacement);
    }

    /** @return whether the tab shows items that belong together in rows, unless another order is chosen */
    static boolean hasSets(CreativeModeTab tab)
    {
        return isTab(tab, FlansModCreativeTabs.TAB_ARMORS) || isTab(tab, FlansModCreativeTabs.TAB_GUNS);
    }

    private static boolean isTab(CreativeModeTab tab, String name)
    {
        ResourceLocation key = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
        return key != null && key.getPath().equals(name);
    }

    private static ArmorTabLayout.Place placeOf(ItemStack stack)
    {
        if (!(stack.getItem() instanceof CustomArmorItem item))
            return new ArmorTabLayout.Place(packOf(stack), null, 0);
        int set = ArmorSets.getSet(item.getConfigType());
        return new ArmorTabLayout.Place(packOf(stack), set == ArmorSets.NONE ? null : Integer.valueOf(set), ArmorSets.getSlot(item.getConfigType()));
    }

    static String packOf(ItemStack stack)
    {
        return stack.getItem() instanceof IFlanItem<?> item && !item.getContentPack().isBlank() ? item.getContentPack() : NO_PACK;
    }
}
