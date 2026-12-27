package com.flansmodultimate.common.cartridge;

import com.flansmodultimate.FlansModItems;
import com.flansmodultimate.common.eras.EraEnforcement;
import com.flansmodultimate.common.item.CartridgeItem;
import com.flansmodultimate.common.item.ShootableItem;
import com.flansmodultimate.common.types.BulletType;
import com.flansmodultimate.platform.item.ItemStackData;
import com.flansmodultimate.util.InventoryHelper;
import com.flansmodultimate.util.ModUtils;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

/**
 * The work done at the ammo bench. Cartridges are paid from the player's inventory first, then from the bench's own slot.
 * The amounts are also asked by the screen; the changes are only made on the server.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CartridgeBench
{
    public static ItemStack stackOf(EnumCartridge cartridge)
    {
        return new ItemStack(FlansModItems.cartridges.get(cartridge).get());
    }

    /** @return the materials of one batch of any cartridge */
    public static List<ItemStack> materials()
    {
        return List.of(new ItemStack(Items.COPPER_INGOT), new ItemStack(Items.IRON_NUGGET), new ItemStack(Items.GUNPOWDER));
    }

    public static int available(Player player, ItemStack work, EnumCartridge cartridge)
    {
        int inSlot = work.getItem() instanceof CartridgeItem item && item.getCartridge() == cartridge ? work.getCount() : 0;
        return inSlot + count(player.getInventory(), stackOf(cartridge));
    }

    /** Makes full items of this ammunition: one, or with {@code all} as many as the cartridges allow up to a stack. */
    public static boolean load(Player player, ItemStack work, BulletType type, boolean all)
    {
        EnumCartridge cartridge = type.getCartridge();
        ItemStack result = ModUtils.getItemStack(type).orElse(ItemStack.EMPTY);
        if (cartridge == null || result.isEmpty() || EraEnforcement.refuses(player, type))
            return false;
        int each = CartridgeConversion.cartridgesPerItem(type);
        int amount = all ? result.getMaxStackSize() : 1;
        if (!player.getAbilities().instabuild)
        {
            amount = Math.min(amount, available(player, work, cartridge) / each);
            if (amount <= 0)
                return false;
            take(player.getInventory(), work, stackOf(cartridge), amount * each);
        }
        result.setCount(amount);
        give(player, result);
        return true;
    }

    /** @return what unloading the stack in the bench's slot would take out of it now */
    public static CartridgeConversion.Unloading unloading(Player player, ItemStack work, boolean all)
    {
        BulletType type = CartridgeConversion.convertibleType(work);
        if (type == null || type.getCartridge() == null)
            return new CartridgeConversion.Unloading(0, 0);
        return CartridgeConversion.planUnloading(work.getCount(), CartridgeConversion.roundsEach(work, type), room(player.getInventory(), stackOf(type.getCartridge())), all);
    }

    /** Turns the magazine, or with {@code all} the whole stack, into cartridges as far as the inventory has room. */
    public static boolean unload(Player player, ItemStack work, boolean all)
    {
        CartridgeConversion.Unloading plan = unloading(player, work, all);
        BulletType type = CartridgeConversion.convertibleType(work);
        if (type == null || type.getCartridge() == null)
            return false;
        int each = CartridgeConversion.roundsEach(work, type);
        int cartridges = plan.cartridges(each);
        if (cartridges <= 0)
            return false;

        ItemStack result = stackOf(type.getCartridge());
        work.shrink(plan.emptied());
        if (plan.partialRounds() > 0)
            ShootableItem.setRoundsRemaining(work, each - plan.partialRounds());
        result.setCount(cartridges);
        give(player, result);
        return true;
    }

    /** @return the rounds that could be added to each magazine in the bench's slot now */
    public static int filling(Player player, ItemStack work)
    {
        BulletType type = CartridgeConversion.convertibleType(work);
        if (type == null || type.getCartridge() == null)
            return 0;
        int cartridges = player.getAbilities().instabuild ? Integer.MAX_VALUE : available(player, work, type.getCartridge());
        return CartridgeConversion.planFilling(work.getCount(), CartridgeConversion.roundsEach(work, type), CartridgeConversion.cartridgesPerItem(type), cartridges);
    }

    /** Tops up the magazines in the bench's slot. */
    public static boolean fill(Player player, ItemStack work)
    {
        int added = filling(player, work);
        BulletType type = CartridgeConversion.convertibleType(work);
        if (added <= 0 || type == null || type.getCartridge() == null || EraEnforcement.refuses(player, type))
            return false;
        if (!player.getAbilities().instabuild)
            take(player.getInventory(), ItemStack.EMPTY, stackOf(type.getCartridge()), added * work.getCount());
        ShootableItem.setRoundsRemaining(work, CartridgeConversion.roundsEach(work, type) + added);
        return true;
    }

    /** Makes one batch of cartridges, or with {@code all} as many batches as the materials allow up to a stack. */
    public static boolean craft(Player player, EnumCartridge cartridge, boolean all)
    {
        ItemStack result = stackOf(cartridge);
        int batches = all ? result.getMaxStackSize() / cartridge.getBatchSize() : 1;
        int made = 0;
        while (made < batches && InventoryHelper.tryConsumeAll(player.getInventory(), materials(), player.getAbilities().instabuild))
            made++;
        if (made == 0)
            return false;
        result.setCount(made * cartridge.getBatchSize());
        give(player, result);
        return true;
    }

    static int count(Inventory inventory, ItemStack wanted)
    {
        int count = 0;
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++)
            if (ItemStack.isSameItem(inventory.getItem(slot), wanted))
                count += inventory.getItem(slot).getCount();
        return count;
    }

    /** Takes items that were counted before, from the inventory first. */
    static void take(Inventory inventory, ItemStack work, ItemStack wanted, int amount)
    {
        int remaining = amount;
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE && remaining > 0; slot++)
        {
            ItemStack stack = inventory.getItem(slot);
            if (!ItemStack.isSameItem(stack, wanted))
                continue;
            int taken = Math.min(remaining, stack.getCount());
            inventory.removeItem(slot, taken);
            remaining -= taken;
        }
        if (remaining > 0 && ItemStack.isSameItem(work, wanted))
            work.shrink(remaining);
    }

    /** @return how many more of this item the main inventory can hold */
    static int room(Inventory inventory, ItemStack item)
    {
        int room = 0;
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++)
        {
            ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty())
                room += item.getMaxStackSize();
            else if (ItemStackData.isSameItemSameData(stack, item))
                room += Math.max(0, stack.getMaxStackSize() - stack.getCount());
        }
        return room;
    }

    /** Merges the items into the main inventory and leaves what does not fit in the given stack. */
    static void insert(Inventory inventory, ItemStack items)
    {
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE && !items.isEmpty(); slot++)
        {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty() && ItemStackData.isSameItemSameData(stack, items))
            {
                int moved = Math.min(items.getCount(), Math.max(0, stack.getMaxStackSize() - stack.getCount()));
                stack.grow(moved);
                items.shrink(moved);
            }
        }
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE && !items.isEmpty(); slot++)
            if (inventory.getItem(slot).isEmpty())
                inventory.setItem(slot, items.split(items.getMaxStackSize()));
        inventory.setChanged();
    }

    private static void give(Player player, ItemStack items)
    {
        insert(player.getInventory(), items);
        while (!items.isEmpty())
            player.drop(items.split(items.getMaxStackSize()), false);
    }
}
