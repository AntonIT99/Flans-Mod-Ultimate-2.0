package com.flansmodultimate.client;

import com.flansmodultimate.client.sound.SoundHelper;
import com.flansmodultimate.common.driveables.RemoteDroneLink;
import com.flansmodultimate.common.entity.Plane;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.common.types.PlaneType;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.util.Mth;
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
    /** How long a lost feed shows static, as in the fork. */
    private static final long STATIC_NANOS = 1_250_000_000L;
    /** The fork's free look stops short of straight up and down. */
    private static final float FREE_LOOK_PITCH_LIMIT = 89F;

    @Nullable
    private static Plane activeDrone;
    private static boolean feedStatic;
    private static long staticUntilNanos;
    private static float freeLookYaw;
    private static float freeLookPitch;
    private static boolean thermal;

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
            thermal = false;
            freeLookYaw = 0F;
            freeLookPitch = 0F;
            if (player != null && (mc.getCameraEntity() == null || mc.getCameraEntity() == previous))
                mc.setCameraEntity(player);
        }
        if (drone != null && mc.getCameraEntity() != drone)
            mc.setCameraEntity(drone);
        // Mouse flight takes the view back to the nose.
        if (!isFreeLooking())
        {
            freeLookYaw = 0F;
            freeLookPitch = 0F;
        }
        if (feedStatic && System.nanoTime() - staticUntilNanos >= 0L)
            feedStatic = false;
    }

    /** Cuts the feed to static for a moment, with the drone's static sound, unless static is already showing. */
    public static void loseFeed(@Nullable String staticSound)
    {
        if (!isFeedStatic() && StringUtils.isNotBlank(staticSound))
            SoundHelper.getSoundEvent(staticSound).ifPresent(sound -> Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, 1F, 1F)));
        feedStatic = true;
        staticUntilNanos = System.nanoTime() + STATIC_NANOS;
    }

    /** @return whether a lost feed still shows static; it outlasts the flight, so the feed visibly drops out */
    public static boolean isFeedStatic()
    {
        return feedStatic && System.nanoTime() - staticUntilNanos < 0L;
    }

    /** @return whether the pilot looks around from the drone with the mouse: they fly it without mouse flight, as the fork's free look */
    public static boolean isFreeLooking()
    {
        return activeDrone(Minecraft.getInstance().player) != null && !ModClient.isMouseControlEnabled();
    }

    /**
     * Turns the free-look camera by a mouse turn, in degrees, as vanilla turns a player's head.
     *
     * @return whether the turn was the drone camera's, so the pilot's own head stays put
     */
    public static boolean turnFreeLook(Player player, float yawDegrees, float pitchDegrees)
    {
        if (activeDrone(player) == null || ModClient.isMouseControlEnabled())
            return false;
        freeLookYaw = Mth.wrapDegrees(freeLookYaw + yawDegrees);
        freeLookPitch = Mth.clamp(freeLookPitch + pitchDegrees, -FREE_LOOK_PITCH_LIMIT, FREE_LOOK_PITCH_LIMIT);
        return true;
    }

    /** @return the free-look camera's turn from the drone's nose, in vanilla view degrees */
    public static float freeLookYaw()
    {
        return freeLookYaw;
    }

    public static float freeLookPitch()
    {
        return freeLookPitch;
    }

    /** Switches the feed between daylight and the white-hot thermal channel, as the fork's optics key does for a drone. */
    public static boolean toggleThermal(Player player)
    {
        if (activeDrone(player) == null)
            return false;
        thermal = !thermal;
        return true;
    }

    /** @return whether the pilot watches the drone's thermal channel */
    public static boolean isThermal()
    {
        return thermal && activeDrone(Minecraft.getInstance().player) != null;
    }

    /** @return whether the pilot watches a quadcopter's first-person feed, which the fork shows as a CRT picture */
    public static boolean isQuadcopterFeed()
    {
        Minecraft mc = Minecraft.getInstance();
        Plane drone = activeDrone(mc.player);
        return drone != null && drone.getPlaneType() != null && drone.getPlaneType().isQuadcopter() && mc.options.getCameraType().isFirstPerson();
    }

    /** @return the driver seat whose HUD the pilot sees over the feed, or null when they fly nothing or its type hides the pilot HUD */
    @Nullable
    public static Seat hudSeat(@Nullable Player player)
    {
        Plane drone = activeDrone(player);
        PlaneType type = drone == null ? null : drone.getPlaneType();
        return type != null && type.isRemoteDronePilotHud() ? drone.getDriverSeat() : null;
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
