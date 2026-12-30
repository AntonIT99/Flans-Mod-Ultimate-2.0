package com.flansmodultimate.client.render.blockentity;

import com.flansmod.client.model.ModelProp;
import com.flansmod.common.vector.Vector3f;
import com.flansmodultimate.client.model.ModelCache;
import com.flansmodultimate.client.render.LegacyTransformApplier;
import com.flansmodultimate.common.block.PropBlock;
import com.flansmodultimate.common.block.entity.PropBlockEntity;
import com.flansmodultimate.common.types.PackBlockType;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.wolffsmod.api.client.model.IModelBase;
import org.jetbrains.annotations.NotNull;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.AABB;

public class PropRenderer implements BlockEntityRenderer<PropBlockEntity>
{
    /** Keeps the animation time small enough for smooth fractions of a tick. */
    private static final long ANIMATION_WRAP_TICKS = 72000L;

    @Override
    public void render(@NotNull PropBlockEntity prop, float partialTick, @NotNull PoseStack poseStack, @NotNull MultiBufferSource buffer, int packedLight, int packedOverlay)
    {
        PackBlockType type = prop.getPackBlockType();
        if (type == null)
            return;
        IModelBase model = ModelCache.getOrLoadTypeModel(type);
        if (model == null)
            return;

        if (model instanceof ModelProp propModel && prop.getLevel() != null)
        {
            propModel.animate((prop.getLevel().getGameTime() + prop.getPhase()) % ANIMATION_WRAP_TICKS + partialTick);
            if (type.getDoor() != PackBlockType.Door.NONE)
                propModel.open(prop.getOpenness(partialTick));
        }

        poseStack.pushPose();
        poseStack.translate(0.5F, 0F, 0.5F);
        poseStack.mulPose(Axis.YP.rotationDegrees(180F - prop.getBlockState().getValue(PropBlock.FACING).toYRot()));
        renderPlaced(model, type, poseStack, buffer, packedLight, OverlayTexture.NO_OVERLAY);
        poseStack.popPose();
    }

    /** Draws the model where its definition places it; the origin is the middle of the block's floor, with the placer looking towards -z. */
    public static void renderPlaced(IModelBase model, PackBlockType type, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay)
    {
        int colour = type.getColour();
        Vector3f offset = type.getModelOffset();
        poseStack.pushPose();
        poseStack.translate(offset.x, offset.y, offset.z);
        poseStack.mulPose(Axis.YP.rotationDegrees(type.getModelRotation()));
        LegacyTransformApplier.renderModel(model, type, type.getTexture(), type.getGlowTexture(), poseStack, buffer, packedLight, packedOverlay, (colour >> 16 & 255) / 255F, (colour >> 8 & 255) / 255F,
            (colour & 255) / 255F, 1F);
        poseStack.popPose();
    }

    /** Keeps props that are much larger than their block visible while the chunk section of that block is not. */
    @Override
    public boolean shouldRenderOffScreen(@NotNull PropBlockEntity prop)
    {
        PackBlockType type = prop.getPackBlockType();
        return type != null && type.isDisableFrustumCulling();
    }

    /** Overrides a NeoForge method on 1.21.1; Forge asks the block entity instead, so there is no annotation. */
    public AABB getRenderBoundingBox(PropBlockEntity prop)
    {
        return prop.getRenderBoundingBox();
    }
}
