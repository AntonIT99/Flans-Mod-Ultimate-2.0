package com.flansmodultimate.client.render.layer;

import com.flansmod.client.model.ModelCustomArmour;
import com.flansmod.client.tmt.ModelRendererTurbo;
import com.flansmodultimate.api.equipment.IEquipmentPolicy;
import com.flansmodultimate.client.model.ArmorPatchOverlay;
import com.flansmodultimate.client.model.EquipmentAnimationSupport;
import com.flansmodultimate.client.model.ModelCache;
import com.flansmodultimate.client.model.SpeciesModels;
import com.flansmodultimate.client.model.SpeciesSkins;
import com.flansmodultimate.client.render.CustomRenderType;
import com.flansmodultimate.client.render.EnumRenderPass;
import com.flansmodultimate.client.render.entity.DriveableRenderer;
import com.flansmodultimate.client.render.gpu.GpuModelCache;
import com.flansmodultimate.client.render.preview.WorldModelPreview;
import com.flansmodultimate.client.render.texture.PackTextures;
import com.flansmodultimate.client.render.thermal.VehicleThermalRenderer;
import com.flansmodultimate.common.item.ArmorAttachments;
import com.flansmodultimate.common.item.CustomArmorItem;
import com.flansmodultimate.common.item.JetpackAttachment;
import com.flansmodultimate.common.paintjob.Paintjob;
import com.flansmodultimate.common.species.BodyState;
import com.flansmodultimate.common.species.ISpeciesSource;
import com.flansmodultimate.common.species.Species;
import com.flansmodultimate.common.species.SpeciesOptions;
import com.flansmodultimate.common.types.ArmorAttachmentType;
import com.flansmodultimate.common.types.ArmorPatch;
import com.flansmodultimate.common.types.ArmorSpeciesModel;
import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.SpeciesType;
import com.flansmodultimate.compat.customnpcs.CustomNpcsParts;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.platform.render.ShaderPlatform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Objects;

/**
 * Draws the Flan armour a living entity wears, and below it the model its species has.
 *
 * <p>
 * In an ordinary world pass the pieces go through the batched model cache, as driveable and gun geometry does: each body
 * part is one rigid pose, so a uniform costs a handful of palette entries instead of a CPU transform per box per frame,
 * which is what a battle of a few hundred soldiers spends its frame time on. Menus, heat masks and anything drawing
 * through a buffer of its own keep the exact renderer. Boxes too small to see are left out by
 * {@link ArmorLodPolicy}; the complete model is always drawn in a menu, where there is no world camera to measure it
 * against.
 * </p>
 */
public class CustomArmorLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M>
{
    /**
     * The camera projection's scale in the last ordinary world pass. A shader pack's shadow pass replaces the projection
     * with the shadow map's, which says nothing about on-screen size, so that pass reuses the view's own scale.
     */
    private static float viewProjectionPixels;
    /**
     * Pixels the slim player model hangs its arms below the classic one. Armour sleeves are shaped around the classic arm, as
     * every content pack and 1.7.10 knew it, so they keep the classic shoulder instead of sinking into the chest piece.
     */
    private static final float SLIM_ARM_DROP = 0.5F;
    private static final int WHITE = 0xFFFFFF;

    /** Whether the parent is the slim-armed player model, whose arms hang lower than the ones the sleeves are shaped for. */
    private final boolean slimArms;
    /** Whether the parent model already has the final pose, which nothing about the wearer may change any more. */
    private final boolean fixedPose;

