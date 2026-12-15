package com.flansmod.client.model;

import com.flansmodultimate.client.model.legacy.LegacyAdvancedModelLoader;
import com.flansmodultimate.client.model.legacy.LegacyMeshModel;
import com.flansmodultimate.client.model.legacy.LegacyMeshRenderer;
import com.flansmodultimate.client.model.legacy.LegacyModelCustom;
import com.flansmodultimate.client.model.legacy.LegacyObjModel;
import com.flansmodultimate.client.model.legacy.LegacyResourceLocation;
import com.flansmodultimate.common.driveables.visual.DriveableVisual;
import com.flansmodultimate.common.types.VehicleType;
import com.mojang.blaze3d.vertex.PoseStack;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.Entity;

import java.util.Random;

/**
 * The vehicle model base of the Soviet Flan's Mod (1.7.10 r12), which the D33 car packs build on. A car is a
 * Wavefront mesh that its subclass draws group by group with its own texture binds and colours; this class places
 * the steering wheel, the speedometer needle and the four wheels, and paints the body in the vehicle's colour.
 */
@SuppressWarnings({"unused", "java:S116", "java:S1104", "java:S1186"}) // Field names, public fields and empty hooks the D33 bytecode uses
public class SovietModelVehicle extends ModelVehicle implements LegacyMeshModel
{
    private static final String MODEL_ROOT = "minecraft:d33vaz/textures/model/";
    private static final float PI = (float) Math.PI;

    public LegacyResourceLocation steer;
    public LegacyResourceLocation lrctire = new LegacyResourceLocation(MODEL_ROOT + "lrctire.png");
    public LegacyResourceLocation wheel_vaz_shtamp = new LegacyResourceLocation(MODEL_ROOT + "wheel_vaz_shtamp.png");
    public LegacyResourceLocation lrcdisk = new LegacyResourceLocation(MODEL_ROOT + "lrcdisk.png");
    public LegacyResourceLocation color = new LegacyResourceLocation(MODEL_ROOT + "paint.png");
    public LegacyResourceLocation statusdisk = new LegacyResourceLocation(MODEL_ROOT + "statusdisk.png");
    public LegacyResourceLocation status_tyre = new LegacyResourceLocation(MODEL_ROOT + "status_tyre.png");
    public LegacyResourceLocation kolesa = new LegacyResourceLocation(MODEL_ROOT + "d33wheels.obj");
    public LegacyModelCustom model;
    public boolean ismqo;
    public float vet;
    /** The wheel disk texture; the Soviet mod let players change it per vehicle. */
    public LegacyResourceLocation disk_texture = statusdisk;
    public LegacyResourceLocation disk_model1 = new LegacyResourceLocation(MODEL_ROOT + "disk/statusdisk_5rect.obj");
    public LegacyModelCustom wheelinhand = new ModelWrapperDisplayList((LegacyObjModel) LegacyAdvancedModelLoader.loadModel(disk_model1));
    private final LegacyModelCustom d33wheels = new ModelWrapperDisplayList((LegacyObjModel) LegacyAdvancedModelLoader.loadModel(kolesa));
    public LegacyModelCustom d33wheel = LegacyAdvancedModelLoader.loadModel(disk_model1);
    public float steerX;
    public float steerY;
    public float steerZ;
    public float steerR;
    public float wheelX;
    public float wheelX1;
    public float wheelY;
    public float wheelZ;
    public float wheelZ1;
    public float maxSpedoAngle;
    public boolean elSpedo;
    protected String s = "0";
    protected int mSpeed;

    public void renderColoredParts()
    {}

    public void renderTexturedParts()
    {}

    public void frontWheelsStuff()
    {}

    public void renderWheels()
    {}

    public void renderSteer()
    {
        if (model != null)
            model.renderPart("steer");
    }

    public void renderSpedo()
    {}

    public void pre()
    {}

