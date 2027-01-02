package com.flansmodultimate.common.driveables.weapons;

import com.flansmodultimate.common.item.ShootableItem;
import com.flansmodultimate.platform.item.ItemStackData;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/** Moves rounds from the cargo of a supply vehicle into the weapons of another, a slot at a time. Rounds of another kind stay loaded. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CargoAmmoLoader
{
    /**
     * Fills up a slot that is loaded already, or else an empty one with the round the weapons have the fewest slots of, so that
     * several kinds of round in the cargo end up as a mix.
     *
     * @param slotsFor
     *            the weapon slots that take a round, none for an item that is no ammunition
     * @return whether any round was moved
     */
    public static boolean loadSlot(Container weapons, Container cargo, Function<Item, List<Integer>> slotsFor)
    {
        Set<Item> kinds = kinds(cargo);
        for (Item round : kinds)
        {
            for (int slot : slotsFor.apply(round))
            {
                if (weapons.getItem(slot).is(round) && canFillUp(weapons, slot, cargo) && move(weapons, slot, cargo, round))
                    return true;
            }
        }
        return fillEmptySlot(weapons, cargo, kinds, slotsFor);
    }

    private static boolean fillEmptySlot(Container weapons, Container cargo, Set<Item> kinds, Function<Item, List<Integer>> slotsFor)
    {
        Item scarcest = null;
        int emptySlot = -1;
        long fewest = Long.MAX_VALUE;
        for (Item round : kinds)
        {
            List<Integer> slots = slotsFor.apply(round);
            int empty = slots.stream().filter(slot -> weapons.getItem(slot).isEmpty()).findFirst().orElse(-1);
            long loaded = slots.stream().filter(slot -> weapons.getItem(slot).is(round)).count();
            if (empty >= 0 && loaded < fewest)
            {
                scarcest = round;
                emptySlot = empty;
                fewest = loaded;
            }
        }
        return scarcest != null && move(weapons, emptySlot, cargo, scarcest);
    }

    private static Set<Item> kinds(Container cargo)
    {
        Set<Item> kinds = new LinkedHashSet<>();
        for (int slot = 0; slot < cargo.getContainerSize(); slot++)
        {
            if (!cargo.getItem(slot).isEmpty())
                kinds.add(cargo.getItem(slot).getItem());
        }
        return kinds;
    }

    /** More of the same go on top. A magazine or belt is only exchanged once half of it is gone, which takes room for the old one. */
    private static boolean canFillUp(Container weapons, int slot, Container cargo)
    {
        ItemStack loaded = weapons.getItem(slot);
        boolean stackable = loaded.getCount() < Math.min(weapons.getMaxStackSize(), loaded.getMaxStackSize());
        boolean worn = ShootableItem.getRoundsRemaining(loaded) * 2 < ShootableItem.getMaxRounds(loaded);
        boolean room = false;
        for (int index = 0; index < cargo.getContainerSize(); index++)
        {
            ItemStack stack = cargo.getItem(index);
            if (stackable && !stack.isEmpty() && ItemStackData.isSameItemSameData(stack, loaded))
                return true;
            room |= stack.isEmpty();
        }
        return worn && room;
    }

    private static boolean move(Container weapons, int slot, Container cargo, Item round)
    {
        int before = CarriedAmmoLoader.count(cargo, round);
        Deque<ItemStack> displaced = new ArrayDeque<>(CarriedAmmoLoader.load(weapons, List.of(slot), cargo, round));
        boolean moved = !displaced.isEmpty() || CarriedAmmoLoader.count(cargo, round) < before;
        for (int index = 0; index < cargo.getContainerSize() && !displaced.isEmpty(); index++)
        {
            if (cargo.getItem(index).isEmpty())
                cargo.setItem(index, displaced.removeFirst());
        }
        return moved;
    }
}
