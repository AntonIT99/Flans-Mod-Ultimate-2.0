package com.flansmodultimate.common.item;

import com.flansmodultimate.common.item.tooltip.TooltipKeys;
import com.flansmodultimate.common.types.PartType;
import com.flansmodultimate.platform.item.FlanItem;
import lombok.Getter;
import org.jetbrains.annotations.NotNull;

import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;

import java.util.List;

public class PartItem extends FlanItem implements IFlanItem<PartType>
{
    @Getter
    protected final PartType configType;
    protected final String shortname;

    public PartItem(PartType configType)
    {
        super(createProperties(configType));
        this.configType = configType;
        shortname = configType.getShortName();
    }

    private static Properties createProperties(PartType type)
    {
        if (type.getCategory() == PartType.Category.FUEL && type.getFuel() > 0)
            return new Properties().durability(type.getFuel());
        return new Properties().stacksTo(type.getStackSize());
    }

    @Override
    public void onDestroyed(@NotNull ItemEntity item)
    {
        super.onDestroyed(item);
        if (item.level().isClientSide || configType.getVolatilePower() <= 0F)
            return;
        // The explosion must not reach the item again, or it would go off without end.
        item.discard();
        item.level().explode(item, item.getX(), item.getY(), item.getZ(), configType.getVolatilePower(), Level.ExplosionInteraction.BLOCK);
    }

    @Override
    protected void appendTooltip(@NotNull ItemStack stack, @NotNull HolderLookup.Provider registries, @NotNull List<Component> tooltipComponents, @NotNull TooltipFlag isAdvanced)
    {
        appendContentPackNameAndItemDescription(stack, tooltipComponents);

        if (configType.getHyperdriveFuel() > 0)
            tooltipComponents.add(IFlanItem.statLine(Component.translatable(TooltipKeys.HYPERDRIVE_FUEL_STORED), String.valueOf(configType.getHyperdriveFuel())));
        if (configType.getCategory() == PartType.Category.FUEL && (configType.getFuel() > 0 || configType.getHyperdriveFuel() <= 0))
            tooltipComponents.add(IFlanItem.statLine(Component.translatable(TooltipKeys.FUEL_STORED), (configType.getFuel() - stack.getDamageValue()) + " / " + configType.getFuel()));
    }
}
