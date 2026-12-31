package com.flansmodultimate.client.render.entity;

import com.flansmodultimate.common.entity.Grenade;
import com.flansmodultimate.common.entity.geometry.EmplacementFrame;
import com.flansmodultimate.common.types.GrenadeType;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import org.jetbrains.annotations.NotNull;
import org.joml.Matrix3f;
import org.joml.Quaternionf;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public class GrenadeRenderer extends FlanEntityRenderer<Grenade>
{
    public GrenadeRenderer(EntityRendererProvider.Context ctx)
    {
        super(ctx);
    }

    /** Small projectiles add nothing visible to a shader pack's shadow map. */
    @Override
    public boolean shouldRender(@NotNull Grenade grenade, @NotNull Frustum frustum, double cameraX, double cameraY, double cameraZ)
    {
        return outsideShadowPass() && super.shouldRender(grenade, frustum, cameraX, cameraY, cameraZ);
    }

    @Override
    @NotNull
    public ResourceLocation getTextureLocation(@NotNull Grenade grenade)
    {
        GrenadeType type = grenade.getConfigType();
        return type == null ? super.getTextureLocation(grenade) : type.getPaintjob(grenade.getPaintjobId()).getTexture();
    }

    @Override
    public void render(@NotNull Grenade grenade, float entityYaw, float partialTicks, @NotNull PoseStack poseStack, @NotNull MultiBufferSource buffer, int packedLight)
    {
        poseStack.pushPose();

        if (grenade.isStuck())
        {
            EmplacementFrame frame = grenade.attachmentFrame();
            if (frame != EmplacementFrame.TERRAIN)
            {
                Matrix3f basis = new Matrix3f(frame.worldDirection(new Vec3(1, 0, 0)).toVector3f(), frame.worldDirection(new Vec3(0, 1, 0)).toVector3f(), frame.worldDirection(new Vec3(0, 0, 1)).toVector3f());
                poseStack.mulPose(new Quaternionf().setFromNormalized(basis));
            }
            poseStack.mulPose(Axis.YP.rotationDegrees(180F - grenade.getAxes().getYaw()));
            poseStack.mulPose(Axis.ZP.rotationDegrees(grenade.getAxes().getPitch()));
            poseStack.mulPose(Axis.XP.rotationDegrees(grenade.getAxes().getRoll()));
        }
        else
        {
            float dYaw = Mth.wrapDegrees(grenade.getAxes().getYaw() - grenade.yRotO);
            float dPitch = Mth.wrapDegrees(grenade.getAxes().getPitch() - grenade.xRotO);
            float dRoll = Mth.wrapDegrees(grenade.getAxes().getRoll() - grenade.getPrevRotationRoll());

            float yaw = 180F - (grenade.yRotO + dYaw * partialTicks);
            float pitch = grenade.xRotO + dPitch * partialTicks;
            float roll = grenade.getPrevRotationRoll() + dRoll * partialTicks;

            poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
            poseStack.mulPose(Axis.ZP.rotationDegrees(pitch));
            poseStack.mulPose(Axis.XP.rotationDegrees(roll));
        }

        super.render(grenade, entityYaw, partialTicks, poseStack, buffer, grenade.getConfigType().isHasLight() ? LightTexture.FULL_BRIGHT : packedLight);

        poseStack.popPose();
    }
}
