package com.flansmodultimate.client.creative;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.FlansModCreativeTabs;
import com.flansmodultimate.common.creative.ArmorSets;
import com.flansmodultimate.common.item.CustomArmorItem;
import com.flansmodultimate.common.item.IFlanItem;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Decides what the creative screen shows of the mod's own tabs: the items of the chosen content pack, and armor in rows of sets. Only the screen's list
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

    public static boolean isOwnTab(CreativeModeTab tab)
    {
        ResourceLocation key = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
        return key != null && key.getNamespace().equals(FlansMod.MOD_ID);
    }

    /** @return the content packs with items in the tab in alphabetical order, each with the number of its items */
    public static Map<String, Integer> countItems(CreativeModeTab tab)
    {
        Map<String, Integer> packs = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (ItemStack stack : tab.getDisplayItems())
            packs.merge(packOf(stack), 1, Integer::sum);
        return packs;
    }

    /** Changes the items the screen is about to show for one of the mod's tabs, whether all of the tab or what a search found. */
    public static void arrange(CreativeModeTab tab, boolean searching, List<ItemStack> items)
    {
        List<ItemStack> shown = chosenPack == null ? List.copyOf(items) : items.stream().filter(stack -> chosenPack.equalsIgnoreCase(packOf(stack))).toList();
        // Search results stay close together, in the order the search gives them
        if (!searching && isArmorTab(tab))
            shown = ArmorTabLayout.arrange(shown, CreativeTabContents::placeOf, ItemStack.EMPTY);
        replace(items, shown);
    }

    static void replace(List<ItemStack> items, Collection<ItemStack> replacement)
    {
        items.clear();
        items.addAll(replacement);
    }

    private static boolean isArmorTab(CreativeModeTab tab)
    {
        ResourceLocation key = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
        return key != null && key.getPath().equals(FlansModCreativeTabs.TAB_ARMORS);
    }

    private static ArmorTabLayout.Place placeOf(ItemStack stack)
    {
        if (!(stack.getItem() instanceof CustomArmorItem item))
            return new ArmorTabLayout.Place(packOf(stack), null, 0);
        int set = ArmorSets.getSet(item.getConfigType());
        return new ArmorTabLayout.Place(packOf(stack), set == ArmorSets.NONE ? null : Integer.valueOf(set), ArmorSets.getSlot(item.getConfigType()));
    }

    private static String packOf(ItemStack stack)
    {
        return stack.getItem() instanceof IFlanItem<?> item && !item.getContentPack().isBlank() ? item.getContentPack() : NO_PACK;
    }
}
