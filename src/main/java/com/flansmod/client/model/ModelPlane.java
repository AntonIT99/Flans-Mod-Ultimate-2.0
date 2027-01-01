package com.flansmod.client.model;

import com.flansmod.client.tmt.ModelRendererTurbo;
import com.flansmod.common.vector.Vector3f;
import com.flansmodultimate.client.render.EnumRenderPass;
import com.flansmodultimate.common.driveables.*;
import com.flansmodultimate.common.driveables.visual.DriveableVisual;
import com.flansmodultimate.common.driveables.visual.PlaneVisual;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.common.types.PlaneType;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import org.jetbrains.annotations.Nullable;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/** Extensible, pass-aware model base for legacy plane content packs. */
@SuppressWarnings({"unused", "java:S1104"})
public class ModelPlane extends ModelDriveable
{
    public ModelRendererTurbo[] noseModel = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] leftWingModel = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] rightWingModel = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] topWingModel = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] bayModel = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] tailModel = new ModelRendererTurbo[0];
    public ModelRendererTurbo[][] propellerModels = new ModelRendererTurbo[0][0];
    public ModelRendererTurbo[] yawFlapModel = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] pitchFlapLeftModel = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] pitchFlapRightModel = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] pitchFlapLeftWingModel = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] pitchFlapRightWingModel = new ModelRendererTurbo[0];

    public ModelRendererTurbo[] leftAnimWingModel = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] rightAnimWingModel = new ModelRendererTurbo[0];
    public Vector3f leftWingAttach = new Vector3f();
    public Vector3f rightWingAttach = new Vector3f();

    public ModelRendererTurbo[] bodyAnimWheelModel = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] tailAnimWheelModel = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] leftAnimWingWheelModel = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] rightAnimWingWheelModel = new ModelRendererTurbo[0];
    public Vector3f bodyWheelAttach = new Vector3f();
    public Vector3f tailWheelAttach = new Vector3f();
    public Vector3f leftWingWheelAttach = new Vector3f();
    public Vector3f rightWingWheelAttach = new Vector3f();

    public ModelRendererTurbo[] doorAnimModel = new ModelRendererTurbo[0];
    public Vector3f doorAttach = new Vector3f();

    public ModelRendererTurbo[][] heliMainRotorModels = new ModelRendererTurbo[0][0];
    public Vector3f[] heliMainRotorOrigins = new Vector3f[0];
    public float[] heliRotorSpeeds = new float[0];
    public ModelRendererTurbo[][] heliTailRotorModels = new ModelRendererTurbo[0][0];
    public Vector3f[] heliTailRotorOrigins = new Vector3f[0];
    public ModelRendererTurbo[] skidsModel = new ModelRendererTurbo[0];

    public ModelRendererTurbo[] helicopterModeParts = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] planeModeParts = new ModelRendererTurbo[0];

    public ModelRendererTurbo[] bodyWheelModel = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] tailWheelModel = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] leftWingWheelModel = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] rightWingWheelModel = new ModelRendererTurbo[0];

    public ModelRendererTurbo[] tailDoorOpenModel = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] tailDoorCloseModel = new ModelRendererTurbo[0];

    public ModelRendererTurbo[] rightWingPos1Model = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] rightWingPos2Model = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] leftWingPos1Model = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] leftWingPos2Model = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] hudModel = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] throttleModel = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] fuelIndicatorModel = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] altimeterIndicatorModel1 = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] altimeterIndicatorModel2 = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] compassIndicatorModel = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] airspeedIndicatorModel = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] turnCoordinatorModel = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] VSIndicatorModel = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] oilIndicatorModel = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] RPMIndicatorModel = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] waterIndicatorModel = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] timeIndicatorModel = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] controlStickModel = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] leftAnimWingFlapModel = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] rightAnimWingFlapModel = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] bodyAnimCoverModel1 = new ModelRendererTurbo[0];
    public ModelRendererTurbo[] bodyAnimCoverModel2 = new ModelRendererTurbo[0];
    public Vector3f leftWingFlapAttach = new Vector3f();
    public Vector3f rightWingFlapAttach = new Vector3f();
    public Vector3f bodyCover1Attach = new Vector3f();
    public Vector3f bodyCover2Attach = new Vector3f();
    public float throttleModelMaxRot;
    public float fuelIndicatorModelMaxRot;
    public float speedTypeMutliplier = 1F;
    public float VSILimitMultiplier = 1F;
    public float oilIndicatorModelMaxRot = 1F;
    public float RPMIndicatorModelMaxRot = 1F;
    public float waterIndicatorModelMaxRot = 1F;

    /** Valkyrie joint geometry, indexed like {@link ValkyrieAnimation} joints. Used when the type sets Valkyrie. */
    public ModelRendererTurbo[][] valkyrie = new ModelRendererTurbo[0][0];

    @Override
    public void render(DriveableVisual driveable, RenderState state, PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green, float blue,
        float alpha, float scale, EnumRenderPass renderPass)
    {
        if (driveable.isPartDrawn(EnumDriveablePart.CORE))
            super.render(driveable, state, poseStack, vertexConsumer, packedLight, packedOverlay, red * tint(driveable, EnumDriveablePart.CORE), green * tint(driveable, EnumDriveablePart.CORE),
                blue * tint(driveable, EnumDriveablePart.CORE), alpha, scale, renderPass);

        renderIfIntact(driveable, EnumDriveablePart.NOSE, noseModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderIfIntact(driveable, EnumDriveablePart.BAY, bayModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderIfIntact(driveable, EnumDriveablePart.TAIL, tailModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderIfIntact(driveable, EnumDriveablePart.LEFT_WING, leftWingModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderIfIntact(driveable, EnumDriveablePart.RIGHT_WING, rightWingModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderIfIntact(driveable, EnumDriveablePart.TOP_WING, topWingModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);

        if (driveable.isPartDrawn(EnumDriveablePart.TAIL))
            renderPart(state.doorProgress() >= 0.5F ? tailDoorOpenModel : tailDoorCloseModel, poseStack, vertexConsumer, packedLight, packedOverlay, red * tint(driveable, EnumDriveablePart.TAIL),
                green * tint(driveable, EnumDriveablePart.TAIL), blue * tint(driveable, EnumDriveablePart.TAIL), alpha, scale, renderPass);

        boolean gearVisible = state.gearProgress() > 0.02F;
        if (gearVisible)
        {
            renderIfIntact(driveable, EnumDriveablePart.SKIDS, skidsModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
            renderGear(driveable, state, EnumDriveablePart.CORE_WHEEL, bodyWheelModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
            renderGear(driveable, state, EnumDriveablePart.TAIL_WHEEL, tailWheelModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
            renderIfIntact(driveable, EnumDriveablePart.LEFT_WING_WHEEL, leftWingWheelModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
            renderIfIntact(driveable, EnumDriveablePart.RIGHT_WING_WHEEL, rightWingWheelModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        }

        boolean alternateWingPosition = state.modeProgress() >= 0.5F;
        if (driveable.isPartDrawn(EnumDriveablePart.LEFT_WING))
            renderPart(alternateWingPosition ? leftWingPos1Model : leftWingPos2Model, poseStack, vertexConsumer, packedLight, packedOverlay, red * tint(driveable, EnumDriveablePart.LEFT_WING),
                green * tint(driveable, EnumDriveablePart.LEFT_WING), blue * tint(driveable, EnumDriveablePart.LEFT_WING), alpha, scale, renderPass);
        if (driveable.isPartDrawn(EnumDriveablePart.RIGHT_WING))
            renderPart(alternateWingPosition ? rightWingPos1Model : rightWingPos2Model, poseStack, vertexConsumer, packedLight, packedOverlay, red * tint(driveable, EnumDriveablePart.RIGHT_WING),
                green * tint(driveable, EnumDriveablePart.RIGHT_WING), blue * tint(driveable, EnumDriveablePart.RIGHT_WING), alpha, scale, renderPass);

        renderControlSurfaces(driveable, state, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPropellers(driveable, state, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderRotors(driveable, state, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderAnimatedParts(driveable, state, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);

        if (driveable.isPartDrawn(EnumDriveablePart.CORE))
            renderPart(driveable instanceof PlaneVisual plane && plane.getPlaneMode() == EnumPlaneMode.HELI ? helicopterModeParts : planeModeParts, poseStack, vertexConsumer, packedLight,
                packedOverlay, red * tint(driveable, EnumDriveablePart.CORE), green * tint(driveable, EnumDriveablePart.CORE), blue * tint(driveable, EnumDriveablePart.CORE), alpha, scale,
                renderPass);

        if (driveable.isPartDrawn(EnumDriveablePart.CORE))
            renderWithRotation(hudModel, RotationAxis.X, -state.roll() * Mth.DEG_TO_RAD, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);

        if (driveable.isPartDrawn(EnumDriveablePart.CORE))
            renderInstruments(driveable, state, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);

        if (driveable.isPartDrawn(EnumDriveablePart.CORE) && driveable instanceof PlaneVisual plane && plane.getValkyrieAnimation() != null && valkyrie.length > 0)
            renderValkyriePart(plane, state, plane.getValkyrieAnimation().getCore(), null, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderRegisteredGuns(driveable, state, GunMountFilter.ALL, GunYawConvention.PLANE, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
    }

    /** Cockpit gauges and the control stick. Oil and water needles read the simulated engine heat. */
    private void renderInstruments(DriveableVisual driveable, RenderState state, PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green,
        float blue, float alpha, float scale, EnumRenderPass renderPass)
    {
        Entity entity = driveable instanceof Entity value ? value : null;
        float height = entity == null ? 0F : (float) entity.getY();
        float speed = entity == null ? 0F : (float) entity.getDeltaMovement().length() * 20F;
        float throttle = state.throttle();
        float fuel = driveable.getDriveableData() != null && driveable.getConfigType() != null && driveable.getConfigType().getFuelTankSize() > 0
            ? driveable.getDriveableData().getFuelInTank() / driveable.getDriveableData().getFuelCapacity()
            : 0F;
        float yawFlap = driveable instanceof PlaneVisual plane ? plane.getFlapYaw() * Mth.DEG_TO_RAD : 0F;
        float leftPitch = driveable instanceof PlaneVisual plane ? plane.getFlapPitchLeft() * Mth.DEG_TO_RAD : 0F;
        float rightPitch = driveable instanceof PlaneVisual plane ? plane.getFlapPitchRight() * Mth.DEG_TO_RAD : 0F;
        float dayTicks = entity == null ? 0F : entity.level().getDayTime();

        RotationAxis x = RotationAxis.X;
        renderWithRotation(throttleModel, RotationAxis.Z, throttle * throttleModelMaxRot * Mth.DEG_TO_RAD, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderWithRotation(fuelIndicatorModel, x, -fuel * fuelIndicatorModelMaxRot * Mth.DEG_TO_RAD, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderWithRotation(altimeterIndicatorModel1, x, -height / 160F, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderWithRotation(altimeterIndicatorModel2, x, -height / 1600F, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderWithRotation(compassIndicatorModel, x, -state.yaw() * Mth.DEG_TO_RAD, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderWithRotation(airspeedIndicatorModel, x, -speed * speedTypeMutliplier * Mth.DEG_TO_RAD, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderWithRotation(turnCoordinatorModel, x, -yawFlap, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderWithRotation(VSIndicatorModel, x, speed * 0.86898F * Mth.sin(state.pitch() * Mth.DEG_TO_RAD) * 0.5144F * VSILimitMultiplier * Mth.DEG_TO_RAD, poseStack, vertexConsumer, packedLight,
            packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderWithRotation(oilIndicatorModel, x, -state.oilHeat() * oilIndicatorModelMaxRot * Mth.DEG_TO_RAD, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderWithRotation(RPMIndicatorModel, x, -throttle * RPMIndicatorModelMaxRot * Mth.DEG_TO_RAD, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderWithRotation(waterIndicatorModel, x, -state.waterHeat() * waterIndicatorModelMaxRot * Mth.DEG_TO_RAD, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderWithRotation(timeIndicatorModel, x, -dayTicks / 1200F / Mth.PI, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        ModelRendererTurbo.renderRotated(controlStickModel, -yawFlap - rightPitch + leftPitch, 0F, -(rightPitch + leftPitch) / 2F, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue,
            alpha, scale, renderPass, oldRotateOrder);
    }

    /** Item and preview renders show landing flaps and wheel covers at their attachment points. */
    private void renderRestingCoversAndFlaps(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green, float blue, float alpha, float scale,
        EnumRenderPass renderPass)
    {
        renderPartAt(leftAnimWingFlapModel, leftWingFlapAttach, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPartAt(rightAnimWingFlapModel, rightWingFlapAttach, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPartAt(bodyAnimCoverModel1, bodyCover1Attach, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPartAt(bodyAnimCoverModel2, bodyCover2Attach, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
    }

    /** Draws the main or the tail gear of an aircraft in the world. A model that stands on legs moves them here. */
    @SuppressWarnings("java:S107")
    protected void renderGear(DriveableVisual driveable, RenderState state, EnumDriveablePart part, ModelRendererTurbo[] models, PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight,
        int packedOverlay, float red, float green, float blue, float alpha, float scale, EnumRenderPass renderPass)
    {
        renderIfIntact(driveable, part, models, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
    }

    private void renderIfIntact(DriveableVisual driveable, EnumDriveablePart part, ModelRendererTurbo[] models, PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay,
        float red, float green, float blue, float alpha, float scale, EnumRenderPass renderPass)
    {
        if (driveable.isPartDrawn(part))
            renderPart(models, poseStack, vertexConsumer, packedLight, packedOverlay, red * tint(driveable, part), green * tint(driveable, part), blue * tint(driveable, part), alpha, scale,
                renderPass);
    }

    @Override
    public void render(DriveableType driveableType, PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green, float blue, float alpha,
        float scale, EnumRenderPass renderPass)
    {
        super.render(driveableType, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(noseModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(leftWingModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(rightWingModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPartAt(leftAnimWingModel, leftWingAttach, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPartAt(rightAnimWingModel, rightWingAttach, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(topWingModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(bayModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(tailModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(skidsModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(bodyWheelModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(tailWheelModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(leftWingWheelModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(rightWingWheelModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPartAt(bodyAnimWheelModel, bodyWheelAttach, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPartAt(tailAnimWheelModel, tailWheelAttach, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPartAt(leftAnimWingWheelModel, leftWingWheelAttach, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPartAt(rightAnimWingWheelModel, rightWingWheelAttach, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPartAt(doorAnimModel, doorAttach, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(tailDoorCloseModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(driveableType instanceof PlaneType planeType && (planeType.getMode() == EnumPlaneMode.HELI || planeType.getMode() == EnumPlaneMode.VTOL) ? helicopterModeParts : planeModeParts,
            poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(leftWingPos1Model, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(rightWingPos1Model, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(hudModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(throttleModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(fuelIndicatorModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(altimeterIndicatorModel1, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(altimeterIndicatorModel2, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(compassIndicatorModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(airspeedIndicatorModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(turnCoordinatorModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(VSIndicatorModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(oilIndicatorModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(RPMIndicatorModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(waterIndicatorModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(timeIndicatorModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(controlStickModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderRestingCoversAndFlaps(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(yawFlapModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(pitchFlapLeftModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(pitchFlapRightModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(pitchFlapLeftWingModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPart(pitchFlapRightWingModel, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPreviewPropellers(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPartMatrix(heliMainRotorModels, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPartMatrix(heliTailRotorModels, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPartMatrix(valkyrie, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
    }

    private void renderPreviewPropellers(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green, float blue, float alpha, float scale,
        EnumRenderPass renderPass)
    {
        for (ModelRendererTurbo[] propeller : propellerModels)
        {
            if (propeller == null)
                continue;
            int count = Math.max(1, propeller.length);
            for (int blade = 0; blade < propeller.length; blade++)
                renderWithRotation(propeller[blade], RotationAxis.X, blade * Mth.TWO_PI / count, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        }
    }

    private void renderControlSurfaces(DriveableVisual driveable, RenderState state, PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green,
        float blue, float alpha, float scale, EnumRenderPass renderPass)
    {
        float yawControl = driveable instanceof PlaneVisual plane
            ? Mth.lerp(state.partialTick(), plane.getPrevFlapYaw(), plane.getFlapYaw()) * Mth.DEG_TO_RAD
            : Mth.clamp(state.steeringAngle(), -30F, 30F) * Mth.DEG_TO_RAD;
        float leftPitch = driveable instanceof PlaneVisual plane ? Mth.lerp(state.partialTick(), plane.getPrevFlapPitchLeft(), plane.getFlapPitchLeft()) * Mth.DEG_TO_RAD : 0F;
        float rightPitch = driveable instanceof PlaneVisual plane ? Mth.lerp(state.partialTick(), plane.getPrevFlapPitchRight(), plane.getFlapPitchRight()) * Mth.DEG_TO_RAD : 0F;
        if (driveable.isPartDrawn(EnumDriveablePart.TAIL))
        {
            renderWithRotation(yawFlapModel, RotationAxis.Y, yawControl, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
            renderWithRotation(pitchFlapLeftModel, RotationAxis.Z, leftPitch, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
            renderWithRotation(pitchFlapRightModel, RotationAxis.Z, rightPitch, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        }
        if (driveable.isPartDrawn(EnumDriveablePart.LEFT_WING))
            renderWithRotation(pitchFlapLeftWingModel, RotationAxis.Z, leftPitch, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        if (driveable.isPartDrawn(EnumDriveablePart.RIGHT_WING))
            renderWithRotation(pitchFlapRightWingModel, RotationAxis.Z, rightPitch, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
    }

    private void renderPropellers(DriveableVisual driveable, RenderState state, PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green,
        float blue, float alpha, float scale, EnumRenderPass renderPass)
    {
        float rotation = driveable instanceof PlaneVisual plane
            ? Mth.rotLerp(state.partialTick(), plane.getPrevPropellerAngle(), plane.getPropellerAngle()) * Mth.DEG_TO_RAD
            : state.animationTime() * (0.35F + Math.abs(state.throttle()) * 1.8F);
        PlaneType type = driveable.getConfigType() instanceof PlaneType planeType ? planeType : null;
        for (int propellerIndex = 0; propellerIndex < propellerModels.length; propellerIndex++)
        {
            ModelRendererTurbo[] propeller = propellerModels[propellerIndex];
            if (propeller == null)
                continue;
            if (type != null && propellerIndex < type.getPropellers().size() && !driveable.isPartDrawn(type.getPropellers().get(propellerIndex).getPlanePart()))
                continue;
            int count = Math.max(1, propeller.length);
            for (int blade = 0; blade < propeller.length; blade++)
            {
                renderWithRotation(propeller[blade], RotationAxis.X, rotation + blade * Mth.TWO_PI / count, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale,
                    renderPass);
            }
        }
    }

    private void renderRotors(DriveableVisual driveable, RenderState state, PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green, float blue,
        float alpha, float scale, EnumRenderPass renderPass)
    {
        PlaneType type = driveable.getConfigType() instanceof PlaneType planeType ? planeType : null;
        // Scale continuous phase before wrapping. Multiplying a wrapped base
        // angle makes fractional-speed rotors jump once every base revolution.
        for (int i = 0; i < heliMainRotorModels.length; i++)
        {
            if (!driveable.isPartDrawn(EnumDriveablePart.BLADES))
                continue;
            if (type != null && i < type.getHeliPropellers().size() && !driveable.isPartDrawn(type.getHeliPropellers().get(i).getPlanePart()))
                continue;
            float speed = heliRotorSpeeds != null && i < heliRotorSpeeds.length ? heliRotorSpeeds[i] : 1F;
            float rotorAngle = driveable instanceof PlaneVisual plane ? plane.getRotorRenderAngle(state.partialTick(), speed) : 0F;
            renderAround(heliMainRotorModels[i], vectorAt(heliMainRotorOrigins, i), Axis.YP, rotorAngle, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale,
                renderPass);
        }
        for (int i = 0; i < heliTailRotorModels.length; i++)
        {
            if (!driveable.isPartDrawn(EnumDriveablePart.TAIL))
                continue;
            if (type != null && i < type.getHeliTailPropellers().size() && !driveable.isPartDrawn(type.getHeliTailPropellers().get(i).getPlanePart()))
                continue;
            float rotorAngle = driveable instanceof PlaneVisual plane ? plane.getRotorRenderAngle(state.partialTick(), 1F) : 0F;
            renderAround(heliTailRotorModels[i], vectorAt(heliTailRotorOrigins, i), Axis.ZP, rotorAngle, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale,
                renderPass);
        }
    }

    private void renderAnimatedParts(DriveableVisual driveable, RenderState state, PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green,
        float blue, float alpha, float scale, EnumRenderPass renderPass)
    {
        if (!(driveable.getConfigType() instanceof PlaneType planeType))
            return;

        if (driveable.isPartDrawn(EnumDriveablePart.LEFT_WING))
            renderConfigured(leftAnimWingFlapModel, leftWingFlapAttach, state.wingFlapTransform(), state.partialTick(), false, true, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue,
                alpha, scale, renderPass);
        if (driveable.isPartDrawn(EnumDriveablePart.RIGHT_WING))
            renderConfigured(rightAnimWingFlapModel, rightWingFlapAttach, state.wingFlapTransform(), state.partialTick(), true, true, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue,
                alpha, scale, renderPass);
        if (driveable.isPartDrawn(EnumDriveablePart.CORE_WHEEL))
        {
            renderConfigured(bodyAnimCoverModel1, bodyCover1Attach, state.wheelCoverTransform(), state.partialTick(), false, true, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue,
                alpha, scale, renderPass);
            renderConfigured(bodyAnimCoverModel2, bodyCover2Attach, state.wheelCoverTransform(), state.partialTick(), true, true, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue,
                alpha, scale, renderPass);
        }

        if (driveable.isPartDrawn(EnumDriveablePart.LEFT_WING))
            renderConfigured(leftAnimWingModel, leftWingAttach, state.wingTransform(), state.partialTick(), false, true, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha,
                scale, renderPass);
        if (driveable.isPartDrawn(EnumDriveablePart.RIGHT_WING))
            renderConfigured(rightAnimWingModel, rightWingAttach, state.wingTransform(), state.partialTick(), true, true, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue,
                alpha, scale, renderPass);

        if (driveable.isPartDrawn(EnumDriveablePart.CORE_WHEEL))
            renderConfigured(bodyAnimWheelModel, bodyWheelAttach, state.bodyWheelTransform(), state.partialTick(), false, false, poseStack, vertexConsumer, packedLight, packedOverlay, red, green,
                blue, alpha, scale, renderPass);
        if (driveable.isPartDrawn(EnumDriveablePart.TAIL_WHEEL))
            renderConfigured(tailAnimWheelModel, tailWheelAttach, state.tailWheelTransform(), state.partialTick(), false, false, poseStack, vertexConsumer, packedLight, packedOverlay, red, green,
                blue, alpha, scale, renderPass);
        if (driveable.isPartDrawn(EnumDriveablePart.LEFT_WING_WHEEL))
            renderConfigured(leftAnimWingWheelModel, leftWingWheelAttach, state.wingWheelTransform(), state.partialTick(), false, true, poseStack, vertexConsumer, packedLight, packedOverlay, red,
                green, blue, alpha, scale, renderPass);
        if (driveable.isPartDrawn(EnumDriveablePart.RIGHT_WING_WHEEL))
            renderConfigured(rightAnimWingWheelModel, rightWingWheelAttach, state.wingWheelTransform(), state.partialTick(), true, true, poseStack, vertexConsumer, packedLight, packedOverlay, red,
                green, blue, alpha, scale, renderPass);
        if (driveable.isPartDrawn(EnumDriveablePart.CORE))
            renderConfigured(doorAnimModel, doorAttach, state.doorTransform(), state.partialTick(), false, false, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale,
                renderPass);
    }

    private void renderConfigured(ModelRendererTurbo[] parts, Vector3f attachment, AnimatedTransform transform, float partialTick, boolean mirrorXYRotation, boolean invertAttachmentZ,
        PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green, float blue, float alpha, float scale, EnumRenderPass renderPass)
    {
        if (parts == null || parts.length == 0)
            return;

        float x = value(attachment, 0) + transform.position(0, partialTick) * MODEL_SCALE;
        float y = value(attachment, 1) + transform.position(1, partialTick) * MODEL_SCALE;
        float z = (invertAttachmentZ ? -value(attachment, 2) : value(attachment, 2)) + transform.position(2, partialTick) * MODEL_SCALE;
        float rotationSign = mirrorXYRotation ? -1F : 1F;
        float rotationX = transform.rotation(0, partialTick) * rotationSign;
        float rotationY = transform.rotation(1, partialTick) * rotationSign;
        float rotationZ = transform.rotation(2, partialTick);

        poseStack.pushPose();
        poseStack.translate(x, y, z);
        poseStack.mulPose(Axis.XP.rotationDegrees(rotationX));
        poseStack.mulPose(Axis.YP.rotationDegrees(rotationY));
        poseStack.mulPose(Axis.ZP.rotationDegrees(rotationZ));
        renderPart(parts, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        poseStack.popPose();
    }

    void renderAround(ModelRendererTurbo[] parts, Vector3f origin, Axis axis, float angleDegrees, PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red,
        float green, float blue, float alpha, float scale, EnumRenderPass renderPass)
    {
        if (parts == null || parts.length == 0)
            return;
        poseStack.pushPose();
        if (origin != null)
            poseStack.translate(origin.x * scale, origin.y * scale, origin.z * scale);
        poseStack.mulPose(axis.rotationDegrees(angleDegrees));
        if (origin != null)
            poseStack.translate(-origin.x * scale, -origin.y * scale, -origin.z * scale);
        // Legacy renderRotor/renderTailRotor used ordinary TMT rendering even
        // when the airframe requested oldRotateOrder. Applying the airframe's
        // alternate order here reverses authored blade rotations and offsets.
        for (ModelRendererTurbo part : parts)
        {
            if (part != null)
                part.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass, false);
        }
        poseStack.popPose();
    }

    void renderWithRotation(ModelRendererTurbo[] parts, RotationAxis axis, float angle, PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green,
        float blue, float alpha, float scale, EnumRenderPass renderPass)
    {
        if (parts == null)
            return;
        for (ModelRendererTurbo part : parts)
        {
            if (part == null)
                continue;
            float oldAngle = axis.get(part);
            // Legacy ModelPlane assigns the control angle for this draw. Some
            // content authors left a construction angle on these parts; adding
            // it displaces the rudder or elevator from the fixed tail.
            axis.set(part, angle);
            try
            {
                part.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass, oldRotateOrder);
            }
            finally
            {
                axis.set(part, oldAngle);
            }
        }
    }

    private void renderWithRotation(ModelRendererTurbo part, RotationAxis axis, float angle, PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red,
        float green, float blue, float alpha, float scale, EnumRenderPass renderPass)
    {
        if (part == null)
            return;
        float oldAngle = axis.get(part);
        axis.set(part, angle);
        try
        {
            part.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass, oldRotateOrder);
        }
        finally
        {
            axis.set(part, oldAngle);
        }
    }

    enum RotationAxis
    {
        X {
            @Override
            float get(ModelRendererTurbo part)
            {
                return part.rotateAngleX;
            }

            @Override
            void set(ModelRendererTurbo part, float angle)
            {
                part.rotateAngleX = angle;
            }
        },
        Y {
            @Override
            float get(ModelRendererTurbo part)
            {
                return part.rotateAngleY;
            }

            @Override
            void set(ModelRendererTurbo part, float angle)
            {
                part.rotateAngleY = angle;
            }
        },
        Z {
            @Override
            float get(ModelRendererTurbo part)
            {
                return part.rotateAngleZ;
            }

            @Override
            void set(ModelRendererTurbo part, float angle)
            {
                part.rotateAngleZ = angle;
            }
        };

        abstract float get(ModelRendererTurbo part);

        abstract void set(ModelRendererTurbo part, float angle);
    }

    private static Vector3f vectorAt(Vector3f[] vectors, int index)
    {
        return vectors != null && index >= 0 && index < vectors.length && vectors[index] != null ? vectors[index] : null;
    }

    /**
     * 1.7.10 RenderPlane.renderAnimPart: each joint is placed relative to its parent,
     * rotated X, Y, Z, then shifted by its animated offset, and carries its children.
     */
    void renderValkyriePart(PlaneVisual plane, RenderState state, ValkyrieAnimation.Part part, @Nullable org.joml.Vector3f parentPosition, PoseStack poseStack, VertexConsumer vertexConsumer,
        int packedLight, int packedOverlay, float red, float green, float blue, float alpha, float scale, EnumRenderPass renderPass)
    {
        org.joml.Vector3f joint = new org.joml.Vector3f(part.getPosition());
        if (parentPosition != null)
            joint.sub(parentPosition);
        org.joml.Vector3f offset = part.getOffset(state.partialTick());
        org.joml.Vector3f rotation = part.getRotation(state.partialTick());
        float unit = MODEL_SCALE * scale;
        poseStack.pushPose();
        poseStack.translate(joint.x * unit, -joint.y * unit, -joint.z * unit);
        poseStack.mulPose(Axis.XP.rotationDegrees(rotation.x));
        poseStack.mulPose(Axis.YP.rotationDegrees(rotation.y));
        poseStack.mulPose(Axis.ZP.rotationDegrees(rotation.z));
        poseStack.translate(offset.x * unit, offset.y * unit, offset.z * unit);
        renderValk(plane, state, part.getId(), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        for (ValkyrieAnimation.Part child : part.getChildren())
            renderValkyriePart(plane, state, child, part.getPosition(), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        poseStack.popPose();
    }

    public void renderValk(DriveableVisual plane, RenderState state, int id, PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green, float blue,
        float alpha, float scale, EnumRenderPass renderPass)
    {
        if (id < 0 || id >= valkyrie.length || valkyrie[id] == null)
            return;
        // Like the legacy renderValk, joints use ordinary TMT rotation order.
        for (ModelRendererTurbo part : valkyrie[id])
        {
            if (part != null)
                part.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass, false);
        }
    }

    @Override
    public void flipAll()
    {
        super.flipAll();
        flip(noseModel);
        flip(leftWingModel);
        flip(rightWingModel);
        flip(topWingModel);
        flip(bayModel);
        flip(tailModel);
        flip(yawFlapModel);
        flip(skidsModel);
        flip(helicopterModeParts);
        flip(planeModeParts);
        flip(pitchFlapLeftModel);
        flip(pitchFlapRightModel);
        flip(pitchFlapLeftWingModel);
        flip(pitchFlapRightWingModel);
        flip(bodyWheelModel);
        flip(tailWheelModel);
        flip(leftWingWheelModel);
        flip(rightWingWheelModel);
        flip(tailDoorOpenModel);
        flip(tailDoorCloseModel);
        flip(rightWingPos1Model);
        flip(rightWingPos2Model);
        flip(leftWingPos1Model);
        flip(leftWingPos2Model);
        flip(hudModel);
        flip(throttleModel);
        flip(fuelIndicatorModel);
        flip(altimeterIndicatorModel1);
        flip(altimeterIndicatorModel2);
        flip(compassIndicatorModel);
        flip(airspeedIndicatorModel);
        flip(turnCoordinatorModel);
        flip(VSIndicatorModel);
        flip(oilIndicatorModel);
        flip(RPMIndicatorModel);
        flip(waterIndicatorModel);
        flip(timeIndicatorModel);
        flip(controlStickModel);
        flip(leftAnimWingFlapModel);
        flip(rightAnimWingFlapModel);
        flip(bodyAnimCoverModel1);
        flip(bodyAnimCoverModel2);
        flip(leftAnimWingModel);
        flip(rightAnimWingModel);
        flip(bodyAnimWheelModel);
        flip(tailAnimWheelModel);
        flip(leftAnimWingWheelModel);
        flip(rightAnimWingWheelModel);
        flip(doorAnimModel);
        flip(valkyrie);
        flip(propellerModels);
        flip(heliMainRotorModels);
        flip(heliTailRotorModels);
    }

    @Override
    public void translateAll(float x, float y, float z)
    {
        super.translateAll(x, y, z);
        translate(noseModel, x, y, z);
        translate(leftWingModel, x, y, z);
        translate(rightWingModel, x, y, z);
        translate(topWingModel, x, y, z);
        translate(bayModel, x, y, z);
        translate(tailModel, x, y, z);
        translate(yawFlapModel, x, y, z);
        translate(skidsModel, x, y, z);
        translate(helicopterModeParts, x, y, z);
        translate(planeModeParts, x, y, z);
        translate(pitchFlapLeftModel, x, y, z);
        translate(pitchFlapRightModel, x, y, z);
        translate(pitchFlapLeftWingModel, x, y, z);
        translate(pitchFlapRightWingModel, x, y, z);
        translate(bodyWheelModel, x, y, z);
        translate(tailWheelModel, x, y, z);
        translate(leftWingWheelModel, x, y, z);
        translate(rightWingWheelModel, x, y, z);
        translate(tailDoorOpenModel, x, y, z);
        translate(tailDoorCloseModel, x, y, z);
        translate(rightWingPos1Model, x, y, z);
        translate(rightWingPos2Model, x, y, z);
        translate(leftWingPos1Model, x, y, z);
        translate(leftWingPos2Model, x, y, z);
        translate(hudModel, x, y, z);
        translate(throttleModel, x, y, z);
        translate(fuelIndicatorModel, x, y, z);
        translate(altimeterIndicatorModel1, x, y, z);
        translate(altimeterIndicatorModel2, x, y, z);
        translate(compassIndicatorModel, x, y, z);
        translate(airspeedIndicatorModel, x, y, z);
        translate(turnCoordinatorModel, x, y, z);
        translate(VSIndicatorModel, x, y, z);
        translate(oilIndicatorModel, x, y, z);
        translate(RPMIndicatorModel, x, y, z);
        translate(waterIndicatorModel, x, y, z);
        translate(timeIndicatorModel, x, y, z);
        translate(controlStickModel, x, y, z);
        translate(leftAnimWingFlapModel, x, y, z);
        translate(rightAnimWingFlapModel, x, y, z);
        translate(bodyAnimCoverModel1, x, y, z);
        translate(bodyAnimCoverModel2, x, y, z);
        translate(leftAnimWingModel, x, y, z);
        translate(rightAnimWingModel, x, y, z);
        translate(bodyAnimWheelModel, x, y, z);
        translate(tailAnimWheelModel, x, y, z);
        translate(leftAnimWingWheelModel, x, y, z);
        translate(rightAnimWingWheelModel, x, y, z);
        translate(doorAnimModel, x, y, z);
        translate(valkyrie, x, y, z);
        translate(propellerModels, x, y, z);
        translate(heliMainRotorModels, x, y, z);
        translate(heliTailRotorModels, x, y, z);

        translateOrigins(heliMainRotorOrigins, x, y, z);
        translateOrigins(heliTailRotorOrigins, x, y, z);
    }

    private static void translateOrigins(Vector3f[] origins, float x, float y, float z)
    {
        if (origins == null)
            return;
        for (Vector3f origin : origins)
        {
            if (origin != null)
            {
                origin.x += x * MODEL_SCALE;
                origin.y += y * MODEL_SCALE;
                origin.z += z * MODEL_SCALE;
            }
        }
    }
}
