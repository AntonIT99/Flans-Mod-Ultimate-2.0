package com.flansmodultimate.common.species;

import com.flansmodultimate.common.eras.EraRestrictions;
import com.flansmodultimate.common.item.CustomArmorItem;
import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.SpeciesType;
import com.flansmodultimate.platform.entity.EntityPlatform;
import com.flansmodultimate.util.ModUtils;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** Puts on the armors that are the body of a species, such as those of droids. Server side. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SpeciesArmors
{
    /** Every armor that is a body of the species, by name. */
    public static List<ArmorType> of(SpeciesType species)
    {
        return InfoType.getInfoTypes().values().stream().filter(ArmorType.class::isInstance).map(ArmorType.class::cast)
            .filter(armor -> armor.getBodyState() != null && armor.getBodyState().species() == species).distinct().sorted(Comparator.comparing(ArmorType::getShortName)).toList();
    }

    /** The armors of the species the player may pick from: every one, or only those they wear or carry. */
    public static List<ArmorType> selectable(ServerPlayer player, SpeciesType species, boolean every)
    {
        return of(species).stream().filter(armor -> every || isWorn(player, armor) || carriedSlot(player, armor) >= 0 && EraRestrictions.check(player, armor).allowed()).toList();
    }

    /**
     * Makes the player wear the armor. One they carry changes places with the piece worn so far; a new one is only made for
     * whoever may have every armor.
     *
     * @return why it cannot be done, or empty when the player wears it
     */
    public static Optional<Component> wear(ServerPlayer player, ArmorType armor, boolean every)
    {
        if (isWorn(player, armor))
            return Optional.empty();
        int carried = carriedSlot(player, armor);
        if (carried < 0 && !every)
            return refusal(player, " does not carry the armor ", armor);
        if (!every && !EraRestrictions.check(player, armor).allowed())
            return refusal(player, " cannot use this in the present era: ", armor);
        BodyState body = armor.getBodyState();
        if (body != null && !SpeciesSize.fits(player, body.body()))
            return refusal(player, " has no room here for ", armor);

        Inventory inventory = player.getInventory();
        ItemStack piece = carried >= 0 ? inventory.getItem(carried) : ModUtils.getItemStack(armor).orElse(ItemStack.EMPTY);
        if (!(piece.getItem() instanceof CustomArmorItem item))
            return refusal(player, " cannot wear ", armor);
        if (carried >= 0 && item.isInactive(piece, player))
            return refusal(player, " carries one that does not work at the moment: ", armor);
        return putOn(player, armor, piece, item.getEquipmentSlot(), carried);
    }

    /**
     * Puts the piece in its slot and the one worn there so far in the place it came from, or in a free one. A body that costs the player
     * nothing is not kept when a new one replaces it, or trying out droids would fill the inventory.
     */
    private static Optional<Component> putOn(ServerPlayer player, ArmorType armor, ItemStack piece, EquipmentSlot slot, int carried)
    {
        Inventory inventory = player.getInventory();
        ItemStack before = player.getItemBySlot(slot);
        if (!before.isEmpty() && !player.isCreative() && EntityPlatform.isBoundToWearer(before))
            return refusal(player, " cannot take off the cursed armor to wear ", armor);
        boolean kept = !before.isEmpty() && (carried >= 0 || !isFreeBody(player, before));
        int free = carried >= 0 ? carried : freeSlot(inventory);
        if (kept && free < 0)
            return refusal(player, " has no free slot for the armor worn so far; not wearing ", armor);

        if (carried >= 0)
            inventory.setItem(carried, ItemStack.EMPTY);
        player.setItemSlot(slot, piece);
        if (kept)
            inventory.setItem(free, before);
        inventory.setChanged();
        player.containerMenu.broadcastChanges();
        return Optional.empty();
    }

    /** Whether the worn piece is a body the player may have at any time and has not changed in any way. */
    private static boolean isFreeBody(ServerPlayer player, ItemStack worn)
    {
        return Species.hasEveryArmorBody(player) && worn.getItem() instanceof CustomArmorItem item && item.getConfigType().getBodyState() != null
            && ModUtils.getItemStack(item.getConfigType()).filter(unused -> ItemStack.matches(unused, worn)).isPresent();
    }

    /** A slot for armor that was taken off, which is not to end up in the hand unless there is no other, or -1. */
    private static int freeSlot(Inventory inventory)
    {
        for (int i = 0; i < inventory.items.size(); i++)
        {
            if (i != inventory.selected && inventory.items.get(i).isEmpty())
                return i;
        }
        return inventory.getFreeSlot();
    }

    /** The armor that makes the player what they are, or null when none does. */
    @Nullable
    public static ArmorType worn(Player player)
    {
        BodyState worn = Species.ofArmor(player);
        return worn == null ? null : worn.armor();
    }

    private static boolean isWorn(Player player, ArmorType armor)
    {
        return worn(player) == armor;
    }

    /** The first slot of the inventory, without the worn armor, that holds the armor, or -1. */
    private static int carriedSlot(Player player, ArmorType armor)
    {
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.items.size(); i++)
        {
            if (isPiece(inventory.items.get(i), armor))
                return i;
        }
        return isPiece(player.getOffhandItem(), armor) ? Inventory.SLOT_OFFHAND : -1;
    }

    private static boolean isPiece(ItemStack stack, ArmorType armor)
    {
        return stack.getItem() instanceof CustomArmorItem item && item.getConfigType() == armor;
    }

    private static Optional<Component> refusal(ServerPlayer player, String reason, ArmorType armor)
    {
        return Optional.of(Component.empty().append(player.getDisplayName()).append(reason).append(armor.getNameComponent()));
    }
}