    /**
     * The model scope the pieces of one wearer draw through. A uniform's pieces usually share a texture, and then their
     * ordinary pass stays in one scope: a scope of its own for every piece sets the render state up, draws and restores it
     * four times a soldier. The pieces are drawn one after the other with nothing in between, so the order of what reaches
     * the screen stays the same. A piece with another texture, such as a medal or a collar tab, draws in the same scope as well
     * and only swaps the texture where it can; one with another state, or a glow pass, closes the scope first.
     */
    private static final class PieceScope
    {
        private final MultiBufferSource buffer;
        private final boolean world;
        /** Blocks from the camera to the wearer, or 0 where there is no camera to measure from. */
        private final double distance;
        @Nullable
        private VertexConsumer consumer;
        @Nullable
        private ResourceLocation texture;
        private boolean translucent;
        private boolean cull;

        private PieceScope(MultiBufferSource buffer, boolean world, double distance)
        {
            this.buffer = buffer;
            this.world = world;
            this.distance = distance;
        }

        private VertexConsumer begin(EnumRenderPass pass, ResourceLocation pieceTexture, boolean pieceTranslucent, boolean pieceCull)
        {
            // An open scope is always one of the ordinary pass: every other pass is closed as soon as it is drawn.
            if (consumer != null && pass == EnumRenderPass.DEFAULT && translucent == pieceTranslucent && cull == pieceCull
                && (Objects.equals(texture, pieceTexture) || GpuModelCache.switchTexture(consumer, pieceTexture, pieceTranslucent, pieceCull, true)))
            {
                texture = pieceTexture;
                return consumer;
            }
            end();
            texture = pieceTexture;
            translucent = pieceTranslucent;
            cull = pieceCull;
            consumer = GpuModelCache.begin(buffer, pass, pieceTexture, pieceTranslucent, pieceCull, world, true);
            return consumer;
        }

        private void end()
        {
            if (consumer == null)
                return;
            VertexConsumer open = consumer;
            consumer = null;
            GpuModelCache.end(open);
        }
    }

    public CustomArmorLayer(RenderLayerParent<T, M> parent)
    {
        this(parent, false);
    }

    public CustomArmorLayer(RenderLayerParent<T, M> parent, boolean slimArms)
    {
        this(parent, slimArms, false);
    }

    private CustomArmorLayer(RenderLayerParent<T, M> parent, boolean slimArms, boolean fixedPose)
    {
        super(parent);
        this.slimArms = slimArms;
        this.fixedPose = fixedPose;
    }

    /** A layer for {@link #renderPosed}, which draws single pieces in exactly the pose the parent model has. */
    static <T extends LivingEntity, M extends HumanoidModel<T>> CustomArmorLayer<T, M> withFixedPose(RenderLayerParent<T, M> parent)
    {
        return new CustomArmorLayer<>(parent, false, true);
    }

    @Override
    public void render(@NotNull PoseStack poseStack, @NotNull MultiBufferSource buffer, int packedLight, @NotNull T entity, float limbSwing, float limbSwingAmount, float partialTicks,
        float ageInTicks, float netHeadYaw, float headPitch)
    {
        int overlay = LivingEntityRenderer.getOverlayCoords(entity, 0F);
        boolean world = isWorldPass(buffer, entity);
        double distance = world ? Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(entity.getPosition(partialTicks)) : 0D;
        float minimumPartPixels = beginCulling(distance, world);
        PieceScope scope = new PieceScope(buffer, world, distance);
        try
        {
            try
            {
                renderSpecies(poseStack, scope, entity, packedLight, overlay, limbSwing, limbSwingAmount);
                renderForeignParts(poseStack, scope, entity, packedLight, limbSwing, limbSwingAmount, partialTicks, ageInTicks);
                renderArmorPiece(poseStack, scope, entity, EquipmentSlot.HEAD, packedLight, overlay, limbSwing, limbSwingAmount);
                renderArmorPiece(poseStack, scope, entity, EquipmentSlot.LEGS, packedLight, overlay, limbSwing, limbSwingAmount);
                renderArmorPiece(poseStack, scope, entity, EquipmentSlot.FEET, packedLight, overlay, limbSwing, limbSwingAmount);
                renderArmorPiece(poseStack, scope, entity, EquipmentSlot.CHEST, packedLight, overlay, limbSwing, limbSwingAmount);
            }
            finally
            {
                scope.end();
            }
        }
        finally
        {
            if (minimumPartPixels > 0F)
                ModelRendererTurbo.endScreenSpaceCulling();
        }
    }

