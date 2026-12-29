package com.flansmodultimate.client.render.entity;

import com.flansmodultimate.client.model.ModelCache;
import com.flansmodultimate.common.entity.Bullet;
import com.flansmodultimate.common.guns.MissileFlightProfile;
import com.flansmodultimate.common.types.BulletType;
import com.flansmodultimate.common.types.InfoType;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.wolffsmod.api.client.model.IModelBase;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class BulletRenderer extends FlanEntityRenderer<Bullet>
{
    /** A projectile leaves the muzzle or the eye of whoever may be looking on. Until it is this far away, the camera would see the inside of its model. */
    private static final double MIN_CAMERA_DISTANCE = 1.5;
    private static final int FRESH_TICKS = 2;

    public BulletRenderer(EntityRendererProvider.Context ctx)
    {
        super(ctx);
    }

    /** Small, fast projectiles add nothing visible to a shader pack's shadow map. */
    @Override
    public boolean shouldRender(@NotNull Bullet bullet, @NotNull Frustum frustum, double cameraX, double cameraY, double cameraZ)
    {
        return outsideShadowPass() && super.shouldRender(bullet, frustum, cameraX, cameraY, cameraZ);
    }

    @Override
    public void render(@NotNull Bullet bullet, float entityYaw, float partialTicks, @NotNull PoseStack poseStack, @NotNull MultiBufferSource buffer, int packedLight)
    {
        Vec3 muzzleOffset = bullet.muzzleOffset(partialTicks);
        if (isLeavingCamera(bullet, bullet.getPosition(partialTicks).add(muzzleOffset)))
            return;

        poseStack.pushPose();
        poseStack.translate(muzzleOffset.x, muzzleOffset.y, muzzleOffset.z);

        float yaw = Mth.lerp(partialTicks, bullet.yRotO, bullet.getYRot());
        float pitch = Mth.lerp(partialTicks, bullet.xRotO, bullet.getXRot());

        poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(90.0F - pitch));
        BulletType type = bullet.getConfigType();
        if (MissileFlightProfile.shouldTwirl(type, bullet.hasLockOnTarget()))
            poseStack.mulPose(Axis.YP.rotationDegrees(MissileFlightProfile.twirlDegrees(bullet.tickCount + partialTicks, type.getMissileTwirlSpeed(), type.getMissileTwirlWobble())));

        super.render(bullet, entityYaw, partialTicks, poseStack, buffer, bullet.getConfigType().isHasLight() ? LightTexture.FULL_BRIGHT : packedLight);

        poseStack.popPose();
    }

    private boolean isLeavingCamera(Bullet bullet, Vec3 position)
    {
        return bullet.tickCount < FRESH_TICKS
            && position.distanceToSqr(entityRenderDispatcher.camera.getPosition()) < MIN_CAMERA_DISTANCE * MIN_CAMERA_DISTANCE;
    }

    /** A drone that has let its submunition go, and alternate rounds of a mixed belt, use the models the ammunition names for them. */
    @Override
    @Nullable
    protected IModelBase getModel(@NotNull Bullet bullet, @NotNull InfoType type)
    {
        if (bullet.isDroneDropped())
        {
            IModelBase dropped = ModelCache.getOrLoadDroppedBulletModel(bullet.getConfigType());
            if (dropped != null)
                return dropped;
        }
        if (bullet.isAlternateRound())
        {
            IModelBase alternate = ModelCache.getOrLoadAlternateBulletModel(bullet.getConfigType());
            if (alternate != null)
                return alternate;
        }
        return super.getModel(bullet, type);
    }

    /** Alternate rounds of a mixed belt use the ammunition's {@code AlternateTexture} when it names one. */
    @Override
    @NotNull
    public ResourceLocation getTextureLocation(@NotNull Bullet bullet)
    {
        if (bullet.isAlternateRound() && bullet.getConfigType() != null && bullet.getConfigType().getAlternateTexture() != null)
            return bullet.getConfigType().getAlternateTexture();
        return super.getTextureLocation(bullet);
    }
}
