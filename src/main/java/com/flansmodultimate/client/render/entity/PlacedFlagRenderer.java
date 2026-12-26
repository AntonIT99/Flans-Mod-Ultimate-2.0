package com.flansmodultimate.client.render.entity;

import com.flansmod.client.model.GunAnimations;
import com.flansmod.client.model.ModelGun;
import com.flansmodultimate.client.model.ModelCache;
import com.flansmodultimate.client.model.ModelPreloader;
import com.flansmodultimate.client.render.item.GunItemRenderer;
import com.flansmodultimate.common.entity.PlacedFlag;
import com.flansmodultimate.common.types.GunType;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import org.jetbrains.annotations.NotNull;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;

/** Draws a placed flag with the gun model it has in the hand, upright on the ground or leaning out from a wall. */
public class PlacedFlagRenderer extends EntityRenderer<PlacedFlag>
{
    private static final float WALL_TILT = 45F;
    /** Flag models draw their two units wide pole beside the origin. */
    private static final float POLE_CENTRE = 1F;
    private static final float MODEL_UNIT = 1F / 16F;

    private final GunAnimations still = new GunAnimations();

    public PlacedFlagRenderer(EntityRendererProvider.Context ctx)
    {
        super(ctx);
    }

    @Override
    public void render(@NotNull PlacedFlag flag, float entityYaw, float partialTicks, @NotNull PoseStack poseStack, @NotNull MultiBufferSource buffer, int packedLight)
    {
        GunType type = flag.getGunType();
        if (type != null && !ModelPreloader.isLoadPending(type) && ModelCache.getOrLoadTypeModel(type) instanceof ModelGun model)
        {
            float unit = MODEL_UNIT * type.getModelScale();
            poseStack.pushPose();
            // From here +Z points where the cloth does
            poseStack.mulPose(Axis.YP.rotationDegrees(-flag.getYRot()));
            if (flag.isOnWall())
            {
                poseStack.translate(0F, 0F, -PlacedFlag.WALL_OFFSET);
                poseStack.mulPose(Axis.XP.rotationDegrees(WALL_TILT));
            }
            // Gun models spread the cloth towards -Z
            poseStack.mulPose(Axis.YP.rotationDegrees(180F));
            poseStack.translate(-POLE_CENTRE * unit, type.getPlaceableFootDepth() * unit, 0F);
            GunItemRenderer.renderEmbedded(model, flag.getStack(), still, poseStack, buffer, packedLight, OverlayTexture.NO_OVERLAY);
            poseStack.popPose();
        }
        super.render(flag, entityYaw, partialTicks, poseStack, buffer, packedLight);
    }

    @Override
    @NotNull
    public ResourceLocation getTextureLocation(@NotNull PlacedFlag flag)
    {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