    /**
     * Draws one piece in the pose of the parent model, for a body that is not drawn by its own renderer any more. The wearer may only
     * stand in for the one who wore it, so its position means nothing; the pose stack tells how far away the body is.
     */
    void renderPosed(PoseStack poseStack, MultiBufferSource buffer, T wearer, EquipmentSlot slot, ItemStack piece, int packedLight, int overlay)
    {
        boolean world = isWorldPass(buffer, wearer);
        double distance = world ? poseStack.last().pose().getTranslation(new Vector3f()).length() : 0D;
        float minimumPartPixels = beginCulling(distance, world);
        PieceScope scope = new PieceScope(buffer, world, distance);
        try
        {
            renderPiece(poseStack, scope, wearer, slot, piece, packedLight, overlay, 0F, 0F);
        }
        finally
        {
            scope.end();
            if (minimumPartPixels > 0F)
                ModelRendererTurbo.endScreenSpaceCulling();
        }
    }

    /**
     * Whether this is an ordinary world pass, which the level-of-detail measurements and the batch both need: a menu
     * preview supplies no world camera, and a heat silhouette or an outline draws through a buffer of its own. The source a
     * render mod or a shader pack puts in the world source's place still counts; the batch itself checks whether it can draw.
     */
    private static boolean isWorldPass(MultiBufferSource buffer, LivingEntity entity)
    {
        return !DriveableRenderer.isRenderingPreview() && !VehicleThermalRenderer.isRenderingMask() && WorldModelPreview.worldSource(buffer, entity)
            && (ShaderPlatform.isRenderingShadowPass() || WorldModelPreview.perspectiveProjection(RenderSystem.getProjectionMatrix()));
    }

    /**
     * Starts projected-size culling for this wearer.
     *
     * @return the threshold in use, or 0 when nothing is culled and no scope was opened
     */
    // The projection scale of the world pass is shared by every armour layer.
    @SuppressWarnings("java:S2696")
    private static float beginCulling(double cameraDistance, boolean world)
    {
        if (!world)
            return 0F;
        boolean shadowPass = ShaderPlatform.isRenderingShadowPass();
        float projectionPixels = viewProjectionPixels;
        if (!shadowPass)
        {
            projectionPixels = Math.abs(RenderSystem.getProjectionMatrix().m11()) * Minecraft.getInstance().getWindow().getHeight() * 0.5F;
            viewProjectionPixels = projectionPixels;
        }
        ModClientConfig config = ModClientConfig.get();
        if (config == null || projectionPixels <= 0F)
            return 0F;
        float minimumPartPixels = (float) config.minimumArmorPartPixelSize;
        if (config.enableArmorLod)
        {
            minimumPartPixels = ArmorLodPolicy.partThreshold(minimumPartPixels, (float) config.maximumArmorLodPartPixelSize, (float) config.armorLodDetailMultiplier, cameraDistance);
        }
        if (minimumPartPixels <= 0F)
            return 0F;
        if (shadowPass)
        {
            // Depths in the shadow view are measured from the sun. Size every box as the camera sees the wearer
            // instead, so the shadow drops no box the view keeps.
            ModelRendererTurbo.beginFixedScaleCulling(minimumPartPixels, (float) (projectionPixels / Math.max(0.5D, cameraDistance)));
        }
        else
            ModelRendererTurbo.beginScreenSpaceCulling(minimumPartPixels, projectionPixels);
        return minimumPartPixels;
    }

