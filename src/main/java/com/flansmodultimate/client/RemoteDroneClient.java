package com.flansmodultimate.client;

import com.flansmodultimate.common.driveables.RemoteDroneLink;
import com.flansmodultimate.common.entity.Plane;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * The local player's side of a Labjac remote drone flight. The server decides who flies which drone; while it says the local player
 * flies the drone their main-hand controller is linked to, the view moves into the drone and the driveable controls steer it, as if
 * the player sat in its empty driver seat.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class RemoteDroneClient
{
    @Nullable
    private static Plane activeDrone;

    /** @return the drone the player flies from afar, or null; only ever the local player's */
    @Nullable
    public static Plane activeDrone(@Nullable Player player)
    {
        Plane drone = activeDrone;
        return drone != null && player != null && !player.isPassenger() && drone.isAlive() && drone.isRemotelyPilotedBy(player) ? drone : null;
    }

    public static boolean isActiveDrone(@Nullable Entity entity)
    {
        return entity != null && entity == activeDrone(Minecraft.getInstance().player);
    }

    /** Once per client tick, before the driveable controls are read. */
    public static void tick(Minecraft mc)
    {
        LocalPlayer player = mc.player;
        Plane drone = player == null || mc.level == null ? null : findFlownDrone(player, mc.level);
        if (drone != activeDrone)
        {
            Plane previous = activeDrone;
            activeDrone = drone;
            if (player != null && (mc.getCameraEntity() == null || mc.getCameraEntity() == previous))
                mc.setCameraEntity(player);
        }
        if (drone != null && mc.getCameraEntity() != drone)
            mc.setCameraEntity(drone);
    }

    @Nullable
    private static Plane findFlownDrone(LocalPlayer player, ClientLevel level)
    {
        ItemStack held = player.getMainHandItem();
        int id = RemoteDroneLink.linkedEntityId(held);
        if (id < 0 || player.isPassenger())
            return null;
        return level.getEntity(id) instanceof Plane plane && plane.isAlive() && RemoteDroneLink.isLinkedTo(held, plane) && plane.isRemotelyPilotedBy(player) ? plane : null;
    }
}
