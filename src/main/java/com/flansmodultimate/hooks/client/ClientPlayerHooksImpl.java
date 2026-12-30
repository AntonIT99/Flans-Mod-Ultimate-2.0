package com.flansmodultimate.hooks.client;

import com.flansmodultimate.client.gui.centre.RecruitmentScreen;
import com.flansmodultimate.common.entity.bot.BotOrder;
import com.flansmodultimate.client.abilities.AbilityClient;
import com.flansmodultimate.client.gui.AbilityBookScreen;
import com.flansmodultimate.client.tutorial.HandbookScreen;
import com.flansmodultimate.common.abilities.AbilityBooks;
import com.flansmodultimate.common.types.AbilityBookType;
import com.flansmodultimate.hooks.IClientPlayerHooks;

import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class ClientPlayerHooksImpl implements IClientPlayerHooks
{
    @Override
    public boolean isLocalPlayer(Entity entity)
    {
        return Minecraft.getInstance().player == entity;
    }

    @Override
    public boolean isLocalPlayerWithinSqr(Entity entity, double distanceSq)
    {
        Player p = Minecraft.getInstance().player;
        return p != null && entity.distanceToSqr(p) <= distanceSq;
    }

    @Override
    public void swingIfLocalPlayer(Player player, InteractionHand hand)
    {
        if (Minecraft.getInstance().player == player)
            player.swing(hand, true);
    }

    @Override
    public void openRecruitment(Player player, ItemStack stack, InteractionHand hand)
    {
        if (Minecraft.getInstance().player == player)
            RecruitmentScreen.open(hand, BotOrder.of(stack).orElse(null));
    }

    @Override
    public void chooseFromAbilityBook(Player player, AbilityBookType book, InteractionHand hand)
    {
        if (Minecraft.getInstance().player == player && !AbilityClient.isRound() && AbilityBooks.teachesSomething(book, AbilityClient.progress()))
            Minecraft.getInstance().setScreen(new AbilityBookScreen(book, hand));
    }

    @Override
    public void openHandbook(Player player)
    {
        if (Minecraft.getInstance().player == player)
            Minecraft.getInstance().setScreen(new HandbookScreen(null));
    }
}
