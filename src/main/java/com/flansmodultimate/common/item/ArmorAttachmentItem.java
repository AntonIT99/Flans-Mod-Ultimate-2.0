package com.flansmodultimate.common.item;

import com.flansmodultimate.common.item.tooltip.TooltipKeys;
import com.flansmodultimate.common.types.ArmorAttachmentType;
import com.flansmodultimate.platform.item.FlanItem;
import lombok.Getter;
import org.jetbrains.annotations.NotNull;

import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** Goes onto an armour piece with a click in an inventory; see {@link ArmorAttachments}. */
public class ArmorAttachmentItem extends FlanItem implements IFlanItem<ArmorAttachmentType>
{
    @Getter
    protected final ArmorAttachmentType configType;

    public ArmorAttachmentItem(ArmorAttachmentType configType)
    {
        super(new Properties());
        this.configType = configType;
    }

    @Override
    protected void appendTooltip(@NotNull ItemStack stack, @NotNull HolderLookup.Provider registries, @NotNull List<Component> tooltipComponents, @NotNull TooltipFlag isAdvanced)
    {
        appendContentPackNameAndItemDescription(stack, tooltipComponents);
        tooltipComponents.add(Component.translatable(TooltipKeys.ARMOR_ATTACHMENT_ATTACHABLE).withStyle(ChatFormatting.GRAY));
    }
}
