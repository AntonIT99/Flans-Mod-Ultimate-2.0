package com.flansmodultimate.client.render.entity;

import com.flansmod.client.model.ModelGun;
import com.flansmodultimate.client.model.ItemIconAtlas;
import com.flansmodultimate.client.model.ModelCache;
import com.flansmodultimate.client.render.LegacyTransformApplier;
import com.flansmodultimate.client.render.effects.HeldBlades;
import com.flansmodultimate.client.render.item.GripHeldFrames;
import com.flansmodultimate.client.render.item.GunItemRenderer;
import com.flansmodultimate.common.entity.ThrownGun;
import com.flansmodultimate.common.item.ShootableItem;
import com.flansmodultimate.common.types.GunType;
import com.flansmodultimate.common.types.ShootableType;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.wolffsmod.api.client.model.IModelBase;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Draws a thrown weapon tip first: with its model when that gives a {@code tipHeight}, otherwise with
 * its flat item sprite. Handheld sprites are drawn from the bottom-left corner to the top-right one,
 * so the sprite is turned 45 degrees to lie along the flight path. {@code ModelScale} sets its length:
 * a scale of 1 spans one block edge.
 */
public class ThrownGunRenderer extends EntityRenderer<ThrownGun>
{
    /** How far behind the entity the sprite's centre sits, in sprite widths, so only the tip sinks into a block */
    private static final float SPRITE_SETBACK = 0.5F;

    private final ItemRenderer itemRenderer;

    public ThrownGunRenderer(EntityRendererProvider.Context ctx)
    {
        super(ctx);
        itemRenderer = ctx.getItemRenderer();
    }

    /** A flat sprite adds nothing visible to a shader pack's shadow map; a model casts its shadow there. */
    @Override
    public boolean shouldRender(@NotNull ThrownGun entity, @NotNull Frustum frustum, double cameraX, double cameraY, double cameraZ)
    {
        return (FlanEntityRenderer.outsideShadowPass() || getThrownModel(entity.getGunType()) != null || entity.getWeapon().getItem() instanceof ShootableItem) && super.shouldRender(entity, frustum, cameraX, cameraY, cameraZ);
    }

    @Override
    public void render(@NotNull ThrownGun entity, float entityYaw, float partialTicks, @NotNull PoseStack poseStack, @NotNull MultiBufferSource buffer, int packedLight)
    {
        ItemStack weapon = entity.getWeapon();
        if (!weapon.isEmpty())
        {
            GunType gunType = entity.getGunType();
            float scale = gunType != null ? gunType.getModelScale() : 1F;

            poseStack.pushPose();
            // After these two rotations +X points along the flight path, as for arrows and tridents
            poseStack.mulPose(Axis.YP.rotationDegrees(Mth.lerp(partialTicks, entity.yRotO, entity.getYRot()) - 90F));
            poseStack.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(partialTicks, entity.xRotO, entity.getXRot())));
            ModelGun model = getThrownModel(gunType);
            if (model != null)
            {
                GripHeldFrames.flight(poseStack, HeldBlades.of(model, weapon).tipHeight() / 16F * scale);
                GunItemRenderer.renderEmbedded(model, weapon, null, poseStack, buffer, packedLight, OverlayTexture.NO_OVERLAY);
            }
            else if (!renderRound(weapon, poseStack, buffer, packedLight))
            {
                renderSprite(entity, weapon, scale, poseStack, buffer, packedLight);
            }
            poseStack.popPose();
        }

        super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
    }

    /** Draws a spent arrow as it flew: ammunition models point along Y. */
    private static boolean renderRound(ItemStack weapon, PoseStack poseStack, MultiBufferSource buffer, int packedLight)
    {
        if (!(weapon.getItem() instanceof ShootableItem round))
            return false;
        ShootableType type = round.getConfigType();
        IModelBase model = ModelCache.getOrLoadTypeModel(type);
        if (model == null)
            return false;
        poseStack.mulPose(Axis.ZP.rotationDegrees(-90F));
        int colour = type.getColour();
        LegacyTransformApplier.renderModel(model, type, type.getTexture(), poseStack, buffer, packedLight, OverlayTexture.NO_OVERLAY, (colour >> 16 & 255) / 255F, (colour >> 8 & 255) / 255F,
            (colour & 255) / 255F, 1F);
        return true;
    }

    private void renderSprite(ThrownGun entity, ItemStack weapon, float scale, PoseStack poseStack, MultiBufferSource buffer, int packedLight)
    {
        poseStack.translate(-SPRITE_SETBACK * scale, 0F, 0F);
        poseStack.mulPose(Axis.ZP.rotationDegrees(-45F));
        // Flat items are always a sixteenth of a block thick; thin HD sprites to their own pixel size
        int spriteWidth = ItemIconAtlas.iconWidth(itemRenderer.getModel(weapon, entity.level(), null, entity.getId()));
        poseStack.scale(scale, scale, scale * Math.min(1F, 16F / Math.max(1, spriteWidth)));
        itemRenderer.renderStatic(weapon, ItemDisplayContext.NONE, packedLight, OverlayTexture.NO_OVERLAY, poseStack, buffer, entity.level(), entity.getId());
    }

    /** The model a weapon of this type flies with, or {@code null} when it only has its flat sprite. */
    @Nullable
    private static ModelGun getThrownModel(@Nullable GunType gunType)
    {
        return gunType != null && ModelCache.getOrLoadTypeModel(gunType) instanceof ModelGun model && model.getTipHeight() > 0F ? model : null;
    }

    @Override
    @NotNull
    public ResourceLocation getTextureLocation(@NotNull ThrownGun entity)
    {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
