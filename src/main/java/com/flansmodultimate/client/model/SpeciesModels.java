package com.flansmodultimate.client.model;

import com.flansmod.client.model.ModelCustomArmour;
import com.flansmodultimate.client.render.EnumRenderPass;
import com.flansmodultimate.common.item.CustomArmorItem;
import com.flansmodultimate.common.paintjob.Paintjob;
import com.flansmodultimate.common.species.BodyState;
import com.flansmodultimate.common.species.Species;
import com.flansmodultimate.common.species.SpeciesChoice;
import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.SpeciesType;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.util.FlansLog;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.wolffsmod.api.client.model.IModelBase;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Finds the skin and the model an entity of a species is drawn with, and draws its arms in first person. Render thread only.
 * <p>
 * The model of a species is built as that of an armor is: its boxes hang on the head, body, arms and legs, and it may have
 * joints and a pose of its own. On a humanoid body it adds parts to the player model, otherwise it is the whole body.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SpeciesModels
{
    /** The turn of an arm that hangs down, as the player model has it while its wearer stands still. */
    private static final float IDLE_ARM_ROLL = 0.1F;
    private static final Set<String> UNUSABLE = new HashSet<>();

    /** A model with arms and the sheet it is drawn with. */
    private record Arms(ModelCustomArmour model, InfoType type, ResourceLocation texture)
    {}

    /** The skin the species of an entity gives the player model, or null when it keeps its own. */
    @Nullable
    public static ResourceLocation getSkin(LivingEntity entity)
    {
        BodyState state = Species.of(entity);
        return SpeciesSkins.getSkin(state, hasSlimArms(state));
    }

    /** The skin an entity has with its species on a player model with the given arms, whichever its body would have. */
    @Nullable
    public static ResourceLocation getSkin(LivingEntity entity, boolean slimArms)
    {
        return SpeciesSkins.getSkin(Species.of(entity), slimArms);
    }

    /** Whether the species of an entity gives it a skin for the player model with the narrow arms. */
    public static boolean hasSlimArms(LivingEntity entity)
    {
        return hasSlimArms(Species.of(entity));
    }

    /** Whether someone is drawn with the narrow arms. Humans have those that the skin they picked was made for. */
    private static boolean hasSlimArms(BodyState state)
    {
        return state.isHuman() && state.hasTexture() ? ChosenSkins.isSlim(state.look().texture()) : state.hasSlimArms();
    }

    /** The skin whose face stands for a species, or null when it has none of a player's layout. */
    @Nullable
    public static ResourceLocation getFace(SpeciesChoice choice)
    {
        return SpeciesSkins.getSkin(choice.resolve(), false);
    }

    /** The model of a species, ready to be posed, or null when it has none. Species made of armor have that of the armor. */
    @Nullable
    public static ModelCustomArmour getModel(SpeciesType species, boolean female)
    {
        if (species.isArmorBody() || StringUtils.isBlank(species.getModelClassName(female)))
            return null;
        IModelBase loaded = ModelCache.getOrLoadSpeciesModel(species, female);
        if (loaded instanceof ModelCustomArmour model)
        {
            model.setAttachment(null, species.getModelScale());
            return model;
        }
        // A model that could not be loaded has been reported already.
        String className = species.getModelClassName(female);
        if (loaded != null && UNUSABLE.add(className))
        {
            String name = species.getShortName();
            FlansLog.log.error("Model {} of species {} is not built as an armor model and cannot be drawn", className, name);
        }
        return null;
    }

    /** The model that is the whole body of an entity, or null when it has the body of a player or armor for one. */
    @Nullable
    public static ModelCustomArmour getFreeBody(LivingEntity entity)
    {
        BodyState state = Species.of(entity);
        SpeciesType species = state.species();
        return species != null && species.isFreeBody() ? getModel(species, state.look().female()) : null;
    }

    /**
     * Whether the entity's own body is left out. A model that cannot wear armor keeps it, such as that of a villager, because the body
     * of the species would not be drawn on it either.
     */
    public static boolean hidesBody(LivingEntity entity, EntityModel<?> model)
    {
        return CustomArmorItem.hidesBody(entity) && (model instanceof HumanoidModel<?> || !Species.hidesBody(entity));
    }

    /**
     * Draws what a species has for an arm besides that of the player model, or in its place when the body is not that of a player.
     *
     * @param placed
     *            the arm of the player model, posed as it is drawn
     */
    public static void renderArm(LivingEntity entity, HumanoidArm side, ModelPart placed, PoseStack poseStack, MultiBufferSource buffer, int light)
    {
        Arms arms = findArms(entity);
        if (arms == null)
            return;
        boolean translucent = ModClientConfig.get().useTranslucentRendering(arms.type);
        boolean cull = ModClientConfig.get().useCullingRendering(arms.type);
        poseStack.pushPose();
        ModelPart drawnAt = placed;
        if (Species.hidesBody(entity))
        {
            placed.translateAndRotate(poseStack);
            arms.model.fitToPlayerArm(side, poseStack);
            drawnAt = new ModelPart(List.of(), Map.of());
        }
        for (EnumRenderPass pass : ModelCache.getRenderPasses(arms.model))
        {
            VertexConsumer consumer = buffer.getBuffer(pass.getRenderType(arms.texture, translucent, cull));
            arms.model.renderArm(side, drawnAt, poseStack, consumer, light, OverlayTexture.NO_OVERLAY, pass);
        }
        poseStack.popPose();
    }

    /** Draws the arm of a body that is not that of a player where the game draws an empty hand. */
    public static void renderBareArm(LivingEntity entity, HumanoidArm side, PoseStack poseStack, MultiBufferSource buffer, int light)
    {
        ModelPart arm = new ModelPart(List.of(), Map.of());
        float outwards = side == HumanoidArm.RIGHT ? -1F : 1F;
        arm.setPos(outwards * 5F, 2F, 0F);
        arm.zRot = -outwards * IDLE_ARM_ROLL;
        renderArm(entity, side, arm, poseStack, buffer, light);
    }

    @Nullable
    private static Arms findArms(LivingEntity entity)
    {
        BodyState state = Species.of(entity);
        SpeciesType species = state.species();
        if (species == null)
            return null;
        if (species.isArmorBody())
            return findArmorArms(entity, state.armor());
        ModelCustomArmour model = getModel(species, state.look().female());
        ResourceLocation texture = SpeciesSkins.getModelTexture(state);
        return model == null || texture == null ? null : new Arms(model, species, texture);
    }

    @Nullable
    private static Arms findArmorArms(LivingEntity entity, @Nullable ArmorType type)
    {
        if (type == null || !(ModelCache.getOrLoadTypeModel(type) instanceof ModelCustomArmour model))
            return null;
        for (ItemStack worn : entity.getArmorSlots())
        {
            if (worn.getItem() instanceof CustomArmorItem armor && armor.getConfigType() == type)
            {
                Paintjob paintjob = armor.getPaintjob(worn);
                return new Arms(model, type, paintjob == null || paintjob.isDefault() ? type.getTexture() : paintjob.getTexture());
            }
        }
        return null;
    }
}
