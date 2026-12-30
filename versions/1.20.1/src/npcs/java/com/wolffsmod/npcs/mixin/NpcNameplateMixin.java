package com.wolffsmod.npcs.mixin;

import com.flansmodultimate.api.FlansModApi;
import com.flansmodultimate.api.client.species.FlansSpeciesRender;
import com.flansmodultimate.api.client.teams.FlansTeamsClient;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.wolffsmod.npcs.client.ClientAllyFactions;
import com.wolffsmod.npcs.client.ClientServerSettings;
import com.wolffsmod.npcs.client.FlanModelBounds;
import com.wolffsmod.npcs.client.FlanNameplatePlacement;
import com.wolffsmod.npcs.diag.NpcServerSettings.Setting;
import com.wolffsmod.npcs.model.FlanModelEntity;
import com.wolffsmod.npcs.names.NpcDisplayNames;
import com.wolffsmod.npcs.properties.NpcPresentation;
import com.wolffsmod.npcs.teams.BotSettings;
import com.wolffsmod.npcs.teams.BotTag;
import noppes.npcs.client.renderer.RenderNPCInterface;
import noppes.npcs.entity.EntityCustomNpc;
import noppes.npcs.entity.EntityNPCInterface;
import noppes.npcs.entity.data.DataDisplay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.resources.ResourceLocation;

/**
 * Sets the name tag and name text ranges from the server settings, raises Flan labels above their model, preserves tint with hurt flashes disabled, hides killed bodies without death rotation
 * and hides the name tags of Teams bots from players of the other sides, and of other NPCs from players their faction is not friendly to, when only allies should see them. Resolves bound titles
 * through the viewer's resources. Limits the shadow of very wide NPCs. Draws the human model of an NPC in the skin of its species.
 */
@Mixin(value = RenderNPCInterface.class, remap = false)
@SuppressWarnings("DataFlowIssue") // Mixin merges this class into the target, so the self-cast is valid.
public abstract class NpcNameplateMixin
{
    /** Width of the giant, whose shadow is the largest vanilla draws for a mob; Custom NPCs gives a shadow 0.8 of the width as its radius. */
    @Unique
    private static final float WOLFFSMODNPCS_WIDEST_SHADOW = 3.75F;

    @Redirect(method = "renderLivingLabel", at = @At(value = "INVOKE", target = "Lnoppes/npcs/entity/data/DataDisplay;getTitle()Ljava/lang/String;"))
    private String wolffsmodnpcsContentTitle(DataDisplay display)
    {
        return NpcDisplayNames.title(display).getString();
    }

    /** Custom NPCs keeps the skin chosen in the editor, which the NPC gets back as a human. */
    @Inject(method = "getTextureLocation(Lnoppes/npcs/entity/EntityNPCInterface;)Lnet/minecraft/resources/ResourceLocation;", at = @At("HEAD"), cancellable = true)
    private void wolffsmodnpcsSpeciesSkin(EntityNPCInterface npc, CallbackInfoReturnable<ResourceLocation> callback)
    {
        FlansSpeciesRender.getSkin(npc).ifPresent(callback::setReturnValue);
    }

    @Inject(method = "renderColor", at = @At("HEAD"), cancellable = true)
    private void wolffsmodnpcsUnhurtTint(EntityNPCInterface npc, CallbackInfo callback)
    {
        if (!NpcPresentation.of(npc).isHurtFlash())
        {
            int tint = npc.display.getTint();
            RenderSystem.setShaderColor((tint >> 16 & 255) / 255F, (tint >> 8 & 255) / 255F, (tint & 255) / 255F, 1F);
            callback.cancel();
        }
    }

    @Inject(method = "render(Lnoppes/npcs/entity/EntityNPCInterface;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"), cancellable = true)
    private void wolffsmodnpcsHideKilled(EntityNPCInterface npc, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo callback)
    {
        if (!NpcPresentation.of(npc).isDeathRotation() && npc.stats.hideKilledBody && npc.isKilled())
            callback.cancel();
    }

    /**
     * Vanilla looks at every block under a shadow each frame, hundreds of them under a tank or ship. CNPCPlus-Fix may scale the
     * width further or cap the radius lower; both still apply.
     */
    @WrapOperation(method = "render(Lnoppes/npcs/entity/EntityNPCInterface;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At(value = "INVOKE", target = "Lnoppes/npcs/entity/EntityNPCInterface;getBbWidth()F", remap = true))
    private float wolffsmodnpcsShadowWidth(EntityNPCInterface npc, Operation<Float> width)
    {
        return Math.min(WOLFFSMODNPCS_WIDEST_SHADOW, width.call(npc));
    }

    /**
     * A Teams bot whose name tags only allies see shows none to a player of another side, and any other NPC whose name tag
     * only allies see none to a player its faction is not friendly to.
     */
    @Inject(method = "renderLivingLabel", at = @At("HEAD"), cancellable = true)
    private void wolffsmodnpcsAlliesOnlyLabel(EntityNPCInterface npc, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo callback)
    {
        if (ClientAllyFactions.hidesNameTag(npc))
        {
            callback.cancel();
            return;
        }
        BotTag.readClient(npc).filter(bot -> bot.nameplates() == BotSettings.Nameplates.ALLIES).ifPresent(bot ->
        {
            boolean ally = FlansModApi.getTeam(bot.team()).map(FlansTeamsClient::isAllyOfLocalPlayer).orElse(false);
            if (FlansTeamsClient.isLocalPlayerPlaying() && !ally)
                callback.cancel();
        });
    }

    /** Custom NPCs hides name tags beyond a fixed squared distance of 512; the server settings of Wolff's Mod set the range instead. */
    @ModifyConstant(method = {"renderNameTag", "m_7649_"}, constant = @Constant(doubleValue = 512.0))
    private double wolffsmodnpcsNameTagRange(double original)
    {
        double range = ClientServerSettings.get(Setting.NAME_TAG_RANGE);
        return range * range;
    }

    /** Custom NPCs then draws the name and title only within 8 blocks; the same server setting sets that range too. */
    @ModifyConstant(method = "renderLivingLabel", constant = @Constant(doubleValue = 8.0))
    private double wolffsmodnpcsNameTextRange(double original)
    {
        return ClientServerSettings.get(Setting.NAME_TAG_RANGE);
    }

    @SuppressWarnings("unchecked")
    @ModifyVariable(method = "renderLivingLabel", at = @At("STORE"), name = "height")
    private float wolffsmodnpcsNameHeight(float original, EntityNPCInterface npc, PoseStack pose, MultiBufferSource buffers, int light)
    {
        if (!(npc instanceof EntityCustomNpc custom) || !(custom.modelData.getEntity(custom) instanceof FlanModelEntity model))
            return original;
        float scale = custom.display.getSize() / 5F;
        var renderer = (EntityRenderer<EntityNPCInterface>) (Object) this;
        double offset = renderer.getRenderOffset(npc, 0).y;
        return FlanNameplatePlacement.height(original, npc.getBbHeight(), FlanModelBounds.of(model), scale, offset);
    }
}
