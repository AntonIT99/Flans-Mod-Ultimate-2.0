package com.flansmodultimate.common.item;

import com.flansmodultimate.common.eras.EraEnforcement;
import com.flansmodultimate.common.item.tooltip.TooltipKeys;
import com.flansmodultimate.common.types.ArmorAttachmentType;
import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.platform.item.ItemStackData;
import com.flansmodultimate.util.ModUtils;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * What an armour piece wears on its attachment points. The whole items are kept in the data of the piece, in the order they went
 * on. A piece without such data wears the default attachments of its definition; data that is there, even an empty list, is all
 * the piece wears.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ArmorAttachments
{
    static final String NBT_ATTACHMENTS = "FlansArmorAttachments";

    /** @return the attachments an armour piece wears, in the order they went on; those whose content pack is gone are left out */
    public static List<ArmorAttachmentType> getAttached(ItemStack armor)
    {
        return armor.getItem() instanceof CustomArmorItem item ? getAttached(item.getConfigType(), ItemStackData.view(armor)) : List.of();
    }

    static List<ArmorAttachmentType> getAttached(ArmorType type, CompoundTag data)
    {
        if (!data.contains(NBT_ATTACHMENTS, Tag.TAG_LIST))
            return type.getDefaultAttachments();
        ListTag saved = data.getList(NBT_ATTACHMENTS, Tag.TAG_COMPOUND);
        List<ArmorAttachmentType> attached = new ArrayList<>(saved.size());
        for (int i = 0; i < saved.size(); i++)
        {
            ArmorAttachmentType attachment = typeOf(saved.getCompound(i));
            if (attachment != null)
                attached.add(attachment);
        }
        return attached;
    }

    @Nullable
    private static ArmorAttachmentType typeOf(CompoundTag savedStack)
    {
        ResourceLocation id = ResourceLocation.tryParse(savedStack.getString("id"));
        return id != null && InfoType.getInfoType(id.getPath()) instanceof ArmorAttachmentType type ? type : null;
    }

    /** @return whether the armour piece has a free point the attachment fits */
    static boolean fits(ArmorAttachmentType attachment, ArmorType armor, List<ArmorAttachmentType> attached)
    {
        return armor.takesAttachment(attachment) && attached.stream().filter(other -> other.getPoint().equals(attachment.getPoint())).count() < armor.getAttachmentRoom(attachment.getPoint());
    }

    /** The saved items of a piece as a list to change, which starts with the default attachments of a piece without data. */
    private static ListTag savedItems(ArmorType type, CompoundTag data, HolderLookup.Provider registries)
    {
        if (data.contains(NBT_ATTACHMENTS, Tag.TAG_LIST))
            return data.getList(NBT_ATTACHMENTS, Tag.TAG_COMPOUND).copy();
        ListTag saved = new ListTag();
        for (ArmorAttachmentType attachment : type.getDefaultAttachments())
            ModUtils.getItemStack(attachment).ifPresent(stack -> saved.add(ItemStackData.save(stack, registries)));
        return saved;
    }

    private static void store(ItemStack armor, ArmorType type, ListTag saved)
    {
        ItemStackData.update(armor, data ->
        {
            // A bare piece that comes without attachments is the same as a new one.
            if (saved.isEmpty() && type.getDefaultAttachments().isEmpty())
                data.remove(NBT_ATTACHMENTS);
            else
                data.put(NBT_ATTACHMENTS, saved);
        });
    }

    /** Puts one attachment of the stack onto the armour piece, and takes it from the stack. */
    static void attach(ItemStack armor, ArmorType type, ItemStack attachment, HolderLookup.Provider registries)
    {
        ListTag saved = savedItems(type, ItemStackData.view(armor), registries);
        saved.add(ItemStackData.save(attachment.split(1), registries));
        store(armor, type, saved);
    }

    /** @return the last attachment, taken off the armour piece, or an empty stack; one whose content pack is gone stays on */
    static ItemStack detachLast(ItemStack armor, ArmorType type, HolderLookup.Provider registries)
    {
        return detach(armor, type, savedItems(type, ItemStackData.view(armor), registries).size() - 1, registries);
    }

    /** Takes off the last attachment of a type. */
    static ItemStack detach(ItemStack armor, ArmorType type, ArmorAttachmentType attachment, HolderLookup.Provider registries)
    {
        ListTag saved = savedItems(type, ItemStackData.view(armor), registries);
        for (int i = saved.size() - 1; i >= 0; i--)
            if (typeOf(saved.getCompound(i)) == attachment)
                return detach(armor, type, i, registries);
        return ItemStack.EMPTY;
    }

    /** Takes off the attachment at an index of the saved items, or the closest one before it that still exists. */
    private static ItemStack detach(ItemStack armor, ArmorType type, int index, HolderLookup.Provider registries)
    {
        ListTag saved = savedItems(type, ItemStackData.view(armor), registries);
        for (int i = index; i >= 0; i--)
        {
            ItemStack attachment = ItemStackData.parse(registries, saved.getCompound(i).copy());
            if (attachment.isEmpty())
                continue;
            saved.remove(i);
            store(armor, type, saved);
            return attachment;
        }
        return ItemStack.EMPTY;
    }

    /**
     * A click on an armour piece in an inventory: a carried attachment goes to its free point, and a right click with nothing
     * carried takes the last one off again. Runs on both sides, as every inventory click does.
     *
     * @return whether the click is used up, so that it does not swap or pick up the piece
     */
    static boolean click(ItemStack armor, ItemStack carried, Slot slot, ClickAction action, Player player, SlotAccess carriedAccess)
    {
        if (!(armor.getItem() instanceof CustomArmorItem item) || !item.getConfigType().hasAttachmentPoints() && getAttached(armor).isEmpty() || !slot.allowModification(player))
            return false;
        ArmorType type = item.getConfigType();
        if (carried.isEmpty())
        {
            if (action != ClickAction.SECONDARY)
                return false;
            ItemStack attachment = detachLast(armor, type, player.level().registryAccess());
            if (attachment.isEmpty())
                return false;
            carriedAccess.set(attachment);
            player.playSound(SoundEvents.BUNDLE_REMOVE_ONE, 0.8F, 0.8F);
            return true;
        }
        if (!(carried.getItem() instanceof ArmorAttachmentItem attachment) || !fits(attachment.getConfigType(), type, getAttached(armor))
            || EraEnforcement.refuses(player, attachment.getConfigType()))
            return false;
        attach(armor, type, carried, player.level().registryAccess());
        player.playSound(SoundEvents.BUNDLE_INSERT, 0.8F, 0.8F);
        return true;
    }

    /**
     * Puts an attachment a loadout names onto a piece. It takes the place of a default attachment at the same point, but not of
     * another one the loadout put there before.
     */
    public static void equip(ItemStack armor, ArmorAttachmentType attachment)
    {
        if (armor.getItem() instanceof CustomArmorItem item)
            ModUtils.getItemStack(attachment).ifPresent(stack -> equip(armor, item.getConfigType(), attachment, stack, ItemStackData.builtInRegistries()));
    }

    static void equip(ItemStack armor, ArmorType type, ArmorAttachmentType attachment, ItemStack stack, HolderLookup.Provider registries)
    {
        if (!type.takesAttachment(attachment))
            return;
        CompoundTag data = ItemStackData.view(armor);
        if (!fits(attachment, type, getAttached(type, data)))
        {
            if (data.contains(NBT_ATTACHMENTS, Tag.TAG_LIST))
                return;
            ListTag saved = savedItems(type, data, registries);
            for (int i = 0; i < saved.size(); i++)
            {
                ArmorAttachmentType worn = typeOf(saved.getCompound(i));
                if (worn != null && worn.getPoint().equals(attachment.getPoint()))
                {
                    saved.remove(i);
                    break;
                }
            }
            store(armor, type, saved);
        }
        attach(armor, type, stack, registries);
    }

    /** Server side: hands a player the attachments back that an era restriction blocks on a piece they may wear. */
    static void removeEraBlocked(Player player, ItemStack armor)
    {
        List<ArmorAttachmentType> attached = getAttached(armor);
        if (attached.isEmpty() || !(armor.getItem() instanceof CustomArmorItem item))
            return;
        for (ArmorAttachmentType attachment : attached)
        {
            if (!EraEnforcement.refuses(player, attachment))
                continue;
            ItemStack removed = detach(armor, item.getConfigType(), attachment, player.level().registryAccess());
            if (!removed.isEmpty() && !player.getInventory().add(removed))
                player.drop(removed, false);
        }
    }

    /** Names what the piece wears, and tells how to take it off or that there is room for more. */
    static void appendHoverText(ItemStack armor, List<Component> tooltip)
    {
        if (!(armor.getItem() instanceof CustomArmorItem item))
            return;
        List<ArmorAttachmentType> attached = getAttached(armor);
        for (ArmorAttachmentType attachment : attached)
            tooltip.add(Component.translatable(TooltipKeys.ARMOR_ATTACHMENT_ATTACHED, ModUtils.getDisplayName(attachment)).withStyle(ChatFormatting.GRAY));
        if (!attached.isEmpty())
            tooltip.add(Component.translatable(TooltipKeys.ARMOR_ATTACHMENT_DETACH).withStyle(ChatFormatting.DARK_GRAY));
        else if (item.getConfigType().hasAttachmentPoints())
            tooltip.add(Component.translatable(TooltipKeys.ARMOR_ATTACHMENT_ROOM).withStyle(ChatFormatting.DARK_GRAY));
    }
}
