package com.wolffsmod.npcs.services;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.*;

import java.util.Optional;

/** Prices in ordinary items, taken from the player's inventory. Creative players pay nothing. Server thread. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ServicePayment
{
    /** @return the item with this id, or empty for none that is installed */
    public static Optional<Item> item(String id)
    {
        ResourceLocation key = id.isBlank() ? null : ResourceLocation.tryParse(id.trim());
        return key == null ? Optional.empty() : BuiltInRegistries.ITEM.getOptional(key).filter(item -> item != Items.AIR);
    }

    /** @return the price as menus show it */
    public static Component text(String id, int count)
    {
        if (count <= 0 || id.isBlank())
            return Component.translatable("wolffsmodnpcs.service.price.free");
        MutableComponent name = item(id).<MutableComponent>map(item -> new ItemStack(item).getHoverName().copy()).orElseGet(() -> Component.literal(id));
        return Component.translatable("wolffsmodnpcs.service.price", count, name);
    }

    static boolean affordable(ServerPlayer player, String id, int count)
    {
        if (count <= 0 || id.isBlank() || player.getAbilities().instabuild)
            return true;
        Item item = item(id).orElse(null);
        return item != null && carried(player.getInventory(), item) >= count;
    }

    private static int carried(Inventory inventory, Item item)
    {
        int found = 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++)
        {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(item))
                found += stack.getCount();
        }
        return found;
    }

    /** Takes the price. @return whether it was paid in full; nothing is taken otherwise */
    static boolean take(ServerPlayer player, String id, int count)
    {
        if (!affordable(player, id, count))
            return false;
        Item item = item(id).orElse(null);
        if (count <= 0 || item == null || player.getAbilities().instabuild)
            return true;
        int left = count;
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize() && left > 0; slot++)
        {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.is(item))
                continue;
            int taken = Math.min(left, stack.getCount());
            stack.shrink(taken);
            left -= taken;
        }
        inventory.setChanged();
        player.containerMenu.broadcastChanges();
        return true;
    }

    /** Gives items to the player, dropping at their feet what does not fit. */
    static void give(ServerPlayer player, String id, int count)
    {
        Item item = item(id).orElse(null);
        if (item == null)
            return;
        int left = count;
        while (left > 0)
        {
            ItemStack stack = new ItemStack(item);
            stack.setCount(Math.min(left, stack.getMaxStackSize()));
            left -= stack.getCount();
            give(player, stack);
        }
    }

    static void give(ServerPlayer player, ItemStack stack)
    {
        if (!player.getInventory().add(stack) || !stack.isEmpty())
            player.drop(stack, false);
        player.containerMenu.broadcastChanges();
    }
}