    /** Draws the parts the species adds to the player model, or the whole body when it has another shape. */
    @SuppressWarnings("java:S107") // The walk cycle comes from the layer's own arguments.
    private void renderSpecies(PoseStack poseStack, PieceScope scope, T entity, int packedLight, int overlay, float limbSwing, float limbSwingAmount)
    {
        BodyState state = Species.of(entity);
        SpeciesType species = state.species();
        if (species == null || Species.isUnseen(entity))
            return;
        // The parts belong to the player model. Something else that wears an armor of the species keeps its own look.
        if (species.isHumanoidBody() && (getParentModel().getClass() != PlayerModel.class || CustomArmorItem.hidesBody(entity)))
            return;
        if (state.isFemaleInOwnSkin() && !isCovered(entity, EquipmentSlot.CHEST))
            FemaleShape.render(getParentModel(), getTextureLocation(entity), poseStack, scope.buffer, packedLight, overlay);
        for (SpeciesOptions.Worn worn : species.getOptions().worn(state.look()))
            renderWornOption(poseStack, scope, entity, state, worn, packedLight, overlay, limbSwing, limbSwingAmount);
        if (state.isInOwnSkin())
            return;
        // Light casts no shadow, and a silhouette has it already.
        boolean glows = !ShaderPlatform.isRenderingShadowPass() && !VehicleThermalRenderer.isRenderingMask();
        if (glows && species.isHumanoidBody())
            renderGlow(poseStack, scope, state, overlay);
        ModelCustomArmour model = SpeciesModels.getModel(species, state.look().female());
        ResourceLocation texture = model == null ? null : SpeciesSkins.getModelTexture(state);
        if (texture == null)
            return;
        renderModel(poseStack, scope, entity, null, model, species, texture, packedLight, overlay, limbSwing, limbSwingAmount);
        if (glows)
            renderModelGlow(poseStack, scope, state, model, overlay);
    }

    /** Draws what shines on the parts of a species over them. The model must still have the pose it was just drawn in. */
    private static void renderModelGlow(PoseStack poseStack, PieceScope scope, BodyState state, ModelCustomArmour model, int overlay)
    {
        ResourceLocation glow = SpeciesSkins.getModelGlow(state);
        if (glow == null)
            return;
        scope.end();
        VertexConsumer consumer = scope.buffer.getBuffer(CustomRenderType.armorEmissiveAlpha(glow, ModClientConfig.get().useCullingRendering(state.species())));
        model.renderToBuffer(poseStack, consumer, LightTexture.FULL_BRIGHT, overlay, 1F, 1F, 1F, 1F, EnumRenderPass.DEFAULT);
    }

    /** Draws an armor attachment that is part of the look, unless the worn armor has something in its place. */
    @SuppressWarnings("java:S107") // The walk cycle comes from the layer's own arguments.
    private void renderWornOption(PoseStack poseStack, PieceScope scope, T entity, BodyState state, SpeciesOptions.Worn option, int packedLight, int overlay, float limbSwing, float limbSwingAmount)
    {
        if (!(InfoType.getInfoType(option.attachment(), state.species().getContentPack()) instanceof ArmorAttachmentType attachment)
            || !(ModelCache.getOrLoadAttachmentModel(attachment, List.of()) instanceof ModelCustomArmour model) || isWornOnArmor(entity, attachment.getPoint()))
            return;
        model.setAttachment(state.isInOwnSkin() ? null : option.offset(), attachment.getModelScale());
        renderModel(poseStack, scope, entity, null, model, attachment, attachment.getTexture(), packedLight, overlay, limbSwing, limbSwingAmount);
    }

    private static boolean isWornOnArmor(LivingEntity entity, String point)
    {
        for (ItemStack worn : entity.getArmorSlots())
            if (worn.getItem() instanceof CustomArmorItem && ArmorAttachments.getAttached(worn).stream().anyMatch(attachment -> attachment.getPoint().equals(point)))
                return true;
        return false;
    }

