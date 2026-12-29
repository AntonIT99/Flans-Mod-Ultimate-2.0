package com.flansmodultimate.common.guns.parts;

import com.flansmodultimate.common.paintjob.Paintjob;
import com.flansmodultimate.common.types.AttachmentType;

import net.minecraft.world.item.ItemStack;

/**
 * A part in its slot.
 *
 * @param stack
 *            the whole item, for reading only since every weapon with the same parts shares it
 */
public record FittedPart(PartSlot slot, AttachmentType type, Paintjob paintjob, ItemStack stack)
{
    /** Whether both are the same part in the same paintjob and slot, whatever else their items carry. */
    boolean looksLike(FittedPart other)
    {
        return slot.equals(other.slot) && type == other.type && paintjob.getId() == other.paintjob.getId();
    }
}
