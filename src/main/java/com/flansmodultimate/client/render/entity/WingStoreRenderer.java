package com.flansmodultimate.client.render.entity;

import com.wolffsmod.api.client.model.IModelBase;
import com.flansmodultimate.client.model.ModelCache;
import com.flansmodultimate.client.render.LegacyTransformApplier;
import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.entity.Plane;
import com.flansmodultimate.common.types.BulletType;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.PlaneType;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Labjac {@code missileVisible}: the round an aircraft has loaded, drawn under each intact wing. The packs placed it by eye
 * in the fork's frame, so its transforms are replayed exactly: from the airframe's attitude, before the model's own scale,
 * turned a quarter about the vertical and a degree about the long axis, then offset by {@code missileWingSpan} to either side,
 * {@code missileForward} and the negated {@code missileElevation}, in blocks.
 */
final class WingStoreRenderer
{
    private WingStoreRenderer()
    {}

    /** Draws the stores in the airframe's frame, as the driveable renderer has it before the model transform. */
    static void render(Plane plane, PoseStack poseStack, MultiBufferSource buffer, int packedLight)
    {
        PlaneType type = plane.getPlaneType();
        if (type == null || !type.isMissileVisible())
            return;
        String store = plane.getWingStore();
        if (store.isEmpty() || !(InfoType.getInfoType(store) instanceof BulletType bullet))
            return;
        IModelBase model = ModelCache.getOrLoadTypeModel(bullet);
        if (model == null)
            return;
        ResourceLocation texture = bullet.getTexture();
        float red = (bullet.getColour() >> 16 & 255) / 255F;
        float green = (bullet.getColour() >> 8 & 255) / 255F;
        float blue = (bullet.getColour() & 255) / 255F;
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(-90F));
        poseStack.mulPose(Axis.XP.rotationDegrees(1F));
        for (int side = 1; side >= -1; side -= 2)
        {
            if (!plane.isPartIntact(side > 0 ? EnumDriveablePart.LEFT_WING : EnumDriveablePart.RIGHT_WING))
                continue;
            poseStack.pushPose();
            poseStack.translate(side * type.getMissileWingSpan(), type.getMissileForward(), -type.getMissileElevation());
            LegacyTransformApplier.renderModel(model, bullet, texture, poseStack, buffer, packedLight, OverlayTexture.NO_OVERLAY, red, green, blue, 1F);
            poseStack.popPose();
        }
        poseStack.popPose();
    }
}
