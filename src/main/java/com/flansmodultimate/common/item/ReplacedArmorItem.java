package com.flansmodultimate.common.item;

import com.flansmodultimate.common.paintjob.Paintjob;
import com.flansmodultimate.common.types.ArmorAttachmentType;
import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.platform.item.ItemStackData;
import com.flansmodultimate.util.ModUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/**
 * Stands in for an armour piece whose definition was merged into another one as a paintjob, so that worlds keep the pieces they
 * hold. It looks and protects like the other piece in that paintjob and with the attachments its own definition had, is offered
 * nowhere, and turns into the other piece once a player has it.
 */
public class ReplacedArmorItem extends CustomArmorItem
{
    private final Paintjob paintjob;
    private final String oldName;
    /** What it wears besides the default attachments of the other piece. Resolved on first use, when every definition is loaded. */
    @Nullable
    private List<ArmorAttachmentType> ownAttachments;
    @Nullable
    private List<ArmorAttachmentType> defaultAttachments;

    public ReplacedArmorItem(ArmorType replacement, Paintjob paintjob, String oldName)
    {
        super(replacement);
        this.paintjob = paintjob;
        this.oldName = oldName;
    }

    private List<ArmorAttachmentType> getOwnAttachments()
    {
        if (ownAttachments == null)
            ownAttachments = configType.getReplacedAttachments(oldName);
        return ownAttachments;
    }

    /** What this piece wears as long as its data does not tell. */
    List<ArmorAttachmentType> getDefaultAttachments()
    {
        if (defaultAttachments == null)
        {
            List<ArmorAttachmentType> worn = new ArrayList<>(configType.getDefaultAttachments(paintjob));
            configType.getReplacedWithout(oldName).forEach(worn::remove);
            for (ArmorAttachmentType attachment : getOwnAttachments())
            {
                // As ArmorAttachments.equip does: at a full point it takes the place of a default one.
                if (!ArmorAttachments.fits(attachment, configType, paintjob, worn, false))
                    worn.stream().filter(other -> other.getPoint().equals(attachment.getPoint())).findFirst().ifPresent(worn::remove);
                worn.add(attachment);
            }
            defaultAttachments = List.copyOf(worn);
        }
        return defaultAttachments;
    }

    /** Writes what only this item stands for into the data of the stack, before the stack changes or becomes the other piece. */
    private void wearOwnAttachments(ItemStack stack)
    {
        CompoundTag data = ItemStackData.view(stack);
        if (ArmorAttachments.hasOwn(data))
            return;
        // The default attachments, which the change starts from, may belong to the paintjob.
        configType.applyPaintjobToStack(stack, getPaintjob(data));
        ArmorAttachments.equipReplaced(stack, configType, getOwnAttachments(), configType.getReplacedWithout(oldName));
    }

    @Override
    public boolean overrideOtherStackedOnMe(@NotNull ItemStack stack, @NotNull ItemStack other, @NotNull Slot slot, @NotNull ClickAction action, @NotNull Player player, @NotNull SlotAccess access)
    {
        wearOwnAttachments(stack);
        return super.overrideOtherStackedOnMe(stack, other, slot, action, player, access);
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
        wearOwnAttachments(stack);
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
