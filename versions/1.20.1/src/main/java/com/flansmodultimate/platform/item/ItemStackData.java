package com.flansmodultimate.platform.item;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionUtils;

import java.util.List;
import java.util.function.Consumer;

/**
 * Version boundary for custom item data and item-stack serialization.
 * Business code should not depend directly on Minecraft's item NBT or data-component API.
 */
public final class ItemStackData
{
    private ItemStackData()
    {}

    public static boolean has(ItemStack stack)
    {
        CompoundTag tag = stack.getTag();
        return tag != null && !tag.isEmpty();
    }

    /** Returns a detached copy which can safely be inspected or edited. */
    public static CompoundTag copy(ItemStack stack)
    {
        CompoundTag tag = stack.getTag();
        return tag == null ? new CompoundTag() : tag.copy();
    }

    /**
     * Returns the stack's own data for reading only, without the cost of {@link #copy}, which matters for getters asked many
     * times a tick. Never modify the result or keep it: edit through {@link #copy} and {@link #set} or {@link #update}.
     */
    public static CompoundTag view(ItemStack stack)
    {
        CompoundTag tag = stack.getTag();
        return tag == null ? new CompoundTag() : tag;
    }

    public static void set(ItemStack stack, CompoundTag tag)
    {
        stack.setTag(tag.isEmpty() ? null : tag.copy());
    }

    public static void update(ItemStack stack, Consumer<CompoundTag> update)
    {
        CompoundTag tag = copy(stack);
        update.accept(tag);
        set(stack, tag);
    }

    // Part of the cross-version platform signature; other loader versions use the parameter.
    @SuppressWarnings("java:S1172")
    public static CompoundTag save(ItemStack stack, HolderLookup.Provider registries)
    {
        return stack.save(new CompoundTag());
    }

    // Part of the cross-version platform signature; other loader versions use the parameter.
    @SuppressWarnings("java:S1172")
    public static void save(ItemStack stack, HolderLookup.Provider registries, CompoundTag target)
    {
        stack.save(target);
    }

    // Part of the cross-version platform signature; other loader versions use the parameter.
    @SuppressWarnings("java:S1172")
    public static ItemStack parse(HolderLookup.Provider registries, CompoundTag tag)
    {
        return tag.isEmpty() ? ItemStack.EMPTY : ItemStack.of(tag);
    }

    /** For stacks whose components only reference static built-in registries. */
    public static ItemStack parseBuiltIn(CompoundTag tag)
    {
        return parse(builtInRegistries(), tag);
    }

    /** Registry view for content-pack stacks that only use vanilla/static registry entries. */
    public static HolderLookup.Provider builtInRegistries()
    {
        return RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    public static CompoundTag saveBuiltIn(ItemStack stack)
    {
        return save(stack, builtInRegistries());
    }

    /** The custom data within a stack saved by {@link #save}, for reading only. */
    public static CompoundTag viewSaved(CompoundTag savedStack)
    {
        return savedStack.getCompound("tag");
    }

    /** A stack of another item with the count and everything else the given one carries. */
    public static ItemStack withItem(ItemStack stack, Item item)
    {
        // By way of the saved form, which also holds what other mods attached to the stack.
        CompoundTag saved = saveBuiltIn(stack);
        saved.putString("id", BuiltInRegistries.ITEM.getKey(item).toString());
        return ItemStack.of(saved);
    }

    /** Whether both stacks hold the same item with the same custom data, ignoring count. */
    public static boolean isSameItemSameData(ItemStack first, ItemStack second)
    {
        return ItemStack.isSameItemSameTags(first, second);
    }

    /** Damages the stack, breaking it with the usual effects when it runs out of durability. */
    public static void hurtAndBreak(ItemStack stack, int amount, LivingEntity entity, EquipmentSlot slot)
    {
        stack.hurtAndBreak(amount, entity, owner -> owner.broadcastBreakEvent(slot));
    }

    /** A stack of the item, such as a potion or splash potion, holding the given potion. */
    public static ItemStack potion(Item item, Potion potion)
    {
        return PotionUtils.setPotion(new ItemStack(item), potion);
    }

    /** A signed written book with one page per component. */
    public static ItemStack writtenBook(String title, String author, List<Component> pages)
    {
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        CompoundTag tag = book.getOrCreateTag();
        tag.putString(WrittenBookItem.TAG_TITLE, title);
        tag.putString(WrittenBookItem.TAG_AUTHOR, author);
        ListTag pageList = new ListTag();
        for (Component page : pages)
            pageList.add(StringTag.valueOf(Component.Serializer.toJson(page)));
        tag.put(WrittenBookItem.TAG_PAGES, pageList);
        return book;
    }

    /** Marks a written book as a copy: 0 for the original, 1 for a copy of it, 2 for a copy of a copy, 3 for tattered. */
    public static void setBookGeneration(ItemStack book, int generation)
    {
        book.getOrCreateTag().putInt(WrittenBookItem.TAG_GENERATION, generation);
    }
}
