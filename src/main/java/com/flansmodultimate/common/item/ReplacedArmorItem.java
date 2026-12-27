package com.flansmodultimate.common.item;

import com.flansmodultimate.common.paintjob.Paintjob;
import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.platform.item.ItemStackData;
import com.flansmodultimate.util.ModUtils;
import org.jetbrains.annotations.NotNull;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Stands in for an armour piece whose definition was merged into another one as a paintjob, so that worlds keep the pieces they
 * hold. It looks and protects like the other piece in that paintjob, is offered nowhere, and turns into the other piece once a
 * player has it.
 */
public class ReplacedArmorItem extends CustomArmorItem
{
    private final Paintjob paintjob;

    public ReplacedArmorItem(ArmorType replacement, Paintjob paintjob)
    {
        super(replacement);
        this.paintjob = paintjob;
    }

    @Override
    public Paintjob getPaintjob(CompoundTag data)
    {
        return data.contains(NBT_PAINTJOB_ID) ? super.getPaintjob(data) : paintjob;
    }

    @Override
    public @NotNull String getDescriptionId()
    {
        return ModUtils.getItem(configType).map(Item::getDescriptionId).orElseGet(super::getDescriptionId);
    }

    /** @return the piece that took this one's place, in its colour and with everything the stack carries */
    public ItemStack convert(ItemStack stack)
    {
        Item replacement = ModUtils.getItem(configType).orElse(this);
        if (replacement == this)
            return stack;
        ItemStack converted = ItemStackData.withItem(stack, replacement);
        configType.applyPaintjobToStack(converted, getPaintjob(stack));
        return converted;
    }

    @Override
    public void inventoryTick(@NotNull ItemStack stack, @NotNull Level level, @NotNull Entity entity, int slotId, boolean isSelected)
    {
        super.inventoryTick(stack, level, entity, slotId, isSelected);
        if (level.isClientSide || !(entity instanceof Player player))
            return;
        // The slot passed in counts within the armour or offhand slots on some loaders.
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++)
        {
            if (inventory.getItem(slot) == stack)
            {
                inventory.setItem(slot, convert(stack));
                return;
            }
        }
    }
}
