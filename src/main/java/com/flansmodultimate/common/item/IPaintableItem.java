package com.flansmodultimate.common.item;

import com.flansmodultimate.common.paintjob.Paintjob;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.PaintableType;
import com.flansmodultimate.platform.item.ItemStackData;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.List;

public interface IPaintableItem<T extends InfoType> extends IFlanItem<T>
{
    String NBT_PAINTJOB_ID = "paintjob_id";

    PaintableType getPaintableType();

    /** @return the paintjob a stack of this item wears */
    default Paintjob getPaintjob(ItemStack stack)
    {
        return getPaintjob(ItemStackData.view(stack));
    }

    /** @return the paintjob a stack of this item with that custom data wears */
    default Paintjob getPaintjob(CompoundTag data)
    {
        return getPaintableType().getPaintjob(data.getInt(NBT_PAINTJOB_ID));
    }

    @Override
    default void appendContentPackNameAndItemDescription(@NotNull ItemStack stack, @NotNull List<Component> tooltipComponents)
    {
        IFlanItem.super.appendContentPackNameAndItemDescription(stack, tooltipComponents);

        String paintjobName = getPaintjob(stack).getDisplayName();
        if (StringUtils.isNotBlank(paintjobName))
            tooltipComponents.add(Component.literal(paintjobName).withStyle(ChatFormatting.AQUA, ChatFormatting.ITALIC));
    }

    default ItemStack makePaintjobStack(Paintjob paintjob)
    {
        ItemStack stack = new ItemStack(this);
        getPaintableType().applyPaintjobToStack(stack, paintjob);
        return stack;
    }

    default ItemStack makeDefaultPaintjobStack()
    {
        ItemStack stack = new ItemStack(this);
        getPaintableType().applyPaintjobToStack(stack, getPaintableType().getDefaultPaintjob());
        return stack;
    }
}
