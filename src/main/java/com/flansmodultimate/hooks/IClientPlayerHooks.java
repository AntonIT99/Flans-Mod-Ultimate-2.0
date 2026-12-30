package com.flansmodultimate.hooks;

import com.flansmodultimate.common.types.AbilityBookType;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public interface IClientPlayerHooks
{
    boolean isLocalPlayer(Entity entity);

    boolean isLocalPlayerWithinSqr(Entity entity, double distanceSq);

    void swingIfLocalPlayer(Player player, InteractionHand hand);

    /** Lets the player pick what the recruitment orders in their hand place. */
    void openRecruitment(Player player, ItemStack stack, InteractionHand hand);

    /** Lets the player choose an ability from what they hold in the hand, if it can teach them any. */
    void chooseFromAbilityBook(Player player, AbilityBookType book, InteractionHand hand);

    /** Opens the handbook if this is the local player. */
    void openHandbook(Player player);
}
