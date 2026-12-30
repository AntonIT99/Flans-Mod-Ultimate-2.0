package com.flansmodultimate.common.item;

import com.flansmodultimate.common.eras.EraEnforcement;
import com.flansmodultimate.common.item.tooltip.TooltipKeys;
import com.flansmodultimate.common.paintjob.Paintjob;
import com.flansmodultimate.common.types.ArmorAttachmentType;
import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.JetpackType;
import com.flansmodultimate.common.types.PaintedType;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.platform.item.ItemStackData;
import com.flansmodultimate.util.ModUtils;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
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

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Jetpack items attached to another armour piece. The whole jetpack stack is kept among the {@link ArmorAttachments} of the
 * piece, at the point {@code back}, so it follows the piece everywhere and comes off as it went on. Only its jetpack, its look and its fall protection count while it is attached.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JetpackAttachment
{
    /** @return the type of the jetpack item attached to the armour piece, or null */
    @Nullable
    public static ArmorType getAttached(ItemStack armor)
    {
        CompoundTag saved = getSaved(ItemStackData.view(armor));
        return saved == null ? null : jetpackOf(saved);
    }

    /** @return the attached jetpack in the data of an armour piece, or null; one whose content pack is gone does not count */
    @Nullable
    static CompoundTag getSaved(CompoundTag data)
    {
        if (data.contains(ArmorAttachments.NBT_ATTACHMENTS, Tag.TAG_LIST))
        {
            ListTag saved = data.getList(ArmorAttachments.NBT_ATTACHMENTS, Tag.TAG_COMPOUND);
            for (int i = 0; i < saved.size(); i++)
                if (jetpackOf(saved.getCompound(i)) != null)
                    return saved.getCompound(i);
        }
        if (!data.contains(ArmorAttachments.NBT_OLD_JETPACK, Tag.TAG_COMPOUND))
            return null;
        CompoundTag old = data.getCompound(ArmorAttachments.NBT_OLD_JETPACK);
        return jetpackOf(old) == null ? null : old;
    }

    /** @return the type of a saved item if it is a jetpack, or null */
    @Nullable
    static ArmorType jetpackOf(CompoundTag savedStack)
    {
        ResourceLocation id = ResourceLocation.tryParse(savedStack.getString("id"));
        return id != null && BuiltInRegistries.ITEM.get(id) instanceof CustomArmorItem item && item.getConfigType().getJetpack() != null ? item.getConfigType() : null;
    }

    /** @return the paintjob of the jetpack item attached to the armour piece, or null */
    @Nullable
    public static Paintjob getAttachedPaintjob(ItemStack armor)
    {
        CompoundTag saved = getSaved(ItemStackData.view(armor));
        if (saved == null)
            return null;
        ResourceLocation id = ResourceLocation.tryParse(saved.getString("id"));
        return id != null && BuiltInRegistries.ITEM.get(id) instanceof CustomArmorItem item ? item.getPaintjob(ItemStackData.viewSaved(saved)) : null;
    }

    /** @return the jetpack the armour piece flies with, its own or the attached one, or null */
    @Nullable
    public static JetpackType getJetpack(ItemStack armor)
    {
        if (!(armor.getItem() instanceof CustomArmorItem item))
            return null;
        JetpackType own = item.getConfigType().getJetpack();
        if (own != null)
            return own;
        ArmorType attached = getAttached(armor);
        return attached == null ? null : attached.getJetpack();
    }

    /** @return whether the armour piece, or the jetpack attached to it, spares its wearer fall damage */
    public static boolean negatesFallDamage(ItemStack armor)
    {
        if (!(armor.getItem() instanceof CustomArmorItem item))
            return false;
        if (item.getConfigType().isNegateFallDamage())
            return true;
        ArmorType attached = getAttached(armor);
        return attached != null && attached.isNegateFallDamage();
    }

    /** @return whether the jetpack item can go onto the armour piece as it is */
    public static boolean fits(ItemStack jetpack, ItemStack armor)
    {
        return takes(armor, jetpack) && ArmorAttachments.hasRoomForJetpack(((CustomArmorItem) armor.getItem()).getConfigType(), ItemStackData.view(armor));
    }

    /** @return whether the armour piece can wear the jetpack item once its back is free */
    static boolean takes(ItemStack armor, ItemStack jetpack)
    {
        return jetpack.getItem() instanceof CustomArmorItem jetpackItem && armor.getItem() instanceof CustomArmorItem armorItem && jetpackItem.getConfigType().fitsJetpackOn(armorItem.getConfigType())
            && !jetpackItem.isDepleted(jetpack);
    }

    /** @return the jetpack taken off the armour piece, or an empty stack; one whose content pack is gone stays on */
    private static ItemStack detach(ItemStack armor, HolderLookup.Provider registries)
    {
        return armor.getItem() instanceof CustomArmorItem item ? ArmorAttachments.detachJetpack(armor, item.getConfigType(), registries) : ItemStack.EMPTY;
    }

    /**
     * A click on an armour piece in an inventory: a carried jetpack that fits goes onto it, and a right click with nothing
     * carried takes it off again. Runs on both sides, as every inventory click does.
     *
     * @return whether the click is used up, so that it does not swap or pick up the piece
     */
    static boolean click(ItemStack armor, ItemStack carried, Slot slot, ClickAction action, Player player, SlotAccess carriedAccess)
    {
        if (!slot.allowModification(player))
            return false;
        if (carried.isEmpty())
        {
            if (action != ClickAction.SECONDARY)
                return false;
            ItemStack jetpack = detach(armor, player.level().registryAccess());
            if (jetpack.isEmpty())
                return false;
            carriedAccess.set(jetpack);
            player.playSound(SoundEvents.BUNDLE_REMOVE_ONE, 0.8F, 0.8F);
            return true;
        }
        if (!fits(carried, armor) || EraEnforcement.refuses(player, ((CustomArmorItem) carried.getItem()).getConfigType()))
            return false;
        ArmorAttachments.attach(armor, ((CustomArmorItem) armor.getItem()).getConfigType(), carried, player.level().registryAccess());
        player.playSound(SoundEvents.BUNDLE_INSERT, 0.8F, 0.8F);
        return true;
    }

    /** Server side: hands a player the attached jetpack back when an era restriction blocks it on a piece they may wear. */
    static void removeEraBlocked(Player player, ItemStack armor)
    {
        ArmorType attached = getAttached(armor);
        if (attached == null || !EraEnforcement.refuses(player, attached))
            return;
        ArmorAttachments.giveBack(player, detach(armor, player.level().registryAccess()));
    }

    /** Names the attached jetpack or tells that this one can be attached, and explains how to fly with it. */
    static void appendHoverText(ItemStack armor, List<Component> tooltip)
    {
        ArmorType attached = getAttached(armor);
        if (attached != null)
            tooltip.add(Component.translatable(TooltipKeys.JETPACK_ATTACHED, ModUtils.getDisplayName(attached)).withStyle(ChatFormatting.GRAY));
        else if (armor.getItem() instanceof CustomArmorItem item && item.getConfigType().isAttachableJetpack())
            tooltip.add(Component.translatable(TooltipKeys.JETPACK_ATTACHABLE).withStyle(ChatFormatting.GRAY));
        if (getJetpack(armor) != null)
            tooltip.add(Component.translatable(TooltipKeys.JETPACK_FLY, Component.keybind("key.jump")).withStyle(ChatFormatting.GRAY));
    }

    /** @return the armour types a loadout names, the piece first and then what is attached to it, as in {@code chestplate+jetpack} */
    public static List<InfoType> getLoadoutTypes(String definition, @Nullable IContentProvider provider)
    {
        return getLoadoutPieces(definition, provider).stream().map(PaintedType::type).toList();
    }

    /** As {@link #getLoadoutTypes}, each in the paintjob it is named in. */
    public static List<PaintedType> getLoadoutPieces(String definition, @Nullable IContentProvider provider)
    {
        PaintedType whole = PaintedType.resolve(definition, provider);
        if (whole != null)
            return List.of(whole);
        return Arrays.stream(definition.split("\\+")).map(part -> PaintedType.resolve(part, provider)).filter(Objects::nonNull).toList();
    }

    /** @return the armour piece a team, class or bot loadout names, in the paintjob of {@code piece@paintjob} and with the jetpack or armour attachments named after plus signs, as far as they fit */
    public static ItemStack createLoadoutArmor(@Nullable String definition, @Nullable IContentProvider provider)
    {
        if (definition == null)
            return ItemStack.EMPTY;
        List<PaintedType> pieces = getLoadoutPieces(definition, provider);
        ItemStack armor = pieces.isEmpty() ? ItemStack.EMPTY : pieces.get(0).createStack();
        for (PaintedType piece : pieces.subList(Math.min(1, pieces.size()), pieces.size()))
        {
            if (piece.type() instanceof ArmorAttachmentType attachment)
            {
                ArmorAttachments.equip(armor, attachment);
                continue;
            }
            ItemStack jetpack = piece.createStack();
            if (fits(jetpack, armor))
                ArmorAttachments.attach(armor, ((CustomArmorItem) armor.getItem()).getConfigType(), jetpack, ItemStackData.builtInRegistries());
        }
        return armor;
    }
}
