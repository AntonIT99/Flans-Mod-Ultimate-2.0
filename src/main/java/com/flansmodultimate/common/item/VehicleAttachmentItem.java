package com.flansmodultimate.common.item;

import com.flansmodultimate.common.item.tooltip.DriveablePhysicsTooltip;
import com.flansmodultimate.common.item.tooltip.TooltipKeys;
import com.flansmodultimate.common.types.VehicleAttachmentType;
import com.flansmodultimate.platform.item.FlanItem;
import lombok.Getter;
import org.jetbrains.annotations.NotNull;

import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** Goes onto a vehicle, with a click on its item in an inventory or on the placed vehicle; see {@link VehicleAttachments}. */
public class VehicleAttachmentItem extends FlanItem implements IFlanItem<VehicleAttachmentType>
{
    @Getter
    protected final VehicleAttachmentType configType;

    public VehicleAttachmentItem(VehicleAttachmentType configType)
    {
        super(new Properties());
        this.configType = configType;
    }

    @Override
    protected void appendTooltip(@NotNull ItemStack stack, @NotNull HolderLookup.Provider registries, @NotNull List<Component> tooltipComponents, @NotNull TooltipFlag isAdvanced)
    {
        appendContentPackNameAndItemDescription(stack, tooltipComponents);
        if (configType.getMassKg() != null)
            tooltipComponents.add(IFlanItem.statLine(Component.translatable(TooltipKeys.PHYSICS_MASS), DriveablePhysicsTooltip.formatMass(configType.getMassKg())));
        tooltipComponents.add(Component.translatable(TooltipKeys.VEHICLE_ATTACHMENT_ATTACHABLE).withStyle(ChatFormatting.GRAY));
    }
}
