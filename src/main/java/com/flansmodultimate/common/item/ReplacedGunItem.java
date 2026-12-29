package com.flansmodultimate.common.item;

import com.flansmodultimate.common.guns.parts.WeaponParts;
import com.flansmodultimate.common.guns.parts.WeaponPreset;
import com.flansmodultimate.common.paintjob.Paintjob;
import com.flansmodultimate.common.types.GunType;
import com.flansmodultimate.common.types.PaintedType;
import com.flansmodultimate.platform.item.ItemStackData;
import com.flansmodultimate.util.ModUtils;
import lombok.Getter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Stands in for a weapon whose definition was merged into another one as a preset or a paintjob, so that worlds keep the weapons they hold.
 * It works like the other weapon with these parts and in this paintjob, is offered nowhere, and turns into the other weapon once a player has it.
 */
public class ReplacedGunItem extends GunItem
{
    private final Paintjob paintjob;
    /** The preset this item has as long as its data does not tell its parts, or null for the default one */
    @Getter
    @Nullable
    private final String presetName;

    public ReplacedGunItem(PaintedType replacement)
    {
        super((GunType) replacement.type());
        paintjob = replacement.paintjob() == null ? configType.getDefaultPaintjob() : replacement.paintjob();
        presetName = replacement.mergedName();
    }

    /** Weapons note the number of their default paintjob in their data, which stands for the look of this one here. */
    @Override
    public Paintjob getPaintjob(CompoundTag data)
    {
        Paintjob own = super.getPaintjob(data);
        return own.isDefault() ? paintjob : own;
    }

    @Override
    public @NotNull String getDescriptionId()
    {
        return ModUtils.getItem(configType).map(Item::getDescriptionId).orElseGet(super::getDescriptionId);
    }

    /** @return the weapon that took this one's place, with the same parts and everything the stack carries */
    public ItemStack convert(ItemStack stack)
    {
        Item replacement = ModUtils.getItem(configType).orElse(this);
        if (replacement == this)
            return stack;
        ItemStack converted = ItemStackData.withItem(stack, replacement);
        WeaponPreset preset = configType.getWeaponParts().findPreset(presetName);
        if (preset != null && !WeaponParts.hasOwn(stack))
            configType.getWeaponParts().applyPreset(converted, preset);
        configType.applyPaintjobToStack(converted, getPaintjob(stack));
        return converted;
    }

    @Override
    public void inventoryTick(@NotNull ItemStack stack, @NotNull Level level, @NotNull Entity entity, int slotId, boolean isSelected)
    {
        if (level.isClientSide || !(entity instanceof Player player))
        {
            super.inventoryTick(stack, level, entity, slotId, isSelected);
            return;
        }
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
        super.inventoryTick(stack, level, entity, slotId, isSelected);
    }
}
