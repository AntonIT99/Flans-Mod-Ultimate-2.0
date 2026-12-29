package com.flansmodultimate.network.server.gun;

import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.guns.GunHandlingTiming;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.types.AttachmentType;
import com.flansmodultimate.network.IServerPacket;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.effects.PacketPlaySound;
import com.flansmodultimate.network.client.gun.PacketGunSecondaryModeClient;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

@NoArgsConstructor
public class PacketGunSecondaryMode implements IServerPacket
{
    private InteractionHand hand;

    public PacketGunSecondaryMode(InteractionHand hand)
    {
        this.hand = hand;
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeEnum(hand);
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        hand = data.readEnum(InteractionHand.class);
    }

    @Override
    public void handleServerSide(@NotNull ServerPlayer player, @NotNull ServerLevel level)
    {
        ItemStack stack = player.getItemInHand(hand);
        if (stack.isEmpty() || !(stack.getItem() instanceof GunItem gunItem))
            return;

        PlayerData data = PlayerData.getInstance(player);
        if (!player.isAlive() || player.isSpectator() || data.getShootTime(hand) > 0F || data.isReloading(hand) || data.getPendingReload().isPresent()
            || !gunItem.getConfigType().canToggleSecondaryFire(stack))
            return;

        boolean secondary = !gunItem.getConfigType().getSecondaryFire(stack);
        AttachmentType grip = gunItem.getConfigType().getGrip(stack);
        // Asked and unloaded while the secondary mode is still on, because the gun reads the rounds of its current mode
        boolean instant = !secondary && grip != null && !grip.isUnSwitchAnimationOnEmpty() && !gunItem.hasLiveRounds(stack, level.registryAccess());
        if (!secondary && grip != null && grip.isRefundAmmoOnSwitch())
            refundRounds(player, gunItem, stack, level);
        gunItem.getConfigType().setSecondaryFire(stack, secondary);
        int switchTicks = instant ? 0 : GunHandlingTiming.switchTicks(secondary ? gunItem.getConfigType().getSecondarySwitchTime() : gunItem.getConfigType().getSecondaryUnSwitchTime());
        data.beginSecondaryModeSwitch(hand, switchTicks);
        player.getInventory().setChanged();
        player.containerMenu.broadcastChanges();
        PacketHandler.sendTo(new PacketGunSecondaryModeClient(hand, secondary, switchTicks), player);

        String sound = gunItem.getConfigType().getSecondaryFireToggleSound(stack);
        if (!instant && StringUtils.isNotBlank(sound))
            PacketPlaySound.sendSoundPacket(player, gunItem.getConfigType().getReloadSoundRange(), sound, true);
    }

    /** A creative player's rounds were never taken from the inventory, so none are put back. */
    private static void refundRounds(ServerPlayer player, GunItem gunItem, ItemStack stack, ServerLevel level)
    {
        for (ItemStack rounds : gunItem.unloadLiveRounds(stack, level.registryAccess()))
        {
            if (!player.getAbilities().instabuild)
                player.getInventory().placeItemBackInInventory(rounds);
        }
    }
}
