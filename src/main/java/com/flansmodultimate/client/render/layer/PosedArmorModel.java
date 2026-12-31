package com.flansmodultimate.client.render.layer;

import com.flansmodultimate.platform.client.SelfDrawnArmorModel;
import com.mojang.blaze3d.vertex.PoseStack;
import org.jetbrains.annotations.NotNull;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.EnumMap;
import java.util.Map;

/**
 * Stands for one worn piece of Flan armour towards a mod that draws bodies itself. That mod poses this model as it would
 * vanilla armour and draws it, which draws the piece with its paintjob and attachments in that pose. Render thread only.
 */
// The parents are those every humanoid model of the game has.
@SuppressWarnings("java:S110")
public final class PosedArmorModel extends SelfDrawnArmorModel
{
    /** One model for each slot: whoever asks for a model draws it before asking for the next one of that slot. */
    private static final Map<EquipmentSlot, PosedArmorModel> MODELS = new EnumMap<>(EquipmentSlot.class);

    private final EquipmentSlot slot;
    private final CustomArmorLayer<LivingEntity, HumanoidModel<LivingEntity>> layer = CustomArmorLayer.withFixedPose(new Parent());
    private LivingEntity wearer;
    private ItemStack piece = ItemStack.EMPTY;

    /** Hands the pose of this model to the armour layer. */
    private final class Parent implements RenderLayerParent<LivingEntity, HumanoidModel<LivingEntity>>
    {
        @Override
        @NotNull
        public HumanoidModel<LivingEntity> getModel()
        {
            return PosedArmorModel.this;
        }

        @Override
        @NotNull
        public ResourceLocation getTextureLocation(@NotNull LivingEntity entity)
        {
            // Only parts of the body itself use the skin, and those are not drawn here.
            return MissingTextureAtlasSprite.getLocation();
        }
    }

    private PosedArmorModel(EquipmentSlot slot)
    {
        super(LayerDefinition.create(HumanoidModel.createMesh(CubeDeformation.NONE, 0F), 64, 32).bakeRoot());
        this.slot = slot;
    }

    /**
     * @param wearer
     *            who wears the piece, or an entity that stands in for them
     */
    public static PosedArmorModel of(LivingEntity wearer, ItemStack piece, EquipmentSlot slot)
    {
        PosedArmorModel model = MODELS.computeIfAbsent(slot, PosedArmorModel::new);
        model.wearer = wearer;
        model.piece = piece;
        return model;
    }

    /** Lets go of the last wearers, whose level is being left. */
    public static void clear()
    {
        MODELS.clear();
    }

    @Override
    protected void draw(PoseStack poseStack, int packedLight, int packedOverlay)
    {
        layer.renderPosed(poseStack, Minecraft.getInstance().renderBuffers().bufferSource(), wearer, slot, piece, packedLight, packedOverlay);
    }
}
