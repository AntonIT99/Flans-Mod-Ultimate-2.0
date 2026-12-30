package com.flansmodultimate.common.item;

import com.flansmodultimate.hooks.ClientHooks;
import com.flansmodultimate.platform.item.FlanItem;
import org.jetbrains.annotations.NotNull;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Opens the handbook, as its key does. */
public class HandbookItem extends FlanItem
{
    public HandbookItem()
    {
        super(new Properties().stacksTo(1));
    }

    @Override
    public @NotNull InteractionResultHolder<ItemStack> use(@NotNull Level level, @NotNull Player player, @NotNull InteractionHand hand)
    {
        if (level.isClientSide)
            ClientHooks.PLAYER.openHandbook(player);
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }
}