    @Override
    public void renderMeshes(@Nullable DriveableVisual driveable, RenderState state, PoseStack poseStack)
    {
        if (!LegacyMeshRenderer.isActive() || model == null)
            return;
        boolean rotateWheels = driveable != null && driveable.getConfigType() instanceof VehicleType vehicleType && vehicleType.isRotateWheels();
        float throttle = state.throttle();
        float wheelsYaw = state.steeringAngle();
        float spin = rotateWheels ? -state.wheelAngle() * 180F : 0F;

        LegacyMeshRenderer.color(1F, 1F, 1F, 1F);
        LegacyMeshRenderer.pushMatrix();
        LegacyMeshRenderer.scale(0.015F, 0.015F, 0.015F);
        LegacyMeshRenderer.rotate(-90F, 0F, 1F, 0F);
        LegacyMeshRenderer.translate(0F, -40F, 0F);
        pre();
        renderSpeedometer(throttle);
        renderSteeringWheel(wheelsYaw);

        // Front wheels turn with the steering; the right one is mirrored.
        LegacyMeshRenderer.pushMatrix();
        LegacyMeshRenderer.translate(-wheelX, wheelY, wheelZ);
        LegacyMeshRenderer.rotate(-wheelsYaw * PI + PI, 0F, 1F, 0F);
        frontWheelsStuff();
        LegacyMeshRenderer.rotate(spin, 1F, 0F, 0F);
        LegacyMeshRenderer.rotate(90F, 0F, 1F, 0F);
        renderWheel();
        LegacyMeshRenderer.popMatrix();

        LegacyMeshRenderer.pushMatrix();
        LegacyMeshRenderer.translate(wheelX, wheelY, wheelZ);
        LegacyMeshRenderer.rotate(-wheelsYaw * PI + PI, 0F, 1F, 0F);
        LegacyMeshRenderer.rotate(-180F, 0F, 1F, 0F);
        LegacyMeshRenderer.rotate(-180F, 1F, 0F, 0F);
        frontWheelsStuff();
        LegacyMeshRenderer.rotate(180F, 1F, 0F, 0F);
        LegacyMeshRenderer.rotate(180F, 0F, 1F, 0F);
        LegacyMeshRenderer.rotate(spin, 1F, 0F, 0F);
        LegacyMeshRenderer.rotate(-90F, 0F, 1F, 0F);
        renderWheel();
        LegacyMeshRenderer.popMatrix();

        renderBackWheel(-wheelX1, spin, 90F);
        renderBackWheel(wheelX1, spin, -90F);

        float[] paint = paint(driveable);
        LegacyMeshRenderer.color(paint[0], paint[1], paint[2], 1F);
        LegacyMeshRenderer.bindTexture(color);
        renderColoredParts();
        LegacyMeshRenderer.color(1F, 1F, 1F, 1F);
        renderTexturedParts();
        LegacyMeshRenderer.popMatrix();
    }

    private void renderSpeedometer(float throttle)
    {
        if (elSpedo)
        {
            s = Integer.toString((int) (throttle > 0F ? throttle * mSpeed : throttle * -49F));
            renderSpedo();
        }
        if (!ismqo && !elSpedo)
        {
            LegacyMeshRenderer.pushMatrix();
            renderSpedo();
            if (throttle > 0F)
                LegacyMeshRenderer.rotate(-throttle * maxSpedoAngle, 0F, 0F, 1F);
            model.renderPart("spedo");
            LegacyMeshRenderer.popMatrix();
        }
        else
        {
            vet = throttle;
            renderSpedo();
        }
    }

    private void renderSteeringWheel(float wheelsYaw)
    {
        LegacyMeshRenderer.pushMatrix();
        LegacyMeshRenderer.translate(steerX, steerY, steerZ);
        LegacyMeshRenderer.rotate(steerR, 1F, 0F, 0F);
        LegacyMeshRenderer.rotate(wheelsYaw * PI * -15F, 0F, 0F, 1F);
        if (ismqo)
        {
            LegacyMeshRenderer.rotate(-steerR, 1F, 0F, 0F);
            LegacyMeshRenderer.translate(-steerX, -steerY, -steerZ);
        }
        if (steer != null)
            LegacyMeshRenderer.bindTexture(steer);
        renderSteer();
        LegacyMeshRenderer.popMatrix();
    }

    private void renderBackWheel(float x, float spin, float facing)
    {
        LegacyMeshRenderer.pushMatrix();
        LegacyMeshRenderer.translate(x, wheelY, wheelZ1);
        LegacyMeshRenderer.rotate(spin, 1F, 0F, 0F);
        LegacyMeshRenderer.rotate(facing, 0F, 1F, 0F);
        renderWheel();
        LegacyMeshRenderer.popMatrix();
    }

    /** One tyre and disk, at the wheel's pose. */
    private void renderWheel()
    {
        LegacyMeshRenderer.scale(5F, 5F, 5F);
        renderWheels();
        LegacyMeshRenderer.bindTexture(status_tyre);
        d33wheels.renderPart("status_tyre");
        LegacyMeshRenderer.bindTexture(disk_texture);
        (d33wheel != null ? d33wheel : wheelinhand).renderAll();
    }

    /**
     * The body colour. The Soviet mod rolled a random paint for every new vehicle and saved it; it is rolled from the
     * entity's UUID here, so every player sees the same colour. Previews are grey, as they were.
     */
    private static float[] paint(@Nullable DriveableVisual driveable)
    {
        if (!(driveable instanceof Entity entity))
            return new float[] {0.5F, 0.5F, 0.5F};
        Random random = new Random(entity.getUUID().getMostSignificantBits() ^ entity.getUUID().getLeastSignificantBits());
        return new float[] {random.nextFloat(), random.nextFloat(), random.nextFloat()};
    }
}
