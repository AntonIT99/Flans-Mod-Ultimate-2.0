package com.flansmod.client.model;

import com.flansmod.client.tmt.ModelRendererTurbo;
import com.flansmod.common.vector.Vector3f;
import com.flansmodultimate.client.render.EnumRenderPass;
import com.flansmodultimate.common.types.MechaType;
import com.flansmodultimate.platform.render.TestVertexSink;
import com.mojang.blaze3d.vertex.PoseStack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Arm meshes that reach outwards from the shoulder, as on the Siegfried, end up inside the torso if the arms swap sides. */
class ModelMechaArmTest
{
    private static final float SHOULDER = 7.5F;

    @ParameterizedTest
    @ValueSource(floats = {1F, 2F})
    void armsStandOutsideTheShoulderTheyAreAuthoredAt(float modelScale)
    {
        ModelMecha model = new ModelMecha();
        // Authored with the left side at positive Z, which flipAll() turns to the negative side the arm origins use.
        model.leftArmModel = new ModelRendererTurbo[] {box(model, 16)};
        model.rightArmModel = new ModelRendererTurbo[] {box(model, -32)};
        model.leftHandModel = new ModelRendererTurbo[] {box(model, 16)};
        model.flipAll();
        MechaType type = type(modelScale);

        Bounds arms = render(model, type);
        assertEquals(-SHOULDER / modelScale - 2F, arms.minZ, 1E-4F, "The left arm reaches out to the left");
        assertEquals(SHOULDER / modelScale + 2F, arms.maxZ, 1E-4F, "The right arm reaches out to the right");
        assertTrue(arms.innermostZ >= SHOULDER / modelScale + 1F - 1E-4F, "Nothing of the arms reaches in from the shoulders");
    }

    @Test
    void handModifiersMoveTheHandInTheSameFrameAsTheArm()
    {
        ModelMecha model = new ModelMecha();
        model.leftHandModel = new ModelRendererTurbo[] {box(model, 16)};
        model.flipAll();
        MechaType type = type(1F);
        when(type.getLeftHandModifier()).thenReturn(new Vector3f(0F, 0F, -3F));

        assertEquals(-SHOULDER - 3F - 2F, render(model, type).minZ, 1E-4F);
    }

    private static MechaType type(float modelScale)
    {
        MechaType type = mock(MechaType.class);
        when(type.getModelScale()).thenReturn(modelScale);
        when(type.getLeftArmOrigin()).thenReturn(new Vector3f(0F, 10F, -SHOULDER));
        when(type.getRightArmOrigin()).thenReturn(new Vector3f(0F, 10F, SHOULDER));
        return type;
    }

    private static ModelRendererTurbo box(ModelMecha model, int z)
    {
        ModelRendererTurbo part = new ModelRendererTurbo(model, 0, 0, 64, 64);
        part.addBox(-8F, 0F, z, 16, 16, 16);
        return part;
    }

    private static Bounds render(ModelMecha model, MechaType type)
    {
        Bounds bounds = new Bounds();
        model.render(type, new PoseStack(), bounds, 0, 0, 1F, 1F, 1F, 1F, 1F, EnumRenderPass.DEFAULT);
        assertTrue(Float.isFinite(bounds.innermostZ), "Nothing was drawn");
        return bounds;
    }

    private static final class Bounds extends TestVertexSink
    {
        private float minZ = Float.POSITIVE_INFINITY;
        private float maxZ = Float.NEGATIVE_INFINITY;
        private float innermostZ = Float.POSITIVE_INFINITY;

        // One argument per vertex attribute, as TestVertexSink#accept.
        @SuppressWarnings("java:S107")
        @Override
        protected void accept(float x, float y, float z, float red, float green, float blue, float alpha, float u, float v, int overlay, int light, float normalX, float normalY, float normalZ)
        {
            minZ = Math.min(minZ, z);
            maxZ = Math.max(maxZ, z);
            innermostZ = Math.min(innermostZ, Math.abs(z));
        }
    }
}
