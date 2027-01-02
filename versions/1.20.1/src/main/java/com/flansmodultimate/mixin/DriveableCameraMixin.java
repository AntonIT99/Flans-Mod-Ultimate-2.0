package com.flansmodultimate.mixin;

import com.flansmodultimate.client.RemoteDroneClient;
import com.flansmodultimate.client.input.KeyInputHandler;
import com.flansmodultimate.client.outside.CameraMover;
import com.flansmodultimate.client.outside.CameraPose;
import com.flansmodultimate.client.render.hud.MountedCameraView;
import com.flansmodultimate.client.render.hud.VehicleOpticsClient;
import com.flansmodultimate.common.driveables.LegacyDriveableCoordinates;
import com.flansmodultimate.common.entity.DeployedGun;
import com.flansmodultimate.common.entity.Plane;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.common.types.GunType;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Anchors mounted cameras to their weapon or driveable, and a remote drone's camera to its driver seat, and changes only
 * Camera.setup's requested third-person distance. Camera still passes that
 * distance through its vanilla getMaxZoom collision probes.
 * Also lets the camera look from outside a ship for a moment.
 */
@Mixin(Camera.class)
public abstract class DriveableCameraMixin implements CameraMover
{
    @Shadow
    private float xRot;
    @Shadow
    private float yRot;
    @Shadow @Final
    private Quaternionf rotation;
    @Shadow @Final
    private Vector3f forwards;
    @Shadow @Final
    private Vector3f up;
    @Shadow @Final
    private Vector3f left;

    @Shadow
    private Vec3 position;

    @Shadow
    protected abstract void setPosition(Vec3 position);

    @Shadow
    protected abstract void setRotation(float yaw, float pitch);

