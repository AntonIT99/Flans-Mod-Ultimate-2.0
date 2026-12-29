package com.flansmodultimate.platform.item;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;

/** Version boundary for enchantments of tools (registry objects or data pack entries). */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ToolEnchantments
{
    public static boolean hasSilkTouch(ItemStack tool)
    {
        return EnchantmentHelper.getItemEnchantmentLevel(Enchantments.SILK_TOUCH, tool) > 0;
    }
}