    /** Draws what shines on the skin of a species over it, such as glowing eyes. */
    private void renderGlow(PoseStack poseStack, PieceScope scope, BodyState state, int overlay)
    {
        if (!(getParentModel() instanceof PlayerModel<?> body))
            return;
        ResourceLocation texture = SpeciesSkins.getGlow(state, slimArms || state.hasSlimArms());
        if (texture == null)
            return;
        VertexConsumer consumer = scope.buffer.getBuffer(CustomRenderType.entityEmissiveAlphaNoDepthWrite(texture, true));
        for (ModelPart part : List.of(body.head, body.body, body.rightArm, body.leftArm, body.rightLeg, body.leftLeg, body.hat, body.jacket, body.rightSleeve, body.leftSleeve, body.rightPants, body.leftPants))
            part.render(poseStack, consumer, LightTexture.FULL_BRIGHT, overlay);
    }

    /** Draws the body parts of another mod the wearer picked for their species. */
    @SuppressWarnings("java:S107") // The walk cycle comes from the layer's own arguments.
    private void renderForeignParts(PoseStack poseStack, PieceScope scope, T entity, int packedLight, float limbSwing, float limbSwingAmount, float partialTicks, float ageInTicks)
    {
        BodyState state = Species.of(entity);
        if (state.species() == null || !state.species().isHumanoidBody() || !CustomNpcsParts.hasParts(state.look()) || Species.isUnseen(entity) || CustomArmorItem.hidesBody(entity)
            || getParentModel().getClass() != PlayerModel.class)
            return;
        CustomNpcsParts.Pose pose = new CustomNpcsParts.Pose(getParentModel(), getTextureLocation(entity), limbSwing, limbSwingAmount, ageInTicks, partialTicks, packedLight);
        CustomNpcsParts.render(state.look(), entity, poseStack, scope.buffer, pose, isCovered(entity, EquipmentSlot.HEAD));
    }

    /** Whether armor is drawn in a slot of someone. */
    private static boolean isCovered(LivingEntity entity, EquipmentSlot slot)
    {
        ItemStack worn = entity.getItemBySlot(slot);
        if (worn.isEmpty() || Species.hidesArmor(entity, slot, worn))
            return false;
        return worn.getItem() instanceof CustomArmorItem ? !CustomArmorItem.isSwitchedOff(worn, entity) : worn.getItem() instanceof ArmorItem;
    }

    /** Leaves out the parts of a species that worn armor covers. */
    private static void hideCoveredParts(ModelCustomArmour model, SpeciesType species, LivingEntity entity)
    {
        for (EquipmentSlot slot : species.getCoveredParts())
        {
            if (!isCovered(entity, slot))
                continue;
            if (slot == EquipmentSlot.HEAD)
                model.head.visible = false;
            else if (slot == EquipmentSlot.CHEST)
            {
                model.body.visible = false;
                model.rightArm.visible = false;
                model.leftArm.visible = false;
            }
            else
            {
                model.rightLeg.visible = false;
                model.leftLeg.visible = false;
            }
        }
    }

    @SuppressWarnings("java:S107") // The walk cycle comes from the layer's own arguments.
    private void renderArmorPiece(PoseStack poseStack, PieceScope scope, T entity, EquipmentSlot slot, int packedLight, int overlay, float limbSwing, float limbSwingAmount)
    {
        renderPiece(poseStack, scope, entity, slot, entity.getItemBySlot(slot), packedLight, overlay, limbSwing, limbSwingAmount);
    }

