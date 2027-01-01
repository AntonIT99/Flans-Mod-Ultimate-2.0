package com.flansmodultimate.common.teams;

import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.driveables.DriveableData;
import com.flansmodultimate.common.driveables.LegacyDriveableCoordinates;
import com.flansmodultimate.common.driveables.autopilot.LandingSearch.Spot;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.ParkingSearch;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.common.item.DriveableItem;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.common.types.PlaneType;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.util.ModUtils;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;

/**
 * The vehicles and aircraft that player classes arrive in, fuelled and armed. One belongs to its class rather than to the
 * world: it leaves with its round, when its owner respawns, or once nobody has used it and its owner has been gone for a while.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ClassMounts
{
    /** Ticks a mount waits without anybody in it and without its owner before it leaves. */
    static final int FORSAKEN_TICKS = 60 * 20;
    /** How close the owner has to be for the mount to stay, in blocks. */
    static final double OWNER_REACH = 96D;

    static final String NBT_CLASS_MOUNT = "flansmodultimate_class_mount";
    static final String NBT_OWNER = "owner";
    static final String NBT_BOARDING = "boarding";
    private static final String NBT_FORSAKEN = "forsaken";
    /** Ticks in which the owner is put into the mount. Its seats appear only after the mount itself. */
    private static final int BOARDING_TICKS = 40;
    private static final int SEARCH_RADIUS = 20;

    public static boolean isClassMount(@Nullable Entity entity)
    {
        return entity instanceof Driveable && entity.getPersistentData().contains(NBT_CLASS_MOUNT, Tag.TAG_COMPOUND);
    }

    /**
     * Sets down a new mount in place of the one the player had, which puts them at its controls as soon as it has seats. One without room for it, or whose
     * side already has all the vehicles of that kind it may have, stays on foot and is told so.
     *
     * @return whether the player got a new mount
     */
    public static boolean give(ServerPlayer player, DriveableType type)
    {
        remove(player);
        Driveable mount = place(player, type);
        if (mount == null)
        {
            player.sendSystemMessage(Component.translatable("message.flansmodultimate.teams.no_room_for_mount", ModUtils.getItemStack(type).orElse(ItemStack.EMPTY).getHoverName()));
            return false;
        }
        PlayerData.getInstance(player).setClassMount(mount.getUUID());
        return true;
    }

    @Nullable
    private static Driveable place(ServerPlayer player, DriveableType type)
    {
        ServerLevel level = player.serverLevel();
        ItemStack stack = ModUtils.getItemStack(type).orElse(ItemStack.EMPTY);
        if (!(stack.getItem() instanceof DriveableItem<?, ?> item))
            return null;
        Spot spot = ParkingSearch.find(level, type, player, SEARCH_RADIUS).orElse(null);
        if (spot == null)
            return null;
        DriveableData supplies = DriveableData.fromStack(type, stack, level.registryAccess());
        TeamsVehicleSupplies.provision(type, supplies, true, ModCommonConfig.TEAMS_SPAWN_VEHICLE_AMMO.get());
        supplies.copyToStack(stack);
        float yaw = LegacyDriveableCoordinates.driveableYawFromRenderedForward(spot.heading(), type instanceof PlaneType);
        return item.spawnDriveable(level, spot.x(), spot.y(), spot.z(), yaw, player, stack, TeamsCombatants.getPlayingTeam(TeamsManager.getInstance(), player), mount -> mark(mount, player));
    }

    private static void mark(Driveable mount, Player owner)
    {
        CompoundTag tag = new CompoundTag();
        tag.putUUID(NBT_OWNER, owner.getUUID());
        tag.putInt(NBT_BOARDING, BOARDING_TICKS);
        mount.getPersistentData().put(NBT_CLASS_MOUNT, tag);
        TeamsManager.getInstance().stampRoundDevice(mount);
    }

    /** Takes away the mount the player was given, unless it is a wreck or somebody else uses it. */
    public static void remove(ServerPlayer player)
    {
        PlayerData data = PlayerData.getInstance(player);
        UUID id = data.getClassMount();
        data.setClassMount(null);
        if (id == null || player.getServer() == null)
            return;
        for (ServerLevel level : player.getServer().getAllLevels())
        {
            if (level.getEntity(id) instanceof Driveable mount && isOwn(mount, player) && !mount.isWreck() && !isUsedByOthers(mount, player))
                mount.discard();
        }
    }

    /** Runs each tick of a driveable on the server. */
    public static void tick(Driveable mount)
    {
        if (!isClassMount(mount) || mount.isWreck())
            return;
        if (TeamsManager.getInstance().isStaleRoundDevice(mount))
        {
            mount.discard();
            return;
        }
        CompoundTag tag = mount.getPersistentData().getCompound(NBT_CLASS_MOUNT);
        board(mount, tag);
        int forsaken = isUsedByOthers(mount, null) || isOwnerNear(mount, tag) ? 0 : tag.getInt(NBT_FORSAKEN) + 1;
        tag.putInt(NBT_FORSAKEN, forsaken);
        if (forsaken >= FORSAKEN_TICKS)
            mount.discard();
    }

    private static void board(Driveable mount, CompoundTag tag)
    {
        int left = tag.getInt(NBT_BOARDING);
        if (left <= 0)
            return;
        Player owner = owner(mount, tag);
        boolean done = owner == null || !owner.isAlive() || owner.isSpectator() || owner.isPassenger() || mount.seatHullRider(owner);
        tag.putInt(NBT_BOARDING, done ? 0 : left - 1);
    }

    @Nullable
    private static Player owner(Driveable mount, CompoundTag tag)
    {
        return tag.hasUUID(NBT_OWNER) ? mount.level().getPlayerByUUID(tag.getUUID(NBT_OWNER)) : null;
    }

    private static boolean isOwnerNear(Driveable mount, CompoundTag tag)
    {
        Player owner = owner(mount, tag);
        return owner != null && owner.isAlive() && !owner.isSpectator() && owner.distanceToSqr(mount) < OWNER_REACH * OWNER_REACH;
    }

    private static boolean isOwn(Driveable mount, Player player)
    {
        if (!isClassMount(mount))
            return false;
        CompoundTag tag = mount.getPersistentData().getCompound(NBT_CLASS_MOUNT);
        return tag.hasUUID(NBT_OWNER) && tag.getUUID(NBT_OWNER).equals(player.getUUID());
    }

    /** @return whether anybody but the one named, who may be nobody, sits in the mount */
    private static boolean isUsedByOthers(Driveable mount, @Nullable Player except)
    {
        return Arrays.stream(mount.getSeats()).filter(Objects::nonNull).map(Seat::getFirstPassenger).anyMatch(rider -> rider != null && rider != except);
    }
}
