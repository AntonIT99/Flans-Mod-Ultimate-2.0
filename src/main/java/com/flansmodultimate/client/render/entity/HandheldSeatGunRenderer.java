package com.flansmodultimate.client.render.entity;

import com.flansmod.client.model.GunAnimations;
import com.flansmod.client.model.ModelDriveable;
import com.flansmod.client.model.ModelGun;
import com.flansmod.client.model.ModelVehicle;
import com.flansmod.common.vector.Vector3f;
import com.flansmodultimate.client.model.ModelCache;
import com.flansmodultimate.client.render.item.GunItemRenderer;
import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.driveables.HandheldGunMount;
import com.flansmodultimate.common.driveables.SeatInfo;
import com.flansmodultimate.common.driveables.visual.DriveableVisual;
import com.flansmodultimate.common.driveables.visual.SeatVisual;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.common.types.GunType;
import com.flansmodultimate.common.types.VehicleType;
import com.flansmodultimate.util.ModUtils;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;

/** Draws the weapons that rest in the open mounts of a vehicle ({@link HandheldGunMount}) with the models of their items. */
public final class HandheldSeatGunRenderer
{
    /** Nothing on a mount moves by itself, so all of them share one state. The mount carries the weapon in place of its bipod. */
    private static final GunAnimations MOUNTED = new GunAnimations();

    static
    {
        MOUNTED.setBipodHidden(true);
    }

    private HandheldSeatGunRenderer()
    {}

    /**
     * Draws the weapons in the pose of the vehicle model, its {@code ModelScale} included.
     *
     * @param driveable
     *            the vehicle's moving state, or null to draw every mount at rest
     */
    @SuppressWarnings("java:S107") // The render arguments of the vehicle model, passed on as they are
    public static void render(DriveableType type, ModelDriveable model, @Nullable DriveableVisual driveable, @Nullable ModelDriveable.RenderState state, PoseStack poseStack,
        MultiBufferSource buffer, int packedLight, int packedOverlay)
    {
        if (!(type instanceof VehicleType vehicleType) || !(model instanceof ModelVehicle vehicleModel) || !HandheldGunMount.isUsedBy(vehicleType))
            return;
        for (SeatInfo seat : type.getSeats())
        {
            ModelGun gunModel = findDrawnGun(seat, driveable);
            if (gunModel == null)
                continue;
            poseStack.pushPose();
            applySeatPose(type, seat, vehicleModel, driveable, state, poseStack);
            ModUtils.getItemStack(seat.getGunType()).ifPresent(stack -> GunItemRenderer.renderEmbedded(gunModel, stack, MOUNTED, poseStack, buffer, packedLight, packedOverlay));
            poseStack.popPose();
        }
    }

    /** The model of the weapon on the seat's mount, or null if there is none or its part of the vehicle is gone. */
    @Nullable
    private static ModelGun findDrawnGun(SeatInfo seat, @Nullable DriveableVisual driveable)
    {
        GunType gun = seat == null ? null : seat.getGunType();
        if (gun == null || !HandheldGunMount.isMounted(seat) || driveable != null && !driveable.isPartDrawn(seat.getPart()))
            return null;
        return ModelCache.getOrLoadTypeModel(gun) instanceof ModelGun gunModel ? gunModel : null;
    }

    private static void applySeatPose(DriveableType type, SeatInfo seat, ModelVehicle vehicleModel, @Nullable DriveableVisual driveable, @Nullable ModelDriveable.RenderState state,
        PoseStack poseStack)
    {
        float yaw = 0F;
        float pitch = 0F;
        if (driveable != null && state != null)
        {
            if (seat.getPart() == EnumDriveablePart.TURRET)
                vehicleModel.applyTurretPose(driveable, state.turretYaw(), poseStack);
            SeatVisual aim = driveable.getSeat(seat.getId());
            if (aim != null)
            {
                yaw = Mth.rotLerp(state.partialTick(), aim.getPrevAimYaw(), aim.getAimYaw());
                pitch = Mth.lerp(state.partialTick(), aim.getPrevAimPitch(), aim.getAimPitch());
            }
        }
        applyMountPose(seat.getHandheldGun(), yaw, pitch, Math.max(1.0E-4F, type.getModelScale()), seat.getGunType().getModelScale(), poseStack);
    }

    /** Definition points are not scaled by {@code ModelScale}, unlike the pose they are applied in. */
    private static void applyMountPose(HandheldGunMount mount, float yaw, float pitch, float modelScale, float gunScale, PoseStack poseStack)
    {
        Vector3f axis = mount.getAxis();
        Vector3f pivot = mount.getPivot();
        Vector3f grip = mount.getGrip();
        poseStack.scale(1F / modelScale, 1F / modelScale, 1F / modelScale);
        poseStack.translate(axis.x, axis.y, axis.z);
        poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));
        poseStack.translate(pivot.x - axis.x, pivot.y - axis.y, pivot.z - axis.z);
        poseStack.mulPose(Axis.ZP.rotationDegrees(-pitch));
        poseStack.scale(mount.getScale(), mount.getScale(), mount.getScale());
        float gripScale = gunScale / 16F;
        poseStack.translate(-grip.x * gripScale, -grip.y * gripScale, -grip.z * gripScale);
    }
}
