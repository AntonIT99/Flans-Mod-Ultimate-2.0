package com.wolffsmod.npcs.client;

import com.flansmodultimate.api.equipment.FlansEquipment;
import com.flansmodultimate.api.equipment.WeaponKind;
import com.wolffsmod.npcs.NpcsCommonConfig;
import com.wolffsmod.npcs.sim.NpcVehicleState;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.entity.EntityNPCInterface;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;

/**
 * Keeps a player who aims a gun at an NPC from starting its dialog, trade or role, since aiming is a right-click too.
 * Sneaking talks to the NPC anyway, and vehicle NPCs are still boarded with a gun in hand. The click never reaches the
 * server, so this decides before CNPCPlus-Fix's own item priority, which is left to every other item.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ArmedNpcUse
{
    /** @return whether a use click with this hand only aims or fires a gun and must leave the NPC under the crosshair alone */
    public static boolean leavesAlone(InteractionHand hand)
    {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || player.isShiftKeyDown() || NpcsCommonConfig.talkWhileArmed() || !(minecraft.hitResult instanceof EntityHitResult hit)
            || !(hit.getEntity() instanceof EntityNPCInterface npc))
            return false;
        // Cancelling the main hand's click also stops the off hand's, whose grenade is thrown or bow drawn by it.
        ItemStack offHand = player.getOffhandItem();
        if (isHeldToUse(offHand))
            return false;
        ItemStack used = player.getItemInHand(hand);
        boolean armed = isFired(used) || used.isEmpty() && isFired(offHand);
        return armed && NpcVehicleState.of(npc).crewSeats(npc).isEmpty();
    }

    private static boolean isFired(ItemStack stack)
    {
        return FlansEquipment.getWeaponKind(stack).filter(kind -> kind.ranged() && !kind.throwable() && !kind.shield()).isPresent() && !FlansEquipment.isDeployable(stack) && FlansEquipment.getDrawTime(stack) == 0;
    }

    private static boolean isHeldToUse(ItemStack stack)
    {
        return FlansEquipment.getDrawTime(stack) > 0 || FlansEquipment.getWeaponKind(stack).filter(WeaponKind::throwable).isPresent();
    }
}
