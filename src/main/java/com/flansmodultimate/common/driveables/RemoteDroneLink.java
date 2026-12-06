package com.flansmodultimate.common.driveables;

import com.flansmodultimate.common.item.ToolItem;
import com.flansmodultimate.platform.item.ItemStackData;
import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * The Labjac remote drone controller: a {@code RemoteDroneController} tool remembers the {@code RemoteDrone} aircraft it was
 * linked to, and while held in the main hand flies it from afar. The aircraft keeps the session; this class only reads and
 * writes the controller's link and holds the rules both sides share.
 */
public final class RemoteDroneLink
{
    static final String NBT_DRONE = "remote_drone";
    static final String NBT_DRONE_ENTITY = "remote_drone_entity";

    /**
     * The one-shot pilot actions a remote pilot may take: the aircraft's own switches. Leaving the aircraft, its menu, changing
     * seat, repairing and docking all need someone at the aircraft.
     */
    public static final int PERMITTED_ACTIONS = DriveableInput.TOGGLE_GEAR | DriveableInput.TOGGLE_DOOR | DriveableInput.TOGGLE_MODE | DriveableInput.TOGGLE_ENGINE
        | DriveableInput.TOGGLE_AIR_BRAKE | DriveableInput.TOGGLE_AFTERBURNER | DriveableInput.TRIM | DriveableInput.TOGGLE_RADAR | DriveableInput.FLARE | DriveableInput.SWITCH_AMMO;

    private RemoteDroneLink()
    {}

    /** @return the direction a remote drone's camera looks in: straight out of the nose of an aircraft so oriented */
    public static Vec3 viewDirection(float yaw, float pitch, float roll)
    {
        LegacyDriveableCoordinates.ViewAngles view = LegacyDriveableCoordinates.mountedViewAngles(yaw, pitch, roll, 0F, 0F, true);
        return Vec3.directionFromRotation(view.pitch(), view.yaw());
    }

    public static boolean isController(@Nullable ItemStack stack)
    {
        return stack != null && stack.getItem() instanceof ToolItem tool && tool.getConfigType() != null && tool.getConfigType().isRemoteDroneController();
    }

    /** Links the controller to the aircraft, replacing an earlier link. */
    public static void link(ItemStack stack, Entity drone)
    {
        ItemStackData.update(stack, tag ->
        {
            tag.putUUID(NBT_DRONE, drone.getUUID());
            tag.putInt(NBT_DRONE_ENTITY, drone.getId());
        });
    }

    /** Records the aircraft's current entity id, which changes when it is loaded again, so the client finds it. */
    public static void refreshEntityId(ItemStack stack, Entity drone)
    {
        if (ItemStackData.view(stack).getInt(NBT_DRONE_ENTITY) != drone.getId())
            ItemStackData.update(stack, tag -> tag.putInt(NBT_DRONE_ENTITY, drone.getId()));
    }

    /** @return the aircraft the controller is linked to, or null when it is not a linked controller */
    @Nullable
    public static UUID linkedDrone(@Nullable ItemStack stack)
    {
        if (!isController(stack))
            return null;
        CompoundTag tag = ItemStackData.view(stack);
        return tag.hasUUID(NBT_DRONE) ? tag.getUUID(NBT_DRONE) : null;
    }

    /** @return the entity id the aircraft had when last flown or linked, or -1 */
    public static int linkedEntityId(@Nullable ItemStack stack)
    {
        return linkedDrone(stack) == null ? -1 : ItemStackData.view(stack).getInt(NBT_DRONE_ENTITY);
    }

    public static boolean isLinkedTo(@Nullable ItemStack stack, Entity drone)
    {
        return drone.getUUID().equals(linkedDrone(stack));
    }

    /**
     * Whether the aircraft is close enough to its pilot to be flown: inside the square of chunks the server sends the pilot, short
     * of its last ring, so the pilot's client still has the aircraft and the ground under it.
     */
    public static boolean withinRange(int droneChunkX, int droneChunkZ, int pilotChunkX, int pilotChunkZ, int viewDistance)
    {
        return Math.max(Math.abs(droneChunkX - pilotChunkX), Math.abs(droneChunkZ - pilotChunkZ)) < viewDistance;
    }

    /** Why a remote flight could not start, or why it ended. */
    public enum Outcome
    {
        LINKED("linked"),
        STARTED("started"),
        NOT_LINKED("not_linked"),
        NO_SIGNAL("no_signal"),
        NOT_OWNER("not_owner"),
        OCCUPIED("occupied"),
        ENDED("ended"),
        SIGNAL_LOST("signal_lost"),
        LOST("lost");

        private final String key;

        Outcome(String key)
        {
            this.key = key;
        }

        /** @return whether the flight ended with the drone's feed cut off, which its pilot sees as static: the drone was lost or out of range */
        public boolean cutsFeed()
        {
            return this == LOST || this == SIGNAL_LOST;
        }

        /** @return the translation key of the message the pilot gets */
        public String translationKey()
        {
            return "message.flansmodultimate.remote_drone." + key;
        }
    }
}
