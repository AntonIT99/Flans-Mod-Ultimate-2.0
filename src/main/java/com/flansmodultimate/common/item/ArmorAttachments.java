package com.flansmodultimate.common.item;

import com.flansmodultimate.common.eras.EraEnforcement;
import com.flansmodultimate.common.item.tooltip.TooltipKeys;
import com.flansmodultimate.common.paintjob.Paintjob;
import com.flansmodultimate.common.types.ArmorAttachmentType;
import com.flansmodultimate.common.types.ArmorPatch;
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
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * What an armour piece wears on its attachment points. The whole items are kept in the data of the piece, in the order they went
 * on. A piece without such data wears the default attachments of its definition; data that is there, even an empty list, is all
 * the piece wears. An attached jetpack is kept in the same list, see {@link JetpackAttachment}.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ArmorAttachments
{
    static final String NBT_ATTACHMENTS = "FlansArmorAttachments";
    /** Where older versions kept an attached jetpack. It is still read, and joins the others at the next change. */
    static final String NBT_OLD_JETPACK = "FlansJetpack";
    /** Marks a saved attachment that came with the piece, which a loadout may replace. */
    private static final String NBT_CAME_WITH_PIECE = "FlansCameWithPiece";
    /** The point a jetpack goes to, which a piece need not name. */
    static final String POINT_BACK = "back";

    /** @return the attachments an armour piece wears, in the order they went on; those whose content pack is gone are left out */
    public static List<ArmorAttachmentType> getAttached(ItemStack armor)
    {
        if (!(armor.getItem() instanceof CustomArmorItem item))
            return List.of();
        CompoundTag data = ItemStackData.view(armor);
        return item instanceof ReplacedArmorItem replaced && !hasOwn(data) ? replaced.getDefaultAttachments() : getAttached(item.getConfigType(), data);
    }

    /** @return the name of an armour piece with what its attachments add to it behind, as in "Field Tunic (Feldwebel, Grossdeutschland)" */
    public static Component getName(Component pieceName, ItemStack armor)
    {
        if (!(armor.getItem() instanceof CustomArmorItem item))
            return pieceName;
        List<ArmorAttachmentType> defaults = item instanceof ReplacedArmorItem replaced ? replaced.getDefaultAttachments() : getDefaults(item.getConfigType(), ItemStackData.view(armor));
        return getName(pieceName, getAttached(armor), defaults);
    }

    /** Suffixes that are left out by default, such as branches, come after those that always show, such as ranks. */
    static Component getName(Component pieceName, List<ArmorAttachmentType> attached, List<ArmorAttachmentType> defaults)
    {
        List<ArmorAttachmentType> named = attached.stream().filter(attachment -> !attachment.isHideDefaultNameSuffix() || !defaults.contains(attachment))
            .sorted(Comparator.comparing(ArmorAttachmentType::isHideDefaultNameSuffix)).toList();
        MutableComponent name = Component.empty().append(pieceName);
        Set<String> added = new HashSet<>();
        for (ArmorAttachmentType attachment : named)
        {
            String suffix = attachment.getNameSuffix();
            if (suffix.isEmpty() || !added.add(suffix))
                continue;
            name.append(added.size() == 1 ? " (" : ", ").append(Component.translatableWithFallback(attachment.getNameTranslationKey() + ".suffix", suffix));
        }
        return added.isEmpty() ? pieceName : name.append(")");
    }

    /** @return whether the data tells what the piece wears, instead of the definition */
    static boolean hasOwn(CompoundTag data)
    {
        return data.contains(NBT_ATTACHMENTS, Tag.TAG_LIST);
    }

    static List<ArmorAttachmentType> getAttached(ArmorType type, CompoundTag data)
    {
        if (!hasOwn(data))
            return getDefaults(type, data);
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

    /** @return what a piece comes with in the paintjob its data tells */
    private static List<ArmorAttachmentType> getDefaults(ArmorType type, CompoundTag data)
    {
        return type.getDefaultAttachments(paintjobOf(type, data));
    }

    private static Paintjob paintjobOf(ArmorType type, CompoundTag data)
    {
        return type.getPaintjob(data.getInt(IPaintableItem.NBT_PAINTJOB_ID));
    }

    @Nullable
    private static ArmorAttachmentType typeOf(CompoundTag savedStack)
    {
        ResourceLocation id = ResourceLocation.tryParse(savedStack.getString("id"));
        return id != null && InfoType.getInfoType(id.getPath()) instanceof ArmorAttachmentType type ? type : null;
    }

    /** @return whether the armour piece has a free point the attachment fits in a paintjob */
    static boolean fits(ArmorAttachmentType attachment, ArmorType armor, @Nullable Paintjob paintjob, List<ArmorAttachmentType> attached, boolean jetpack)
    {
        return armor.takesAttachment(attachment, paintjob) && countAt(attachment.getPoint(), attached, jetpack) < armor.getAttachmentRoom(attachment.getPoint());
    }

    private static boolean fits(ArmorAttachmentType attachment, ArmorType armor, CompoundTag data)
    {
        return fits(attachment, armor, paintjobOf(armor, data), getAttached(armor, data), JetpackAttachment.getSaved(data) != null);
    }

    /** @return the masks one of the attachments brings for a point on an armour texture of these layouts, empty when none does */
    public static List<ArmorPatch> getOwnTintMasks(List<String> layouts, List<ArmorAttachmentType> attached, String point)
    {
        for (ArmorAttachmentType attachment : attached)
        {
            List<ArmorPatch> masks = attachment.getTintMasks(point, layouts);
            if (!masks.isEmpty())
                return masks;
        }
        return List.of();
    }

    /** @return how many attachments are at a point, where a jetpack takes one place on the back */
    private static long countAt(String point, List<ArmorAttachmentType> attached, boolean jetpack)
    {
        return attached.stream().filter(other -> other.getPoint().equals(point)).count() + (jetpack && point.equals(POINT_BACK) ? 1 : 0);
    }

    /** @return whether the piece has room for a jetpack on its back; one that does not name the point takes one */
    static boolean hasRoomForJetpack(ArmorType armor, CompoundTag data)
    {
        return JetpackAttachment.getSaved(data) == null && countAt(POINT_BACK, getAttached(armor, data), false) < jetpackRoom(armor);
    }

    private static int jetpackRoom(ArmorType armor)
    {
        return Math.max(1, armor.getAttachmentRoom(POINT_BACK));
    }

    /** @return the point a saved item is at, or null when it is no longer known */
    @Nullable
    private static String pointOf(CompoundTag savedStack)
    {
        ArmorAttachmentType attachment = typeOf(savedStack);
        if (attachment != null)
            return attachment.getPoint();
        return JetpackAttachment.jetpackOf(savedStack) == null ? null : POINT_BACK;
    }

    /** The saved items of a piece as a list to change, which starts with the default attachments of a piece without data. */
    private static ListTag savedItems(ArmorType type, CompoundTag data, HolderLookup.Provider registries)
    {
        boolean own = hasOwn(data);
        ListTag saved = own ? data.getList(NBT_ATTACHMENTS, Tag.TAG_COMPOUND).copy() : new ListTag();
        if (!own)
            for (ArmorAttachmentType attachment : getDefaults(type, data))
                ModUtils.getItemStack(attachment).ifPresent(stack ->
                {
                    CompoundTag item = ItemStackData.save(stack, registries);
                    item.putBoolean(NBT_CAME_WITH_PIECE, true);
                    saved.add(item);
                });
        if (data.contains(NBT_OLD_JETPACK, Tag.TAG_COMPOUND))
            saved.add(data.getCompound(NBT_OLD_JETPACK).copy());
        return saved;
    }

    private static void store(ItemStack armor, ArmorType type, ListTag saved)
    {
        ItemStackData.update(armor, data ->
        {
            data.remove(NBT_OLD_JETPACK);
            // A bare piece that comes without attachments is the same as a new one.
            if (saved.isEmpty() && getDefaults(type, data).isEmpty())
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

    /** Takes off the attached jetpack. */
    static ItemStack detachJetpack(ItemStack armor, ArmorType type, HolderLookup.Provider registries)
    {
        ListTag saved = savedItems(type, ItemStackData.view(armor), registries);
        for (int i = saved.size() - 1; i >= 0; i--)
            if (JetpackAttachment.jetpackOf(saved.getCompound(i)) != null)
                return detach(armor, type, i, registries);
        return ItemStack.EMPTY;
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
        if (!(carried.getItem() instanceof ArmorAttachmentItem attachment) || !fits(attachment.getConfigType(), type, ItemStackData.view(armor))
            || EraEnforcement.refuses(player, attachment.getConfigType()))
            return false;
        attach(armor, type, carried, player.level().registryAccess());
        player.playSound(SoundEvents.BUNDLE_INSERT, 0.8F, 0.8F);
        return true;
    }

    /** @return whether an armour piece can wear the item once there is room for it */
    public static boolean takes(ItemStack armor, ItemStack attachment)
    {
        if (!(armor.getItem() instanceof CustomArmorItem item))
            return false;
        return attachment.getItem() instanceof ArmorAttachmentItem attachmentItem ? item.getConfigType().takesAttachment(attachmentItem.getConfigType(), item.getPaintjob(armor)) : JetpackAttachment.takes(armor, attachment);
    }

    /**
     * @return everything an armour piece wears, jetpack included, in the order of {@link #takeOff}; an empty stack stands for an
     *         item whose content pack is gone
     */
    public static List<ItemStack> getItems(ItemStack armor, HolderLookup.Provider registries)
    {
        return armor.getItem() instanceof CustomArmorItem item ? getItems(armor, item.getConfigType(), registries) : List.of();
    }

    static List<ItemStack> getItems(ItemStack armor, ArmorType type, HolderLookup.Provider registries)
    {
        ListTag saved = savedItems(type, ItemStackData.view(armor), registries);
        List<ItemStack> items = new ArrayList<>(saved.size());
        for (int i = 0; i < saved.size(); i++)
            items.add(ItemStackData.parse(registries, saved.getCompound(i).copy()));
        return items;
    }

    /** @return the points of an armour piece that still have room, each as often as it has */
    public static List<String> getFreePoints(ItemStack armor)
    {
        if (!(armor.getItem() instanceof CustomArmorItem item))
            return List.of();
        return getFreePoints(item.getConfigType(), ItemStackData.view(armor));
    }

    static List<String> getFreePoints(ArmorType type, CompoundTag data)
    {
        List<ArmorAttachmentType> attached = getAttached(type, data);
        boolean jetpack = JetpackAttachment.getSaved(data) != null;
        List<String> free = new ArrayList<>();
        for (String point : type.getAttachmentPointNames())
            for (long i = countAt(point, attached, jetpack); i < type.getAttachmentRoom(point); i++)
                free.add(point);
        return free;
    }

    /**
     * Server side, for the paintjob table: puts one item of a stack onto an armour piece. When its point is full, the last
     * attachment there makes way and goes back to the player.
     *
     * @return whether it was put on
     */
    public static boolean putOn(Player player, ItemStack armor, ItemStack attachment)
    {
        if (!takes(armor, attachment) || !(armor.getItem() instanceof CustomArmorItem item) || !(attachment.getItem() instanceof IFlanItem<?> flanItem)
            || EraEnforcement.refuses(player, flanItem.getConfigType()))
            return false;
        ArmorType type = item.getConfigType();
        HolderLookup.Provider registries = player.level().registryAccess();
        boolean jetpack = !(flanItem.getConfigType() instanceof ArmorAttachmentType);
        String point = flanItem.getConfigType() instanceof ArmorAttachmentType attachmentType ? attachmentType.getPoint() : POINT_BACK;
        // The new one leaves its stack first, so that a stack that is full of what comes back has room for it.
        ItemStack one = attachment.split(1);
        makeRoom(armor, type, point, jetpack, registries).forEach(removed -> giveBack(player, removed));
        attach(armor, type, one, registries);
        player.level().playSound(null, player.blockPosition(), SoundEvents.BUNDLE_INSERT, player.getSoundSource(), 0.8F, 0.8F);
        return true;
    }

    /** Takes attachments off a point until one more fits there. A jetpack also makes way for another one. */
    static List<ItemStack> makeRoom(ItemStack armor, ArmorType type, String point, boolean jetpack, HolderLookup.Provider registries)
    {
        List<ItemStack> removed = new ArrayList<>();
        int room = jetpack ? jetpackRoom(type) : type.getAttachmentRoom(point);
        if (jetpack)
        {
            ItemStack worn = detachJetpack(armor, type, registries);
            if (!worn.isEmpty())
                removed.add(worn);
        }
        while (true)
        {
            ListTag saved = savedItems(type, ItemStackData.view(armor), registries);
            int last = -1;
            int count = 0;
            for (int i = 0; i < saved.size(); i++)
            {
                if (point.equals(pointOf(saved.getCompound(i))))
                {
                    last = i;
                    count++;
                }
            }
            if (last < 0 || count < room)
                return removed;
            ItemStack taken = detach(armor, type, last, registries);
            if (taken.isEmpty())
                return removed;
            removed.add(taken);
        }
    }

    /**
     * Server side, for the paintjob table: takes one of the {@linkplain #getItems items} off an armour piece and gives it to the
     * player.
     *
     * @return whether it came off
     */
    public static boolean takeOff(Player player, ItemStack armor, int index, Item expected)
    {
        if (!(armor.getItem() instanceof CustomArmorItem item))
            return false;
        HolderLookup.Provider registries = player.level().registryAccess();
        List<ItemStack> items = getItems(armor, item.getConfigType(), registries);
        if (index < 0 || index >= items.size() || items.get(index).isEmpty() || !items.get(index).is(expected))
            return false;
        giveBack(player, detach(armor, item.getConfigType(), index, registries));
        player.level().playSound(null, player.blockPosition(), SoundEvents.BUNDLE_REMOVE_ONE, player.getSoundSource(), 0.8F, 0.8F);
        return true;
    }

    static void giveBack(Player player, ItemStack stack)
    {
        if (!stack.isEmpty() && !player.getInventory().add(stack))
            player.drop(stack, false);
    }

    /**
     * Puts an attachment a loadout names onto a piece. It takes the place of a default attachment at the same point, but not of
     * another one the loadout put there before.
     */
    public static void equip(ItemStack armor, ArmorAttachmentType attachment)
    {
        if (armor.getItem() instanceof CustomArmorItem item)
            equip(armor, item.getConfigType(), attachment);
    }

    static void equip(ItemStack armor, ArmorType type, ArmorAttachmentType attachment)
    {
        ModUtils.getItemStack(attachment).ifPresent(stack -> equip(armor, type, attachment, stack, ItemStackData.builtInRegistries()));
    }

    static void equip(ItemStack armor, ArmorType type, ArmorAttachmentType attachment, ItemStack stack, HolderLookup.Provider registries)
    {
        CompoundTag data = ItemStackData.view(armor);
        if (!type.takesAttachment(attachment, paintjobOf(type, data)))
            return;
        if (!fits(attachment, type, data))
        {
            ListTag saved = savedItems(type, data, registries);
            int replaced = 0;
            while (replaced < saved.size() && !(saved.getCompound(replaced).getBoolean(NBT_CAME_WITH_PIECE) && attachment.getPoint().equals(pointOf(saved.getCompound(replaced)))))
                replaced++;
            if (replaced == saved.size())
                return;
            saved.remove(replaced);
            store(armor, type, saved);
        }
        attach(armor, type, stack, registries);
    }

    /**
     * Puts on what a merged definition wore. It counts as having come with the piece, so an attachment that a loadout names for the
     * same point takes its place.
     *
     * @param without
     *            the default attachments it did not wear
     */
    public static void equipReplaced(ItemStack armor, ArmorType type, List<ArmorAttachmentType> attachments, List<ArmorAttachmentType> without)
    {
        without.forEach(attachment -> detach(armor, type, attachment, ItemStackData.builtInRegistries()));
        attachments.forEach(attachment -> ModUtils.getItemStack(attachment).ifPresent(stack -> equipReplaced(armor, type, attachment, stack, ItemStackData.builtInRegistries())));
    }

    private static void equipReplaced(ItemStack armor, ArmorType type, ArmorAttachmentType attachment, ItemStack stack, HolderLookup.Provider registries)
    {
        equip(armor, type, attachment, stack, registries);
        // The stack is empty once it went on, as the last of the saved ones.
        if (!stack.isEmpty())
            return;
        ListTag saved = savedItems(type, ItemStackData.view(armor), registries);
        saved.getCompound(saved.size() - 1).putBoolean(NBT_CAME_WITH_PIECE, true);
        store(armor, type, saved);
    }

    /**
     * Puts what somebody chose for a point of a piece in the place of everything there. A jetpack on the back stays, and takes its
     * room.
     *
     * @param chosen
     *            the attachments for the point; empty to leave it bare
     */
    public static void replace(ItemStack armor, String point, List<ArmorAttachmentType> chosen)
    {
        if (armor.getItem() instanceof CustomArmorItem item)
            replace(armor, item.getConfigType(), point, chosen, ItemStackData.builtInRegistries());
    }

    static void replace(ItemStack armor, ArmorType type, String point, List<ArmorAttachmentType> chosen, HolderLookup.Provider registries)
    {
        CompoundTag data = ItemStackData.view(armor);
        ListTag saved = savedItems(type, data, registries);
        // The new ones take the place in the order too, so that they stay below what covers the old ones.
        int place = saved.size();
        for (int i = saved.size() - 1; i >= 0; i--)
        {
            ArmorAttachmentType worn = typeOf(saved.getCompound(i));
            if (worn == null || !worn.getPoint().equals(point))
                continue;
            saved.remove(i);
            place = i;
        }
        int room = type.getAttachmentRoom(point) - (POINT_BACK.equals(point) && JetpackAttachment.getSaved(data) != null ? 1 : 0);
        for (ArmorAttachmentType attachment : chosen)
        {
            ItemStack stack = room > 0 && type.takesAttachment(attachment, paintjobOf(type, data)) && attachment.getPoint().equals(point) ? ModUtils.getItemStack(attachment).orElse(ItemStack.EMPTY) : ItemStack.EMPTY;
            if (stack.isEmpty())
                continue;
            saved.add(place++, ItemStackData.save(stack, registries));
            room--;
        }
        store(armor, type, saved);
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
            giveBack(player, detach(armor, item.getConfigType(), attachment, player.level().registryAccess()));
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
