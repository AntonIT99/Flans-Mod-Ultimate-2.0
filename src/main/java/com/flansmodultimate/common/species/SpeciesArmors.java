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
import java.util.Locale;
import java.util.Optional;

/** Puts on the armors that are the body of a species, such as those of droids. Server side. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SpeciesArmors
{
    static final Component UNKNOWN = refused("unknown");
    static final Component NO_ROOM = refused("no_room");

    /** Every armor that is the body of a species, by name. */
    public static List<ArmorType> all()
    {
        return InfoType.getInfoTypes().values().stream().filter(ArmorType.class::isInstance).map(ArmorType.class::cast).filter(armor -> armor.getBodyState() != null).distinct()
            .sorted(Comparator.comparing(ArmorType::getShortName)).toList();
    }

    /** Every armor that is a body of the species, by name. */
    public static List<ArmorType> of(SpeciesType species)
    {
        return all().stream().filter(armor -> armor.getBodyState() != null && armor.getBodyState().species() == species).toList();
    }

    /** The armors of the species the player may pick from: every one, or only those they wear or carry. */
    public static List<ArmorType> selectable(ServerPlayer player, SpeciesType species, ArmorAccess access)
    {
        return of(species).stream().filter(armor -> offer(player, armor, access) == EnumArmorOffer.AVAILABLE).toList();
    }

    /** Whether the player can put the armor on. */
    static EnumArmorOffer offer(ServerPlayer player, ArmorType armor, ArmorAccess access)
    {
        if (isWorn(player, armor))
            return EnumArmorOffer.AVAILABLE;
        if (!access.free() && carriedSlot(player, armor) < 0)
            return EnumArmorOffer.ITEM_NEEDED;
        return access.anyEra() || EraRestrictions.check(player, armor).allowed() ? EnumArmorOffer.AVAILABLE : EnumArmorOffer.WRONG_ERA;
    }

    /**
     * Makes the player wear the armor. One they carry changes places with the piece worn so far; a new one is only made for
     * whoever gets armors for free.
     *
     * @return why it cannot be done, or empty when the player wears it
     */
    public static Optional<Component> wear(ServerPlayer player, ArmorType armor, ArmorAccess access)
    {
        if (isWorn(player, armor))
            return Optional.empty();
        EnumArmorOffer offer = offer(player, armor, access);
        if (offer != EnumArmorOffer.AVAILABLE)
            return Optional.of(refused(offer.name().toLowerCase(Locale.ROOT), armor.getNameComponent()));
        BodyState body = armor.getBodyState();
        if (body != null && !SpeciesSize.fits(player, body.body()))
            return Optional.of(NO_ROOM);
        int carried = carriedSlot(player, armor);

        Inventory inventory = player.getInventory();
        ItemStack piece = carried >= 0 ? inventory.getItem(carried) : ModUtils.getItemStack(armor).orElse(ItemStack.EMPTY);
        if (!(piece.getItem() instanceof CustomArmorItem item))
            return Optional.of(refused("not_wearable", armor.getNameComponent()));
        if (carried >= 0 && item.isInactive(piece, player))
            return Optional.of(refused("inactive", armor.getNameComponent()));
        return putOn(player, piece, item.getEquipmentSlot(), carried, access);
    }

    /**
     * Puts the piece in its slot and the one worn there so far in the place it came from, or in a free one. A body that costs the player
     * nothing is not kept when a new one replaces it, or trying out droids would fill the inventory.
     */
    private static Optional<Component> putOn(ServerPlayer player, ItemStack piece, EquipmentSlot slot, int carried, ArmorAccess access)
    {
        Inventory inventory = player.getInventory();
        ItemStack before = player.getItemBySlot(slot);
        if (!before.isEmpty() && !player.isCreative() && EntityPlatform.isBoundToWearer(before))
            return Optional.of(refused("cursed", before.getHoverName()));
        boolean kept = !before.isEmpty() && (carried >= 0 || !isFreeBody(before, access));
        int free = carried >= 0 ? carried : freeSlot(inventory);
        if (kept && free < 0)
            return Optional.of(refused("no_slot", before.getHoverName()));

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
    private static boolean isFreeBody(ItemStack worn, ArmorAccess access)
    {
        return access.free() && worn.getItem() instanceof CustomArmorItem item && item.getConfigType().getBodyState() != null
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

    private static Component refused(String reason, Object... arguments)
    {
        return Component.translatable("message.flansmodultimate.species.refused." + reason, arguments);
    }
}
