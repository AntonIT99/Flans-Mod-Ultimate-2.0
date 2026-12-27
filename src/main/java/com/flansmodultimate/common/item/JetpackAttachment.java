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
 * Jetpack items attached to another armour piece. The whole jetpack stack is kept in the data of the piece, so it follows the
 * piece everywhere and comes off as it went on. Only its jetpack, its look and its fall protection count while it is attached.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JetpackAttachment
{
    static final String NBT_JETPACK = "FlansJetpack";

    /** @return the type of the jetpack item attached to the armour piece, or null */
    @Nullable
    public static ArmorType getAttached(ItemStack armor)
    {
        CompoundTag tag = ItemStackData.view(armor);
        if (!tag.contains(NBT_JETPACK))
            return null;
        ResourceLocation id = ResourceLocation.tryParse(tag.getCompound(NBT_JETPACK).getString("id"));
        return id != null && BuiltInRegistries.ITEM.get(id) instanceof CustomArmorItem item && item.getConfigType().getJetpack() != null ? item.getConfigType() : null;
    }

    /** @return the paintjob of the jetpack item attached to the armour piece, or null */
    @Nullable
    public static Paintjob getAttachedPaintjob(ItemStack armor)
    {
        CompoundTag saved = ItemStackData.view(armor).getCompound(NBT_JETPACK);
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
        return jetpack.getItem() instanceof CustomArmorItem jetpackItem && armor.getItem() instanceof CustomArmorItem armorItem && jetpackItem.getConfigType().fitsJetpackOn(armorItem.getConfigType())
            && !jetpackItem.isDepleted(jetpack) && !ItemStackData.view(armor).contains(NBT_JETPACK);
    }

    /** Puts one jetpack of the stack onto the armour piece, and takes it from the stack. */
    static void attach(ItemStack armor, ItemStack jetpack, HolderLookup.Provider registries)
    {
        CompoundTag saved = ItemStackData.save(jetpack.split(1), registries);
        ItemStackData.update(armor, tag -> tag.put(NBT_JETPACK, saved));
    }

    /** @return the jetpack taken off the armour piece, or an empty stack; one whose content pack is gone stays on */
    static ItemStack detach(ItemStack armor, HolderLookup.Provider registries)
    {
        CompoundTag tag = ItemStackData.view(armor);
        if (!tag.contains(NBT_JETPACK))
            return ItemStack.EMPTY;
        ItemStack jetpack = ItemStackData.parse(registries, tag.getCompound(NBT_JETPACK).copy());
        if (!jetpack.isEmpty())
            ItemStackData.update(armor, data -> data.remove(NBT_JETPACK));
        return jetpack;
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
        attach(armor, carried, player.level().registryAccess());
        player.playSound(SoundEvents.BUNDLE_INSERT, 0.8F, 0.8F);
        return true;
    }

    /** Server side: hands a player the attached jetpack back when an era restriction blocks it on a piece they may wear. */
    static void removeEraBlocked(Player player, ItemStack armor)
    {
        ArmorType attached = getAttached(armor);
        if (attached == null || !EraEnforcement.refuses(player, attached))
            return;
        ItemStack jetpack = detach(armor, player.level().registryAccess());
        if (!jetpack.isEmpty() && !player.getInventory().add(jetpack))
            player.drop(jetpack, false);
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

    private static List<PaintedType> getLoadoutPieces(String definition, @Nullable IContentProvider provider)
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
                attach(armor, jetpack, ItemStackData.builtInRegistries());
        }
        return armor;
    }
}
