package com.flansmodultimate.hooks.server;

import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.entity.AAGun;
import com.flansmodultimate.common.entity.DeployedGun;
import com.flansmodultimate.common.guns.EnumMeleeDirection;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.hooks.IClientGunHooks;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;

public class ClientGunHooksNoop implements IClientGunHooks
{
    @Override
    public void secondaryModeSwitch(Player player, InteractionHand hand, int ticks)
    {
        /* Client animation only. */
    }

    @Override
    public void meleeGunItem(GunItem gunItem, Player player, InteractionHand hand, EnumMeleeDirection direction)
    {
        /* no-op */
    }

    @Override
    public void animateLocalShot(Player player, InteractionHand hand)
    {
        /* no-op */
    }

    @Override
    public void animateRemoteShot(LivingEntity shooter, InteractionHand hand)
    {
        /* no-op */
    }

    @Override
    public void animateRemoteReload(LivingEntity holder, InteractionHand hand, float reloadTicks)
    {
        /* no-op */
    }

    @Override
    public void animateMeleeBlock(LivingEntity holder, InteractionHand hand, int ticks)
    {
        /* Client animation only. */
    }

    @Override
    public void animateRemoteMelee(LivingEntity holder, InteractionHand hand)
    {
        /* no-op */
    }

    @Override
    public void reloadGunItem(GunItem gunItem, Player player, InteractionHand hand, float reloadTime, int reloadCount, boolean hasMultipleAmmo, boolean tactical, int loopRounds)
    {
        /* no-op */
    }

    @Override
    public void cancelReloadGunItem(Player player, InteractionHand hand)
    {
        /* no-op */
    }

    @Override
    public void tickGunItem(GunItem gunItem, Level level, Player player, PlayerData data, ItemStack gunStack, InteractionHand hand, boolean dualWield)
    {
        /* no-op */
    }

    @Override
    public void accelerateMinigun(Player player, InteractionHand hand, float rotationSpeed)
    {
        /* no-op */
    }

    @Override
    public void tickDeployedGun(DeployedGun deployedGun)
    {
        /* no-op */
    }

    @Override
    public void tickAAGun(AAGun aaGun)
    {
        /* no-op */
    }

    @Override
    @Nullable
    public HitResult getClientHitResult()
    {
        return null;
    }

    @Override
    public void flyingDroneMunition(@Nullable Entity owner)
    {
        // No drone keys on a server.
    }
}