    /**
     * Replace the nested player/seat tick anchor and the rider's own rotation
     * with the exact render-time driveable seat transform, before vanilla
     * applies third-person zoom.
     *
     * <p>
     * Both halves matter, and each one hides in the view the other breaks.
     * Vanilla builds the third-person boom from the rider's rotation, which
     * carries whatever mouse movement was folded into it since the last tick,
     * so a detached camera swims around a steady plane. Vanilla also raises the
     * eye along world up rather than along the driveable's up, which slides the
     * first-person view out of a banking cockpit while the boom conceals it.
     * </p>
     */
    @Inject(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setPosition(DDD)V", shift = At.Shift.AFTER))
    private void flansmodultimatePositionMountedCamera(BlockGetter level, Entity cameraEntity, boolean detached, boolean reverse, float partialTick, CallbackInfo callback)
    {
        if (cameraEntity instanceof Plane drone && RemoteDroneClient.isActiveDrone(drone))
        {
            flansmodultimatePositionRemoteDroneCamera(drone, partialTick);
            return;
        }
        if (!detached && cameraEntity instanceof Player player && player.getVehicle() instanceof DeployedGun gun)
        {
            GunType type = gun.getConfigType();
            if (type != null)
            {
                // The rider receives mouse look between entity ticks. Interpolate
                // that view so the camera and rendered barrel cross center together.
                float baseYaw = Direction.from2DDataValue(gun.getGunDirection()).toYRot();
                float riderYaw = Mth.rotLerp(partialTick, player.yRotO, player.getYRot());
                float side = Math.abs(type.getSideViewLimit());
                float yaw = baseYaw + Mth.clamp(Mth.wrapDegrees(riderYaw - baseYaw), -side, side);
                float top = Math.min(type.getTopViewLimit(), type.getBottomViewLimit());
                float bottom = Math.max(type.getTopViewLimit(), type.getBottomViewLimit());
                float pitch = Mth.clamp(Mth.lerp(partialTick, player.xRotO, player.getXRot()), top, bottom);
                Vec3 muzzle = type.getMeasuredDeployableMuzzle();
                Vec3 shift = gun.getOperatorViewShift(player, partialTick);
                double cameraY = muzzle == null ? position.y : gun.getY() + gun.getOperatorViewHeight(muzzle, type.getModelScale());
                setPosition(new Vec3(position.x + shift.x, cameraY, position.z + shift.z));
                // PivotHeight is only the legacy projectile fallback. Model
                // geometry controls the view height when available; otherwise
                // vanilla's interpolated eye height remains intact.
                setRotation(yaw, pitch);
            }
            return;
        }

        if (!(cameraEntity instanceof Player player) || !(player.getVehicle() instanceof Seat seat) || seat.getDriveable() == null)
            return;

        // Vanilla stacks the eye height on world up. 1.7.10 instead placed the
        // rider's eye at the seat anchor plus its whole offset rotated by the
        // driveable, which is what keeps a pilot's head in the cockpit through
        // a roll. Rotating only the seating offset and then rising along world
        // up slides the eye more than a block sideways out of a banked plane,
        // and the third person boom hides it, so it shows up in first person.
        double vanillaFeetY = Mth.lerp(partialTick, player.yo, player.getY());
        double eyeOffset = seat.getPassengerRidingOffset(player, partialTick) + (position.y - vanillaFeetY);
        setPosition(seat.getDriveable().getInterpolatedRiderWorldPosition(seat.getSeatIndex(), eyeOffset, partialTick));
        if (!detached && VehicleOpticsClient.activeSeat() == seat && seat.getOptics() != null && seat.getOptics().isHasCamera())
            setPosition(seat.getDriveable().getInterpolatedOpticsPosition(seat, partialTick));

        // Build the boom from the same composed seat view this frame renders
        // with. The rider's own rotation only catches up once per tick, so a
        // boom hung off it lags both the driveable and the rider's own look.
        LegacyDriveableCoordinates.ViewAngles view = MountedCameraView.resolve(player, partialTick);
        if (view != null)
            setRotation(view.yaw(), view.pitch());
    }

    /** A remote drone's camera sits where its pilot's eyes would be, in its empty driver seat. */
    @Unique
    private void flansmodultimatePositionRemoteDroneCamera(Plane drone, float partialTick)
    {
        Player pilot = Minecraft.getInstance().player;
        Seat seat = drone.getDriverSeat();
        if (pilot == null || seat == null)
            return;
        setPosition(drone.getInterpolatedRiderWorldPosition(seat.getSeatIndex(), seat.getPassengerRidingOffset(pilot) + pilot.getEyeHeight(Pose.STANDING), partialTick));
        LegacyDriveableCoordinates.ViewAngles view = MountedCameraView.resolve(drone, partialTick);
        if (view != null)
            setRotation(view.yaw(), view.pitch());
    }

    // Let other mods supply the initial distance before applying Flan's vehicle-specific zoom.
    @ModifyArg(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getMaxZoom(D)D"), index = 0)
    private double flansmodultimateDriveableCameraDistance(double currentDistance)
    {
        Player player = Minecraft.getInstance().player;
        if (player == null)
            return currentDistance;

        var controllable = KeyInputHandler.resolveControllable(player);
        if (controllable == null)
            return currentDistance;

        float requestedDistance = controllable.getCameraDistance();
        return Float.isFinite(requestedDistance) ? Mth.clamp(requestedDistance, 1F, 64F) : currentDistance;
    }

    // World outside a ship

    @Override
    public CameraPose flansmodultimatePose()
    {
        return new CameraPose(position, new Quaternionf(rotation), xRot, yRot);
    }

    @Override
    public void flansmodultimateMoveTo(CameraPose pose)
    {
        setPosition(pose.position());
        rotation.set(pose.rotation());
        xRot = pose.pitch();
        yRot = pose.yaw();
        forwards.set(0F, 0F, 1F).rotate(rotation);
        up.set(0F, 1F, 0F).rotate(rotation);
        left.set(1F, 0F, 0F).rotate(rotation);
    }
}
