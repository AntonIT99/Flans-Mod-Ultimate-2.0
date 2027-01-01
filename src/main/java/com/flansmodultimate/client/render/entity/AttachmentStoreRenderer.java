package com.flansmodultimate.client.render.entity;

import com.wolffsmod.api.client.model.IModelBase;
import com.flansmod.common.vector.Vector3f;
import com.flansmodultimate.client.model.ModelCache;
import com.flansmodultimate.client.render.LegacyTransformApplier;
import com.flansmodultimate.common.driveables.DriveableData;
import com.flansmodultimate.common.driveables.EnumWeaponType;
import com.flansmodultimate.common.driveables.attachments.MountedAttachments;
import com.flansmodultimate.common.driveables.weapons.ShootPoint;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.Plane;
import com.flansmodultimate.common.item.ShootableItem;
import com.flansmodultimate.common.types.BulletType;
import com.flansmodultimate.common.types.DriveableType;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;

/**
 * Draws the bombs and rockets loaded into the racks and launchers of attachments, each with its own model at the point it leaves
 * from, until it is gone.
 */
final class AttachmentStoreRenderer
{
    private AttachmentStoreRenderer()
    {}

    /** Draws the stores in the frame of the driveable's model, before its own scale. */
    static void render(Driveable driveable, DriveableType type, PoseStack poseStack, MultiBufferSource buffer, int packedLight)
    {
        DriveableData data = driveable.getDriveableData();
        MountedAttachments attachments = driveable.getMountedAttachments();
        if (data == null || attachments.types().isEmpty())
            return;
        for (int bank = 0; bank < 2; bank++)
        {
            if (type.weaponType(bank == 1) == EnumWeaponType.GUN)
                continue;
            for (ShootPoint point : type.shootPoints(bank == 1))
            {
                int slot = type.getAmmoSlot(point);
                if (!point.needsAttachment() || slot < 0 || !attachments.brings(point) || !driveable.isPartIntact(point.getRootPos().getPart())
                    || !(data.getAmmo(slot).getItem() instanceof ShootableItem item) || !(item.getConfigType() instanceof BulletType store))
                    continue;
                renderStore(store, point, driveable instanceof Plane, poseStack, buffer, packedLight);
            }
        }
    }

    private static void renderStore(BulletType store, ShootPoint point, boolean plane, PoseStack poseStack, MultiBufferSource buffer, int packedLight)
    {
        IModelBase model = ModelCache.getOrLoadTypeModel(store);
        if (model == null)
            return;
        Vector3f root = point.getRootPos().getPosition();
        Vector3f offset = point.getOffPos();
        // The model of an aircraft faces the other way than the coordinates of its definition.
        float facing = plane ? -1F : 1F;
        poseStack.pushPose();
        poseStack.translate(facing * (root.x + offset.x), root.y + offset.y, root.z + offset.z);
        // A projectile's model points up; lay it along the driveable with the side down that it flies with.
        poseStack.mulPose(Axis.ZP.rotationDegrees(-90F * facing));
        poseStack.mulPose(Axis.YP.rotationDegrees(90F * facing));
        LegacyTransformApplier.renderModel(model, store, store.getTexture(), poseStack, buffer, packedLight, OverlayTexture.NO_OVERLAY, (store.getColour() >> 16 & 255) / 255F,
            (store.getColour() >> 8 & 255) / 255F, (store.getColour() & 255) / 255F, 1F);
        poseStack.popPose();
    }
}