    @SuppressWarnings("java:S107") // The walk cycle comes from the layer's own arguments.
    private void renderPiece(PoseStack poseStack, PieceScope scope, T entity, EquipmentSlot slot, ItemStack itemStack, int packedLight, int overlay, float limbSwing, float limbSwingAmount)
    {
        if (!(itemStack.getItem() instanceof CustomArmorItem armorItem) || armorItem.getEquipmentSlot() != slot || CustomArmorItem.isSwitchedOff(itemStack, entity) || Species.hidesArmor(entity, slot, itemStack))
            return;
        ArmorType jetpack = JetpackAttachment.getAttached(itemStack);
        renderArmorModel(poseStack, scope, entity, slot, armorItem.getConfigType(), armorItem.getPaintjob(itemStack), jetpack != null, packedLight, overlay, limbSwing, limbSwingAmount);
        renderAttachments(poseStack, scope, entity, slot, itemStack, armorItem, packedLight, overlay, limbSwing, limbSwingAmount);
        if (jetpack != null)
            renderArmorModel(poseStack, scope, entity, slot, jetpack, JetpackAttachment.getAttachedPaintjob(itemStack), false, packedLight, overlay, limbSwing, limbSwingAmount);
    }

    /** Draws what the piece wears on its attachment points over its model, which must have just been drawn and still has its pose. */
    @SuppressWarnings("java:S107") // The walk cycle comes from the layer's own arguments.
    private void renderAttachments(PoseStack poseStack, PieceScope scope, T entity, EquipmentSlot slot, ItemStack itemStack, CustomArmorItem armorItem, int packedLight, int overlay,
        float limbSwing, float limbSwingAmount)
    {
        ArmorType armorType = armorItem.getConfigType();
        if (!armorType.hasAttachmentPoints())
            return;
        List<ArmorAttachmentType> attached = ArmorAttachments.getAttached(itemStack);
        Paintjob paintjob = armorItem.getPaintjob(itemStack);
        ArmorSpeciesModel speciesModel = armorType.getSpeciesModel(Species.of(entity).species());
        List<String> layouts = speciesModel == null || speciesModel.layouts().isEmpty() ? armorType.getAttachmentLayouts(paintjob) : speciesModel.layouts();
        renderAttachedModels(poseStack, scope, entity, slot, attached, layouts, packedLight, overlay, limbSwing, limbSwingAmount);
        // Colours and images lie flat on the cloth, so they change neither a shadow nor a silhouette.
        if (attached.isEmpty() && armorType.getBareTintPoints().isEmpty() || ShaderPlatform.isRenderingShadowPass() || VehicleThermalRenderer.isRenderingMask() || !(ModelCache.getOrLoadArmorModel(armorType, speciesModel) instanceof ModelCustomArmour model))
            return;
        double distance = scope.distance;
        for (String point : armorType.getBareTintPoints())
        {
            Integer bare = armorType.getBareTint(point, paintjob);
            if (bare != null && attached.stream().noneMatch(attachment -> attachment.getTint() != null && attachment.getPoint().equals(point)))
            {
                List<ArmorPatch> own = findOwnMasks(scope, model, armorType, layouts, attached, point, distance);
                renderTint(poseStack, scope, model, armorType, armorType.getTintMasks(point, paintjob, own), bare, distance, packedLight, overlay);
                renderTint(poseStack, scope, model, armorType, own, bare, distance, packedLight, overlay);
            }
        }
        for (ArmorAttachmentType attachment : armorType.inDrawOrder(attached))
        {
            if (attachment.getTint() != null)
            {
                List<ArmorPatch> own = findOwnMasks(scope, model, armorType, layouts, attached, attachment.getPoint(), distance);
                if (!armorType.isPainted(attachment))
                    renderTint(poseStack, scope, model, armorType, armorType.getTintMasks(attachment.getPoint(), paintjob, own), attachment.getTint(), distance, packedLight, overlay);
                renderTint(poseStack, scope, model, armorType, own, attachment.getTint(), distance, packedLight, overlay);
            }
            for (ArmorPatch patch : attachment.getPatches(layouts))
                renderPatch(poseStack, scope, model, armorType, patch, WHITE, false, distance, packedLight, overlay);
        }
    }

