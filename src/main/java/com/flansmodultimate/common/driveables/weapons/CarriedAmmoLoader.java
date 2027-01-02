package com.flansmodultimate.common.driveables.weapons;

import com.flansmodultimate.common.driveables.DriveableCargo;
import com.flansmodultimate.common.item.ShootableItem;
import com.flansmodultimate.platform.item.ItemStackData;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Moves rounds a player carries into weapon slots. Of a player only the hotbar and the main inventory count: the driveable's menu
 * does not show the offhand, so a client would not learn about rounds taken from there.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CarriedAmmoLoader
{
    /** How many of the item the player carries. */
    public static int count(Container carrier, Item round)
    {
        return carried(carrier, round).stream().mapToInt(ItemStack::getCount).sum();
    }

    /**
     * Loads the slots in order, each with at most its even share of what is carried, so that several guns all get some.
     * A slot holding the same round is topped up; if its rounds cannot be stacked, it is only exchanged for fuller ones.
     *
     * @return the rounds taken out of the slots, which belong to the player
     */
    public static List<ItemStack> load(Container weapons, List<Integer> slots, Container carrier, Item round)
    {
        List<ItemStack> displaced = new ArrayList<>();
        for (int index = 0; index < slots.size(); index++)
        {
            int share = Mth.positiveCeilDiv(count(carrier, round), slots.size() - index);
            if (share <= 0)
                break;
            ItemStack removed = loadSlot(weapons, slots.get(index), carrier, round, share);
            if (!removed.isEmpty())
                displaced.add(removed);
        }
        weapons.setChanged();
        carrier.setChanged();
        return displaced;
    }

    private static ItemStack loadSlot(Container weapons, int slot, Container carrier, Item round, int share)
    {
        ItemStack loaded = weapons.getItem(slot);
        int limit = Math.min(weapons.getMaxStackSize(), new ItemStack(round).getMaxStackSize());
        boolean sameRound = loaded.is(round);
        if (sameRound)
        {
            ItemStack toppedUp = loaded.copy();
            topUp(toppedUp, carrier, Math.min(limit, loaded.getCount() + share));
            if (toppedUp.getCount() > loaded.getCount())
            {
                weapons.setItem(slot, toppedUp);
                return ItemStack.EMPTY;
            }
        }

        int count = Math.min(limit, share);
        ItemStack fullest = ItemStack.EMPTY;
        for (ItemStack stack : carried(carrier, round))
        {
            if (fullest.isEmpty() || rounds(stack, count) > rounds(fullest, count))
                fullest = stack;
        }
        if (fullest.isEmpty() || sameRound && rounds(loaded, limit) >= rounds(fullest, count))
            return ItemStack.EMPTY;
        ItemStack taken = fullest.split(count);
        topUp(taken, carrier, count);
        ItemStack removed = loaded.copy();
        weapons.setItem(slot, taken);
        return removed;
    }

    private static void topUp(ItemStack stack, Container carrier, int target)
    {
        for (ItemStack source : carried(carrier, stack.getItem()))
        {
            int moved = Math.min(target - stack.getCount(), source.getCount());
            if (moved <= 0 || !ItemStackData.isSameItemSameData(source, stack))
                continue;
            source.shrink(moved);
            stack.grow(moved);
        }
    }

    private static int rounds(ItemStack stack, int count)
    {
        return ShootableItem.getTotalRounds(stack.copyWithCount(Math.min(stack.getCount(), count)));
    }

    private static List<ItemStack> carried(Container carrier, Item round)
    {
        List<ItemStack> stacks = new ArrayList<>();
        int slots = carrier instanceof DriveableCargo ? carrier.getContainerSize() : Math.min(Inventory.INVENTORY_SIZE, carrier.getContainerSize());
        for (int slot = 0; slot < slots; slot++)
        {
            ItemStack stack = carrier.getItem(slot);
            if (!stack.isEmpty() && stack.is(round))
                stacks.add(stack);
        }
        return stacks;
    }
}
