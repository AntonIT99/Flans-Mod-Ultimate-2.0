package com.flansmodultimate.platform.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.jetbrains.annotations.NotNull;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.LivingEntity;

/** An armour model that brings its own textures and render types instead of drawing into the buffer it is handed. */
public abstract class SelfDrawnArmorModel extends HumanoidModel<LivingEntity>
{
    protected SelfDrawnArmorModel(ModelPart root)
    {
        super(root);
    }

    /** Draws the piece in the pose this model has. */
    protected abstract void draw(PoseStack poseStack, int packedLight, int packedOverlay);

    // The signature is the one the game calls.
    @SuppressWarnings("java:S107")
    @Override
    public final void renderToBuffer(@NotNull PoseStack poseStack, @NotNull VertexConsumer unused, int packedLight, int packedOverlay, float red, float green, float blue, float alpha)
    {
        draw(poseStack, packedLight, packedOverlay);
    }
}