    /** The masks an attachment brings for a point. They outline an image; where that is too far away to be drawn, the piece shows its own outline again. */
    @SuppressWarnings("java:S107") // Passes the renderer's usual arguments on.
    private static List<ArmorPatch> findOwnMasks(PieceScope scope, ModelCustomArmour model, ArmorType armorType, List<String> layouts, List<ArmorAttachmentType> attached, String point, double distance)
    {
        List<ArmorPatch> own = ArmorAttachments.getOwnTintMasks(layouts, attached, point);
        return own.isEmpty() || isShown(scope, model.getPatchOverlay(own.get(0).area(), distance), armorType, distance, false) ? own : List.of();
    }

    /** Colours what masks mark. */
    @SuppressWarnings("java:S107") // Passes the renderer's usual arguments on.
    private static void renderTint(PoseStack poseStack, PieceScope scope, ModelCustomArmour model, ArmorType armorType, List<ArmorPatch> masks, int tint, double distance, int packedLight, int overlay)
    {
        for (ArmorPatch mask : masks)
            renderPatch(poseStack, scope, model, armorType, mask, tint, true, distance, packedLight, overlay);
    }

    private static boolean isShown(PieceScope scope, ArmorPatchOverlay faces, ArmorType armorType, double distance, boolean tint)
    {
        // The faces are only known once they have been drawn, so the first time is never skipped.
        return !faces.isCut() || ArmorLodPolicy.showsPatch(faces.getLargestFace() * armorType.getModelScale(), scope.world ? viewProjectionPixels : 0F, distance, tint);
    }

    @SuppressWarnings("java:S107") // Passes the renderer's usual arguments on.
    private static void renderPatch(PoseStack poseStack, PieceScope scope, ModelCustomArmour model, ArmorType armorType, ArmorPatch patch, int colour, boolean tint, double distance, int packedLight, int overlay)
    {
        if (patch.texture() == null)
            return;
        ArmorPatchOverlay faces = model.getPatchOverlay(patch.area(), distance);
        if (!isShown(scope, faces, armorType, distance, tint))
            return;
        PackTextures.addArmorPatch(patch.texture());
        VertexConsumer consumer = scope.begin(EnumRenderPass.DEFAULT, patch.texture(), ModClientConfig.get().useTranslucentRendering(armorType), ModClientConfig.get().useCullingRendering(armorType));
        model.renderPatch(faces, poseStack, consumer, packedLight, overlay, (colour >> 16 & 0xFF) / 255F, (colour >> 8 & 0xFF) / 255F, (colour & 0xFF) / 255F);
    }

    @SuppressWarnings("java:S107") // The walk cycle comes from the layer's own arguments.
    private void renderArmorModel(PoseStack poseStack, PieceScope scope, T entity, EquipmentSlot slot, ArmorType armorType, @Nullable Paintjob paintjob, boolean backpackHidden, int packedLight, int overlay, float limbSwing, float limbSwingAmount)
    {
        ArmorSpeciesModel speciesModel = armorType.getSpeciesModel(Species.of(entity).species());
        if (ModelCache.getOrLoadArmorModel(armorType, speciesModel) instanceof ModelCustomArmour model)
        {
            model.setBackpackHidden(backpackHidden);
            renderModel(poseStack, scope, entity, slot, model, armorType, armorType.getTexture(paintjob, speciesModel), packedLight, overlay, limbSwing,
                limbSwingAmount);
        }
    }

    @SuppressWarnings("java:S107") // The walk cycle comes from the layer's own arguments.
    private void renderAttachedModels(PoseStack poseStack, PieceScope scope, T entity, EquipmentSlot slot, List<ArmorAttachmentType> attached, List<String> layouts, int packedLight, int overlay,
        float limbSwing, float limbSwingAmount)
    {
        for (ArmorAttachmentType attachment : attached)
        {
            if (attachment.showsModel(layouts) && ModelCache.getOrLoadAttachmentModel(attachment, layouts) instanceof ModelCustomArmour worn)
            {
                worn.setAttachment(attachment.getModelOffset(layouts), attachment.getModelScale());
                renderModel(poseStack, scope, entity, slot, worn, attachment, attachment.getTexture(), packedLight, overlay, limbSwing, limbSwingAmount);
            }
        }
    }

