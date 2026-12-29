package com.flansmodultimate.client.render.entity;

import com.flansmod.client.model.ModelGun;
import com.flansmodultimate.client.model.ModelCache;
import com.flansmodultimate.client.render.effects.HeldBlades;
import com.flansmodultimate.client.render.item.GripHeldFrames;
import com.flansmodultimate.client.render.item.GunItemRenderer;
import com.flansmodultimate.common.entity.ThrownSaber;
import com.flansmodultimate.common.item.GunItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** Draws a thrown blade lying flat in the air and spinning around the lower part of its weapon, a staff around its middle. */
public class ThrownSaberRenderer extends EntityRenderer<ThrownSaber>
{
    /** Blocks from the middle of the spin to the tip of a weapon without a model */
    private static final float SPRITE_REACH = 0.7F;
    /** Share of the length between the grip and the tip that lies ahead of the middle of the spin */
    private static final float AHEAD = 0.7F;
    private static final float TILT = 9F;

    private final ItemRenderer itemRenderer;

    public ThrownSaberRenderer(EntityRendererProvider.Context context)
    {
        super(context);
        itemRenderer = context.getItemRenderer();
    }

    @Nullable
    private static ModelGun getModel(ItemStack weapon)
    {
        return weapon.getItem() instanceof GunItem gun && ModelCache.getOrLoadTypeModel(gun.getConfigType()) instanceof ModelGun model && model.getTipHeight() > 0F ? model : null;
    }

    private static float length(ModelGun model, ItemStack weapon)
    {
        return HeldBlades.of(model, weapon).tipHeight() / 16F * model.getType().getModelScale();
    }

    /** Whether the weapon has a blade at either end. */
    public static boolean isStaff(ItemStack weapon)
    {
        ModelGun model = getModel(weapon);
        return model != null && HeldBlades.of(model, weapon).staff();
    }

    /** @return the blocks from the middle of the spin to the tip of the blade */
    public static float reach(ItemStack weapon)
    {
        ModelGun model = getModel(weapon);
        if (model == null)
            return SPRITE_REACH;
        return length(model, weapon) * (HeldBlades.of(model, weapon).staff() ? 1F : AHEAD);
    }

    @Override
    public void render(@NotNull ThrownSaber entity, float entityYaw, float partialTicks, @NotNull PoseStack poseStack, @NotNull MultiBufferSource buffer, int packedLight)
    {
        ItemStack weapon = entity.getWeapon();
        if (!weapon.isEmpty())
        {
            poseStack.pushPose();
            poseStack.translate(0F, entity.getBbHeight() * 0.5F, 0F);
            poseStack.mulPose(Axis.ZP.rotationDegrees(TILT));
            poseStack.mulPose(Axis.YP.rotation(entity.getSpin(partialTicks)));
            ModelGun model = getModel(weapon);
            if (model != null)
            {
                // The flight frame has the tip where it is drawn, with the weapon behind it.
                poseStack.translate(reach(weapon), 0F, 0F);
                GripHeldFrames.flight(poseStack, length(model, weapon));
                GunItemRenderer.renderEmbedded(model, weapon, null, poseStack, buffer, packedLight, OverlayTexture.NO_OVERLAY);
            }
            else
            {
                poseStack.mulPose(Axis.XP.rotationDegrees(90F));
                itemRenderer.renderStatic(weapon, ItemDisplayContext.NONE, packedLight, OverlayTexture.NO_OVERLAY, poseStack, buffer, entity.level(), entity.getId());
            }
            poseStack.popPose();
        }
        super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
    }

    @Override
    @NotNull
    public ResourceLocation getTextureLocation(@NotNull ThrownSaber entity)
    {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
