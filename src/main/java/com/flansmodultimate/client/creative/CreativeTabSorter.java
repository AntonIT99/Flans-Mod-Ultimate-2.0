package com.flansmodultimate.client.creative;

import com.flansmodultimate.common.creative.ItemRanking;
import com.flansmodultimate.common.item.IFlanItem;
import com.flansmodultimate.common.types.InfoType;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

import java.text.CollationKey;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Sorts the items of the mod's creative tabs. Tabs hold thousands of items and are read again with every letter typed into the search box, so each order of a
 * tab is worked out once, when it is first shown, and kept until the game builds the tab anew.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class CreativeTabSorter
{
    private static final Map<CreativeModeTab, SortedTab> TABS = new HashMap<>();

    /**
     * The orders of a tab worked out so far.
     *
     * @param source
     *            the items they were made from; the game makes a new collection whenever it builds the tab
     * @param language
     *            the language the names were read in
     * @param rows
     *            the finished rows of sets for each chosen pack
     */
    private record SortedTab(Collection<ItemStack> source, Language language, Map<CreativeSortOrder, List<ItemStack>> orders, Map<String, List<ItemStack>> rows)
    {}

    private record Keyed<K>(ItemStack stack, K key)
    {}

    private record DisplayName(boolean missing, CollationKey name)
    {}

    private record InternalName(String pack, int type, String id)
    {}

    /**
     * @param pack
     *            the content pack the rows are limited to, or empty
     * @param arrange
     *            makes the rows when they are not known yet
     * @return the items of the tab in rows of sets, as a list that must not be changed
     */
    static List<ItemStack> rows(CreativeModeTab tab, String pack, Supplier<List<ItemStack>> arrange)
    {
        return current(tab).rows().computeIfAbsent(pack, key -> List.copyOf(arrange.get()));
    }

    /** @return what is known of the tab as it is now */
    private static SortedTab current(CreativeModeTab tab)
    {
        Collection<ItemStack> source = tab.getDisplayItems();
        SortedTab sorted = TABS.get(tab);
        if (sorted == null || sorted.source() != source || sorted.language() != Language.getInstance())
        {
            sorted = new SortedTab(source, Language.getInstance(), new EnumMap<>(CreativeSortOrder.class), new HashMap<>());
            TABS.put(tab, sorted);
        }
        return sorted;
    }

    /** @return all items of the tab in an order, as a list that must not be changed */
    static List<ItemStack> sorted(CreativeModeTab tab, CreativeSortOrder order)
    {
        SortedTab sorted = current(tab);
        Collection<ItemStack> source = sorted.source();
        return sorted.orders().computeIfAbsent(order, key -> List.copyOf(sort(source, key)));
    }

    /** @return whether an order shows the items of the tab in another sequence than the tab itself */
    static boolean changes(CreativeModeTab tab, CreativeSortOrder order)
    {
        List<ItemStack> original = sorted(tab, CreativeSortOrder.SETS);
        List<ItemStack> sorted = sorted(tab, order);
        for (int i = 0; i < original.size(); i++)
        {
            if (original.get(i) != sorted.get(i))
                return true;
        }
        return false;
    }

    private static Collection<ItemStack> sort(Collection<ItemStack> items, CreativeSortOrder order)
    {
        return switch (order)
        {
            case SETS -> items;
            case KIND -> sortBy(items, perType(items, stack -> ItemRanking.kindOf(typeOf(stack))), Comparator.nullsLast(Comparator.<ItemRanking.Kind> naturalOrder()));
            case STRENGTH -> sortBy(items, perType(items, stack -> ItemRanking.strengthOf(typeOf(stack), stack.copy())), Comparator.nullsLast(Comparator.<Double> reverseOrder()));
            case NAME ->
            {
                Collator collator = Collator.getInstance(Locale.forLanguageTag(Minecraft.getInstance().getLanguageManager().getSelected().replace('_', '-')));
                yield sortBy(items, stack -> new DisplayName(nameOf(stack).isEmpty(), collator.getCollationKey(nameOf(stack))),
                    Comparator.comparing(DisplayName::missing).thenComparing(DisplayName::name));
            }
            case PACK -> sortBy(items, stack -> new InternalName(CreativeTabContents.packOf(stack), typeOf(stack) == null ? -1 : typeOf(stack).getType().ordinal(),
                BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()),
                Comparator.comparing(InternalName::pack, String.CASE_INSENSITIVE_ORDER).thenComparingInt(InternalName::type).thenComparing(InternalName::id));
        };
    }

    /** Works out every key once and sorts by it. Equal items keep their sequence. */
    private static <K> List<ItemStack> sortBy(Collection<ItemStack> items, Function<ItemStack, K> keyOf, Comparator<? super K> comparator)
    {
        List<Keyed<K>> keyed = new ArrayList<>(items.size());
        for (ItemStack stack : items)
            keyed.add(new Keyed<>(stack, keyOf.apply(stack)));
        keyed.sort((first, second) -> comparator.compare(first.key(), second.key()));
        return keyed.stream().map(Keyed::stack).toList();
    }

    /** The key of a definition, read from its first and therefore plain stack; painted and ready-made versions share it. Items without a definition have none. */
    private static <K> Function<ItemStack, K> perType(Collection<ItemStack> items, Function<ItemStack, K> keyOf)
    {
        Map<InfoType, K> keys = new HashMap<>();
        for (ItemStack stack : items)
        {
            InfoType type = typeOf(stack);
            if (type != null && !keys.containsKey(type))
                keys.put(type, keyOf.apply(stack));
        }
        return stack -> keys.get(typeOf(stack));
    }

    static InfoType typeOf(ItemStack stack)
    {
        return stack.getItem() instanceof IFlanItem<?> item ? item.getConfigType() : null;
    }

    private static String nameOf(ItemStack stack)
    {
        String name = ChatFormatting.stripFormatting(stack.getHoverName().getString());
        return name == null ? "" : name.strip();
    }
}