    /** Draws a whole model in the pose of the wearer. Without a slot, it is a part of the wearer's body and not something worn. */
    @SuppressWarnings({"unchecked", "java:S107"}) // The walk cycle comes from the layer's own arguments.
    private void renderModel(PoseStack poseStack, PieceScope scope, T entity, @Nullable EquipmentSlot slot, ModelCustomArmour model, InfoType type, ResourceLocation texture, int packedLight, int overlay,
        float limbSwing, float limbSwingAmount)
    {
        getParentModel().copyPropertiesTo((HumanoidModel<T>) model);
        if (fixedPose)
            model.resetOwnPose();
        else
            applyWearerPose(entity, slot, model, limbSwing, limbSwingAmount);

        if (slot == null)
        {
            model.setAllVisible(true);
            if (type instanceof SpeciesType species)
                hideCoveredParts(model, species, entity);
        }
        else
            setModelPartVisibility(model, slot, entity);
        boolean translucent = ModClientConfig.get().useTranslucentRendering(type);
        boolean cull = ModClientConfig.get().useCullingRendering(type);
        for (EnumRenderPass renderPass : ModelCache.getRenderPasses(model))
        {
            MultiBufferSource late = renderPass == EnumRenderPass.GLOW_ALPHA_NO_DEPTH_WRITE && scope.world && !fixedPose ? LateArmorGlow.collect(entity) : null;
            if (late != null)
            {
                scope.end();
                model.renderToBuffer(poseStack, late.getBuffer(renderPass.getArmorRenderType(texture, translucent, cull)), packedLight, overlay, 1F, 1F, 1F, 1F, renderPass);
                continue;
            }
            VertexConsumer consumer = scope.begin(renderPass, texture, translucent, cull);
            model.renderToBuffer(poseStack, consumer, packedLight, overlay, 1F, 1F, 1F, 1F, renderPass);
            // Only the ordinary pass is shared with the next piece; glow draws at once, in its place.
            if (renderPass != EnumRenderPass.DEFAULT)
                scope.end();
        }
    }

    /** Poses a model as its wearer moves, on top of the pose copied from the wearer's own model. */
    private void applyWearerPose(T entity, @Nullable EquipmentSlot slot, ModelCustomArmour model, float limbSwing, float limbSwingAmount)
    {
        if (slimArms || entity instanceof ISpeciesSource && SpeciesModels.hasSlimArms(entity))
        {
            model.rightArm.y -= SLIM_ARM_DROP;
            model.leftArm.y -= SLIM_ARM_DROP;
        }
        if (slot != null && entity instanceof IEquipmentPolicy policy && !policy.flansArmorAnimations())
            EquipmentAnimationSupport.restArmor(model);
        EquipmentAnimationSupport.armorPoseSteps(model, entity);
        model.applyUpperBodyPose(entity);
        model.applyLegPose(entity, limbSwing, limbSwingAmount);
    }

    private void setModelPartVisibility(ModelCustomArmour model, EquipmentSlot slot, LivingEntity entity)
    {
        model.setAllVisible(false);

        switch (slot)
        {
            case HEAD -> {
                model.head.visible = true;
                model.hat.visible = entity instanceof Player player && player.isModelPartShown(PlayerModelPart.HAT);
            }
            case CHEST -> {
                model.body.visible = true;
                model.rightArm.visible = true;
                model.leftArm.visible = true;
            }
            case LEGS -> {
                model.body.visible = true;
                model.rightLeg.visible = true;
                model.leftLeg.visible = true;
            }
            case FEET -> {
                model.rightLeg.visible = true;
                model.leftLeg.visible = true;
            }
            default -> {
                // no-op
            }
        }
    }
}
