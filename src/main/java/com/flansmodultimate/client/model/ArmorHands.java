package com.flansmodultimate.client.model;

import com.flansmod.client.model.ModelCustomArmour;
import com.flansmodultimate.api.equipment.IEquipmentPolicy;
import com.flansmodultimate.common.item.CustomArmorItem;
import com.flansmodultimate.common.species.Species;
import com.mojang.blaze3d.vertex.PoseStack;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** Moves held items from the wearer's own hands to those of worn armour, or of a species' body, whose arms have joints of their own. Render thread only. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ArmorHands
{
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.CHEST, EquipmentSlot.HEAD, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    /**
     * Carries a pose that already sits in the wearer's hand over to the armour's hand. Whatever was applied within the hand stays.
     *
     * @param pose
     *            the pose about to draw the held item
     * @param modelPose
     *            the pose the wearer's model is drawn in
     * @param modelNormal
     *            the normals of that pose
     */
    public static void follow(PoseStack pose, Matrix4f modelPose, Matrix3f modelNormal, HumanoidModel<?> wearerModel, LivingEntity wearer, HumanoidArm arm)
    {
        ModelCustomArmour body = SpeciesModels.getFreeBody(wearer);
        // Such an armour stands still while its wearer's arms move, so the item stays with the arms.
        if (body == null && wearer instanceof IEquipmentPolicy policy && !policy.flansArmorAnimations())
            return;
        ModelCustomArmour armor = body == null ? armorWithArms(wearer) : body;
        if (armor == null || !armor.hasOwnArms())
            return;

        copyPose(wearerModel, armor);
        EquipmentAnimationSupport.armorPoseSteps(armor, wearer);
        armor.applyUpperBodyPose(wearer);

        PoseStack from = new PoseStack();
        wearerModel.translateToHand(arm, from);
        PoseStack to = new PoseStack();
        armor.translateToModelHand(to, arm);

        Matrix4f move = new Matrix4f(modelPose).mul(to.last().pose()).mul(from.last().pose().invert(new Matrix4f())).mul(modelPose.invert(new Matrix4f()));
        pose.last().pose().mulLocal(move);
        Matrix3f turn = new Matrix3f(modelNormal).mul(to.last().normal()).mul(from.last().normal().invert(new Matrix3f())).mul(modelNormal.invert(new Matrix3f()));
        pose.last().normal().mulLocal(turn);
    }

    @Nullable
    private static ModelCustomArmour armorWithArms(LivingEntity wearer)
    {
        for (EquipmentSlot slot : SLOTS)
        {
            ItemStack piece = wearer.getItemBySlot(slot);
            if (piece.getItem() instanceof CustomArmorItem item && item.getEquipmentSlot() == slot && !Species.hidesArmor(wearer, slot, piece)
                && ModelCache.getOrLoadArmorModel(item.getConfigType(), wearer) instanceof ModelCustomArmour model && model.hasOwnArms())
                return model;
        }
        return null;
    }

    @SuppressWarnings("unchecked") // Copying a pose never touches the entity a model is typed for.
    private static <T extends LivingEntity> void copyPose(HumanoidModel<T> from, ModelCustomArmour to)
    {
        from.copyPropertiesTo((HumanoidModel<T>) (HumanoidModel<?>) to);
    }
}
