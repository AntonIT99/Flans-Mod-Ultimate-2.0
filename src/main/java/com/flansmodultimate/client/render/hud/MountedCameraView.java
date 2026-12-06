package com.flansmodultimate.client.render.hud;

import com.flansmodultimate.client.ModClient;
import com.flansmodultimate.client.RemoteDroneClient;
import com.flansmodultimate.common.driveables.LegacyDriveableCoordinates;
import com.flansmodultimate.common.entity.*;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/**
 * Single source of truth for the orientation of a driveable-mounted camera.
 *
 * <p>
 * The third person boom is built inside {@code Camera.setup}, well before
 * {@code ViewportEvent.ComputeCameraAngles} can change the rendered angles.
 * Resolving both from here keeps the boom, the view direction and the screen
 * roll describing the same orientation instead of drifting apart by whatever
 * mouse movement vanilla folded into the rider's rotation this frame.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class MountedCameraView
{
    /**
     * While mouse flight is engaged the aircraft, not free look, owns the
     * rider's view, exactly as the 1.7.10 driver seat did.
     */
    public static boolean isViewLockedToDriveable(@Nullable Driveable driveable, @Nullable Seat seat)
    {
        return driveable instanceof Plane && seat != null && seat.isDriverSeat() && ModClient.isMouseControlEnabled() && !seat.isScoped();
    }

    /** Camera angles of the seat this entity rides, or of the remote drone it is, or null if neither. */
    @Nullable
    public static LegacyDriveableCoordinates.ViewAngles resolve(@Nullable Entity cameraEntity, float partialTick)
    {
        float partial = Mth.clamp(partialTick, 0F, 1F);
        // A remote drone's camera looks straight out of its nose, banked with it, or where free look turns it; a quadcopter's
        // first-person feed and the free-look camera keep the horizon level, as the fork's do.
        if (cameraEntity instanceof Plane drone && RemoteDroneClient.isActiveDrone(drone))
        {
            boolean freeLook = RemoteDroneClient.isFreeLooking();
            boolean levelFeed = freeLook || drone.getPlaneType() != null && drone.getPlaneType().isQuadcopter() && Minecraft.getInstance().options.getCameraType().isFirstPerson();
            LegacyDriveableCoordinates.ViewAngles view = LegacyDriveableCoordinates.mountedViewAngles(Mth.rotLerp(partial, drone.getPrevYaw(), drone.getYaw()),
                Mth.rotLerp(partial, drone.getPrevPitch(), drone.getPitch()), Mth.rotLerp(partial, drone.getPrevRoll(), drone.getRoll()), freeLook ? RemoteDroneClient.freeLookYaw() : 0F,
                freeLook ? RemoteDroneClient.freeLookPitch() : 0F, true);
            return levelFeed ? new LegacyDriveableCoordinates.ViewAngles(view.yaw(), view.pitch(), 0F) : view;
        }
        if (!(cameraEntity instanceof Player player) || !(player.getVehicle() instanceof Seat seat))
            return null;

        Driveable driveable = seat.getDriveable();
        if (driveable == null)
            return null;

        boolean locked = isViewLockedToDriveable(driveable, seat);
        return LegacyDriveableCoordinates.mountedViewAngles(Mth.rotLerp(partial, driveable.getPrevYaw(), driveable.getYaw()), Mth.rotLerp(partial, driveable.getPrevPitch(), driveable.getPitch()),
            Mth.rotLerp(partial, driveable.getPrevRoll(), driveable.getRoll()), locked ? 0F : seat.getViewAimYaw(partial) + driveable.getSeatAimFrameYaw(seat, partial),
            locked ? 0F : seat.getViewAimPitch(), driveable instanceof Plane);
    }
}
