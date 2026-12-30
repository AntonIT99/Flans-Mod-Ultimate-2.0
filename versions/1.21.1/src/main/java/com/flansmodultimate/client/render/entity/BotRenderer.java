package com.flansmodultimate.client.render.entity;

import com.flansmodultimate.api.entity.HumanoidBody;
import com.flansmodultimate.client.model.SpeciesModels;
import com.flansmodultimate.client.render.layer.PlayerSkinOverrides;
import com.flansmodultimate.common.entity.bot.BotProfile;
import com.flansmodultimate.common.entity.bot.FlanBot;
import com.mojang.blaze3d.vertex.PoseStack;
import org.jetbrains.annotations.NotNull;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;

/**
 * Draws a content-pack soldier as a player is drawn: the player model at player scale, wearing its type's or class's skin, its armour
 * and the gun in its hands. A legacy 2:1 skin is rebuilt into the modern layout. A texture that exists but is no skin, such
 * as the transparent sheet of a soldier that is all armour, is drawn as it is; without a texture the default player skin is
 * used, or for a soldier of a player class one of several, so that a squad is not made of twins. A species has skins of its own.
 */
public class BotRenderer extends HumanoidMobRenderer<FlanBot, PlayerModel<FlanBot>>
{
    /** Renderers are rebuilt on every resource reload, so these choices never outlive the textures they name. */
    private final Map<ResourceLocation, ResourceLocation> skins = new HashMap<>();

    private final PlayerModel<FlanBot> wideModel;
    private final PlayerModel<FlanBot> slimModel;

    public BotRenderer(EntityRendererProvider.Context context)
    {
        super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
        wideModel = model;
        slimModel = new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        addLayer(new HumanoidArmorLayer<>(this, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)), new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),
            context.getModelManager()));
    }

    @Override
    public void render(@NotNull FlanBot bot, float yaw, float partialTick, @NotNull PoseStack poseStack, @NotNull MultiBufferSource buffer, int light)
    {
        model = SpeciesModels.hasSlimArms(bot) ? slimModel : wideModel;
        super.render(bot, yaw, partialTick, poseStack, buffer, light);
    }

    @Override
    protected void scale(@NotNull FlanBot bot, @NotNull PoseStack poseStack, float partialTick)
    {
        poseStack.scale(HumanoidBody.PLAYER_SCALE, HumanoidBody.PLAYER_SCALE, HumanoidBody.PLAYER_SCALE);
    }

    @Override
    @NotNull
    public ResourceLocation getTextureLocation(@NotNull FlanBot bot)
    {
        ResourceLocation species = SpeciesModels.getSkin(bot);
        if (species != null)
            return species;
        ResourceLocation texture = bot.getProfile().map(BotProfile::skin).orElse(null);
        if (texture == null)
            return bot.getBotType().isPresent() ? DefaultPlayerSkin.getDefaultTexture() : BotSkins.ofClass(bot.getUUID());
        return skins.computeIfAbsent(texture, BotRenderer::resolve);
    }

    private static ResourceLocation resolve(ResourceLocation texture)
    {
        ResourceLocation skin = PlayerSkinOverrides.entityTexture(texture, "bot skin");
        if (skin != null)
            return skin;
        return Minecraft.getInstance().getResourceManager().getResource(texture).isPresent() ? texture : DefaultPlayerSkin.getDefaultTexture();
    }
}
