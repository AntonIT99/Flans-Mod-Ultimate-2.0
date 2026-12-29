package com.flansmodultimate.common.guns.parts;

import com.flansmodultimate.common.types.AttachmentType;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Exchanges the parts of a weapon with those a player carries. The weapon always changes before anything is handed out, and what does not fit into the
 * inventory drops to the ground, so no part is lost or doubled.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PartBench
{
    /**
     * Fits one item of the stack and returns the part that was there.
     *
     * @param part
     *            loses the item that is fitted
     * @return whether the part fits
     */
    public static boolean exchange(ItemStack weapon, ItemStack part, Inventory inventory)
    {
        WeaponParts parts = WeaponParts.ofWeapon(weapon);
        AttachmentType type = WeaponParts.getPartType(part);
        PartSlot slot = parts == null || type == null ? null : parts.findSlot(type);
        if (slot == null)
            return false;
        ItemStack replaced = parts.remove(weapon, slot);
        parts.fit(weapon, type, part.split(1));
        give(inventory, replaced);
        return true;
    }

    /**
     * Returns every part, also those a weapon without data of its own has by default. Only the empty weapon stays.
     *
     * @return whether there was any part
     */
    public static boolean takeApart(ItemStack weapon, Inventory inventory)
    {
        WeaponParts parts = WeaponParts.ofWeapon(weapon);
        if (parts == null)
            return false;
        List<FittedPart> removed = parts.of(weapon).parts();
        if (removed.isEmpty())
            return false;
        WeaponParts.write(weapon, List.of());
        removed.forEach(part -> give(inventory, part.stack().copy()));
        return true;
    }

    /** The parts of the preset that are neither in the weapon nor carried, in the same paintjob. */
    public static List<FittedPart> findMissing(ItemStack weapon, WeaponPreset preset, Inventory inventory)
    {
        WeaponParts parts = WeaponParts.ofWeapon(weapon);
        return parts == null ? List.of() : parts.getParts(preset).stream().filter(part -> !isFitted(parts, weapon, part) && findCarried(inventory, part) < 0).toList();
    }

    /**
     * Gives the weapon the parts of a preset. Those it has already stay, the others come from the inventory, and what they replace goes back there.
     *
     * @param free
     *            whether the parts cost nothing, as in creative mode; the inventory is left alone then
     * @param permitted
     *            tells whether the player may use a part
     * @return whether the weapon has changed
     */
    public static boolean fitPreset(ItemStack weapon, WeaponPreset preset, Inventory inventory, boolean free, Predicate<AttachmentType> permitted)
    {
        WeaponParts parts = WeaponParts.ofWeapon(weapon);
        if (parts == null || preset.equals(parts.of(weapon).preset()) || !parts.getParts(preset).stream().map(FittedPart::type).allMatch(permitted))
            return false;
        if (free)
        {
            parts.applyPreset(weapon, preset);
            return true;
        }
        if (!findMissing(weapon, preset, inventory).isEmpty())
            return false;

        List<FittedPart> replaced = new ArrayList<>(parts.of(weapon).parts());
        List<FittedPart> fitted = new ArrayList<>();
        for (FittedPart wanted : parts.getParts(preset))
        {
            FittedPart present = parts.of(weapon).getPart(wanted.slot());
            if (present != null && present.looksLike(wanted))
            {
                replaced.remove(present);
                fitted.add(present);
            }
            else
            {
                fitted.add(new FittedPart(wanted.slot(), wanted.type(), wanted.paintjob(), inventory.removeItem(findCarried(inventory, wanted), 1)));
            }
        }
        WeaponParts.write(weapon, fitted);
        replaced.forEach(part -> give(inventory, part.stack().copy()));
        return true;
    }

    private static boolean isFitted(WeaponParts parts, ItemStack weapon, FittedPart part)
    {
        FittedPart present = parts.of(weapon).getPart(part.slot());
        return present != null && present.looksLike(part);
    }

    /** @return the slot of the inventory with this part in this paintjob, or -1; armor and offhand are left alone */
    private static int findCarried(Inventory inventory, FittedPart wanted)
    {
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++)
        {
            ItemStack stack = inventory.getItem(slot);
            if (ItemStack.isSameItem(stack, wanted.stack()) && wanted.type().getPaintjob(stack).getId() == wanted.paintjob().getId())
                return slot;
        }
        return -1;
    }

    private static void give(Inventory inventory, ItemStack part)
    {
        if (!part.isEmpty())
            inventory.placeItemBackInInventory(part);
    }
}
