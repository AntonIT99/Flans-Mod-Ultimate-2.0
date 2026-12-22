package com.wolffsmod.npcs.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.wolffsmod.npcs.client.SkinOverlayRenderer;
import noppes.npcs.client.layer.LayerGlow;
import noppes.npcs.entity.EntityNPCInterface;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.RenderLayer;

/**
 * Custom NPCs' overlay layer, which every NPC drawn with its own model or another creature's draws.
 *
 * <ul>
 * <li>Skin overlays: draws the NPC's overlay layers after Custom NPCs' own overlay, on the same model.</li>
 * </ul>
 */
@Mixin(value = LayerGlow.class, remap = false)
@SuppressWarnings({"DataFlowIssue", "unchecked", "UnresolvedMixinReference"}) // Mixin merges this class into the target layer.
public abstract class LayerGlowMixin<T extends EntityNPCInterface, M extends EntityModel<T>>
{
    // The layer's own method keeps its name in every environment; the renamed one only bridges to it.
    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnoppes/npcs/entity/EntityNPCInterface;FFFFFF)V", at = @At("RETURN"))
    @SuppressWarnings("java:S107") // The layer method's parameters.
    private void wolffsmodnpcsSkinOverlays(PoseStack pose, MultiBufferSource buffers, int light, T npc, float limbSwing, float limbSwingAmount, float partialTicks, float ageInTicks,
        float headYaw, float headPitch, CallbackInfo callback)
    {
        SkinOverlayRenderer.render(pose, buffers, light, npc, ((RenderLayer<T, M>) (Object) this).getParentModel(), ageInTicks);
    }
}
