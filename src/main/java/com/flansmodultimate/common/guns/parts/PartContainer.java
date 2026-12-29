package com.flansmodultimate.common.guns.parts;

import com.flansmodultimate.common.types.AttachmentType;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.function.Supplier;

/**
 * Shows the parts of a weapon as items in slots. It keeps nothing itself but reads and writes the data of the weapon, so a part is never in two places
 * and leaves together with the weapon.
 */
@RequiredArgsConstructor
public final class PartContainer implements Container
{
    /** The part slots of a weapon that can be shown. */
    public static final int SIZE = 6;

    private final Supplier<ItemStack> weapon;
    /** Called after a part was put in, exchanged or taken out */
    private final Runnable changed;

    /** @return the part slot shown at this index, or null if the weapon has fewer or there is none */
    @Nullable
    public PartSlot getPartSlot(int index)
    {
        WeaponParts parts = WeaponParts.ofWeapon(weapon.get());
        return parts != null && index < parts.getSlots().size() ? parts.getSlots().get(index) : null;
    }

    @Override
    public int getContainerSize()
    {
        return SIZE;
    }

    @Override
    public int getMaxStackSize()
    {
        return 1;
    }

    @Override
    public boolean isEmpty()
    {
        for (int i = 0; i < SIZE; i++)
            if (!getItem(i).isEmpty())
                return false;
        return true;
    }

    /** A copy, since every weapon with the same parts shares the original. */
    @Override
    @NotNull
    public ItemStack getItem(int index)
    {
        PartSlot slot = getPartSlot(index);
        WeaponParts parts = WeaponParts.ofWeapon(weapon.get());
        FittedPart part = slot == null || parts == null ? null : parts.of(weapon.get()).getPart(slot);
        return part == null ? ItemStack.EMPTY : part.stack().copy();
    }

    @Override
    public boolean canPlaceItem(int index, @NotNull ItemStack stack)
    {
        PartSlot slot = getPartSlot(index);
        AttachmentType type = WeaponParts.getPartType(stack);
        return slot != null && type != null && slot.name().equals(type.getPartSlot());
    }

    @Override
    @NotNull
    public ItemStack removeItem(int index, int amount)
    {
        return amount > 0 ? removeItemNoUpdate(index) : ItemStack.EMPTY;
    }

    @Override
    @NotNull
    public ItemStack removeItemNoUpdate(int index)
    {
        PartSlot slot = getPartSlot(index);
        WeaponParts parts = WeaponParts.ofWeapon(weapon.get());
        ItemStack removed = slot == null || parts == null ? ItemStack.EMPTY : parts.remove(weapon.get(), slot);
        if (!removed.isEmpty())
            changed.run();
        return removed;
    }

    /** Writes only real changes, so a weapon with the parts of its default preset stays without data of its own when the client gets the slots. */
    @Override
    public void setItem(int index, @NotNull ItemStack stack)
    {
        WeaponParts parts = WeaponParts.ofWeapon(weapon.get());
        if (parts == null || ItemStack.matches(getItem(index), stack))
            return;
        if (stack.isEmpty())
        {
            removeItemNoUpdate(index);
        }
        else if (canPlaceItem(index, stack))
        {
            AttachmentType type = WeaponParts.getPartType(stack);
            if (type != null && parts.fit(weapon.get(), type, stack))
                changed.run();
        }
    }

    @Override
    public void setChanged()
    {
        // The weapon holds the data and is compared with every update of the menu.
    }

    @Override
    public boolean stillValid(@NotNull Player player)
    {
        return true;
    }

    @Override
    public void clearContent()
    {
        for (int i = 0; i < SIZE; i++)
            removeItemNoUpdate(i);
    }
}
