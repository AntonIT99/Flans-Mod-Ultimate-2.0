package com.flansmodultimate.common.item;

import com.flansmodultimate.common.cartridge.EnumCartridge;
import lombok.Getter;
import org.jetbrains.annotations.NotNull;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** A loose cartridge that magazines are filled with. It cannot be fired by itself. */
@Getter
public final class CartridgeItem extends Item
{
    private static final String NAME = "item.flansmod.cartridge";

    private final EnumCartridge cartridge;

    public CartridgeItem(EnumCartridge cartridge)
    {
        super(new Properties());
        this.cartridge = cartridge;
    }

    @Override
    @NotNull
    public Component getName(@NotNull ItemStack stack)
    {
        return Component.translatable(NAME, cartridge.getDisplayName());
    }
}
