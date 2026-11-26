package com.flansmod.client.model;

import com.flansmod.client.tmt.ModelRendererTurbo;
import com.flansmodultimate.client.render.EnumRenderPass;
import com.flansmodultimate.common.driveables.visual.DriveableVisual;
import com.flansmodultimate.common.types.DriveableType;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.jetbrains.annotations.NotNull;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The neutral preview of a vehicle is its hull preview and its turret preview, which impostors picture apart. */
class ModelVehiclePreviewLayersTest
{
    @Test
    void thePreviewIsTheHullAndTheTurret()
    {
        List<String> drawn = new ArrayList<>();
        ModelVehicle model = new ModelVehicle();
        model.bodyModel = new ModelRendererTurbo[]{new Recording(model, "body", drawn)};
        model.leftTrackModel = new ModelRendererTurbo[]{new Recording(model, "track", drawn)};
        model.turretModel = new ModelRendererTurbo[]{new Recording(model, "turret", drawn)};
        model.barrelModel = new ModelRendererTurbo[]{new Recording(model, "barrel", drawn)};
        model.gunModels.put("hullGun", new ModelRendererTurbo[][]{{new Recording(model, "hullGun", drawn)}});

        model.renderHullPreview(null, new PoseStack(), NoOpVertexConsumer.INSTANCE, 0, 0, 1F, 1F, 1F, 1F, 1F, EnumRenderPass.DEFAULT);
        List<String> hull = List.copyOf(drawn);
        drawn.clear();
        model.renderTurretPreview(null, new PoseStack(), NoOpVertexConsumer.INSTANCE, 0, 0, 1F, 1F, 1F, 1F, 1F, EnumRenderPass.DEFAULT);
        List<String> turret = List.copyOf(drawn);
        drawn.clear();
        model.render((DriveableType) null, new PoseStack(), NoOpVertexConsumer.INSTANCE, 0, 0, 1F, 1F, 1F, 1F, 1F, EnumRenderPass.DEFAULT);

        assertEquals(List.of("body", "hullGun", "track"), hull);
        assertEquals(List.of("turret", "barrel"), turret);
        List<String> both = new ArrayList<>(hull);
        both.addAll(turret);
        assertEquals(both, drawn);
    }

    @Test
    void theTurretPreviewKeepsTheTurretsOwnTransform()
    {
        List<String> drawn = new ArrayList<>();
        ModelVehicle model = new ModelVehicle();
        Recording turret = new Recording(model, "turret", drawn);
        model.turretModel = new ModelRendererTurbo[]{turret};
        model.turretScale = new com.flansmod.common.vector.Vector3f(2F, 2F, 2F);
        model.turretTrans = new com.flansmod.common.vector.Vector3f(0F, 1F, 0F);

        model.renderTurretPreview(null, new PoseStack(), NoOpVertexConsumer.INSTANCE, 0, 0, 1F, 1F, 1F, 1F, 1F, EnumRenderPass.DEFAULT);
        assertTrue(new Vector3f(0F, 2F, 0F).equals(turret.pose.transformPosition(new Vector3f()), 1E-6F));
    }

    @Test
    void onlyThePreviewThisClassDrawsIsSplit()
    {
        assertTrue(new ModelVehicle().hasSeparableTurret());
        assertFalse(new ModelVehicle()
        {
            @Override
            public void render(DriveableType driveableType, PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green, float blue,
                float alpha, float scale, EnumRenderPass renderPass)
            {
                // A preview of its own
            }
        }.hasSeparableTurret());
        assertFalse(new ModelVehicle()
        {
            @Override
            public void renderTurret(DriveableVisual driveable, RenderState state, PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red,
                float green, float blue, float alpha, float scale, EnumRenderPass renderPass)
            {
                // A turret turned its own way
            }
        }.hasSeparableTurret());
    }

    private static final class Recording extends ModelRendererTurbo
    {
        private final String name;
        private final List<String> drawn;
        private Matrix4f pose = new Matrix4f();

        private Recording(ModelVehicle model, String name, List<String> drawn)
        {
            super(model, 0, 0);
            this.name = name;
            this.drawn = drawn;
        }

        @Override
        public void render(@NotNull PoseStack stack, @NotNull VertexConsumer vertices, int light, int overlay, float red, float green, float blue, float alpha, float scale, EnumRenderPass renderPass,
            boolean oldRotateOrder)
        {
            pose = new Matrix4f(stack.last().pose());
            drawn.add(name);
        }
    }
}
