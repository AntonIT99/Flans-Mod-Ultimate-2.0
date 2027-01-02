package com.flansmodultimate.common.driveables;

import org.jetbrains.annotations.NotNull;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** The cargo slots of a driveable alone, without its weapons and its fuel slot. */
public record DriveableCargo(DriveableData data) implements Container
{
    private boolean holds(int slot)
    {
        return slot >= 0 && slot < getContainerSize();
    }

    @Override
    public int getContainerSize()
    {
        return data.getNumCargoSlots();
    }

    @Override
    public boolean isEmpty()
    {
        for (int slot = 0; slot < getContainerSize(); slot++)
        {
            if (!getItem(slot).isEmpty())
                return false;
        }
        return true;
    }

    @Override
    @NotNull
    public ItemStack getItem(int slot)
    {
        return data.getCargo(slot);
    }

    @Override
    @NotNull
    public ItemStack removeItem(int slot, int amount)
    {
        return holds(slot) ? data.removeItem(data.getCargoInventoryStart() + slot, amount) : ItemStack.EMPTY;
    }

    @Override
    @NotNull
    public ItemStack removeItemNoUpdate(int slot)
    {
        return holds(slot) ? data.removeItemNoUpdate(data.getCargoInventoryStart() + slot) : ItemStack.EMPTY;
    }

    @Override
    public void setItem(int slot, @NotNull ItemStack stack)
    {
        data.setCargo(slot, stack);
    }

    @Override
    public int getMaxStackSize()
    {
        return data.getMaxStackSize();
    }

    @Override
    public void setChanged()
    {
        data.setChanged();
    }

    @Override
    public boolean stillValid(@NotNull Player player)
    {
        return data.stillValid(player);
    }

    @Override
    public void clearContent()
    {
        for (int slot = 0; slot < getContainerSize(); slot++)
            setItem(slot, ItemStack.EMPTY);
    }
}
