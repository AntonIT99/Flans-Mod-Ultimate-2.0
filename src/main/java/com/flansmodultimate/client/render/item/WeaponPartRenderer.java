package com.flansmodultimate.client.render.item;

import com.flansmod.client.model.GunAnimations;
import com.flansmod.client.model.ModelAttachment;
import com.flansmod.client.model.ModelGun;
import com.flansmodultimate.client.model.ModelCache;
import com.flansmodultimate.client.render.EnumRenderPass;
import com.flansmodultimate.client.render.effects.PartBladeRenderer;
import com.flansmodultimate.client.render.gpu.GpuModelCache;
import com.flansmodultimate.common.guns.parts.WeaponAssembly;
import com.flansmodultimate.common.types.AttachmentType;
import com.flansmodultimate.common.types.GunType;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.platform.client.ClientPlatform;
import com.flansmodultimate.platform.render.VertexPlatform;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Draws the parts a weapon is put together from and the blades they make, in the space of the weapon's model. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class WeaponPartRenderer
{
    /**
     * @param cacheable
     *            whether the parts may be drawn from the meshes kept on the graphics card
     */
    @SuppressWarnings("java:S107") // Matches the other render helpers, which pass the render state explicitly
    static void render(ModelGun model, ItemStack stack, GunAnimations animations, boolean cacheable, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay)
    {
        GunType weapon = model.getType();
        if (!weapon.getWeaponParts().isModular())
            return;
        WeaponAssembly assembly = weapon.getWeaponParts().of(stack);
        boolean toggledOn = weapon.isToggledOn(stack);
        for (WeaponAssembly.PlacedPart placed : assembly.placedParts())
        {
            AttachmentType type = placed.part().type();
            if (!(ModelCache.getOrLoadTypeModel(type) instanceof ModelAttachment partModel))
                continue;
            poseStack.pushPose();
            VertexPlatform.mulPose(poseStack, placed.placement());
            renderPart(partModel, type, placed.part().paintjob().getTexture(), toggledOn, cacheable, poseStack, buffer, packedLight, packedOverlay);
            poseStack.popPose();
        }

        float extension = animations.getToggleExtension(ClientPlatform.partialTick());
        if (extension <= 0F)
            return;
        boolean cull = GunItemRenderer.useCulling(weapon, poseStack);
        for (WeaponAssembly.Blade blade : assembly.blades())
            PartBladeRenderer.render(blade, assembly.effects().tint(), extension, cull, poseStack, buffer, packedLight);
    }

    @SuppressWarnings("java:S107") // Matches the other render helpers, which pass the render state explicitly
    private static void renderPart(ModelAttachment model, AttachmentType type, ResourceLocation texture, boolean toggledOn, boolean cacheable, PoseStack poseStack, MultiBufferSource buffer,
        int packedLight, int packedOverlay)
    {
        int colour = type.getColour();
        float red = (colour >> 16 & 255) / 255F;
        float green = (colour >> 8 & 255) / 255F;
        float blue = (colour & 255) / 255F;
        boolean translucent = ModClientConfig.get().useTranslucentRendering(type);
        boolean cull = GunItemRenderer.useCulling(type, poseStack);
        for (EnumRenderPass pass : ModelCache.getRenderPasses(model))
        {
            VertexConsumer consumer = GpuModelCache.begin(buffer, pass, texture, translucent, cull, cacheable);
            try
            {
                model.renderAttachment(poseStack, consumer, packedLight, packedOverlay, red, green, blue, 1F, 1F, pass, toggledOn);
            }
            finally
            {
                GpuModelCache.end(consumer);
            }
        }
    }
}
