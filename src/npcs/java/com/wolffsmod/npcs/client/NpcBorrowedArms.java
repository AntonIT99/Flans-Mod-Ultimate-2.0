package com.wolffsmod.npcs.client;

import com.flansmodultimate.api.client.equipment.FlansEquipmentRender;
import com.flansmodultimate.api.client.equipment.ModelLimbs;
import com.mojang.blaze3d.vertex.PoseStack;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.entity.EntityCustomNpc;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

/**
 * Aims what an NPC holds while it wears another mob's model. A villager's model is the case that needs it: it is no
 * humanoid model, so the equipment poses never reached it, and the layer that draws what it holds keeps the item in
 * front of its chest whatever its arms do, so such an NPC pointed nothing at its target. A model that crosses its arms
 * until it has a target of its own, an idle illager's above all, is shown the arms the NPC aims in place of the crossed
 * ones it would draw the weapon beside.
 *
 * <p>
 * The model belongs to that mob's own renderer and is shared with every mob of its kind drawn in the world, and a
 * villager's own animation leaves its arms untouched, so the parts are put back the way its renderer left them once the
 * NPC has been drawn. The render thread alone poses, draws and restores, in that order, for one NPC at a time.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class NpcBorrowedArms
{
    /** The name a model gives the one part it draws both arms as, which it shows in place of them while they are crossed. */
    private static final String JOINED_ARMS = "arms";

    /** The model posed for the NPC being drawn, until its render ends. */
    @Nullable
    private static Posed posed;

    /** One borrowed model under an NPC's pose: the parts it writes, as they were, and whether the arms moved at all. */
    private static final class Posed
    {
        private final EntityCustomNpc npc;
        private final ModelLimbs limbs;
        private final ModelPart[] parts;
        private final PartPose[] before;
        private final boolean aiming;
        /** The crossed arms hidden for this render, drawn again once it ends; null while the model showed its own arms. */
        @Nullable
        private final ModelPart crossed;

        private Posed(EntityCustomNpc npc, ModelLimbs limbs, ModelPart[] parts, PartPose[] before, boolean aiming, @Nullable ModelPart crossed)
        {
            this.npc = npc;
            this.limbs = limbs;
            this.parts = parts;
            this.before = before;
            this.aiming = aiming;
            this.crossed = crossed;
        }

        private void restore()
        {
            for (int i = 0; i < parts.length; i++)
                parts[i].loadPose(before[i]);
            // Only a model that showed its crossed arms and hid its own has one here, so what it was is what is put back.
            if (crossed != null)
            {
                crossed.visible = true;
                parts[2].visible = false;
                parts[3].visible = false;
            }
        }
    }

    /**
     * Poses the NPC's arms on the borrowed model, after the model's own animation has run. The model keeps its own
     * animation for everything the equipment poses do not touch.
     */
    public static void pose(EntityModel<?> model, EntityCustomNpc npc)
    {
        // A model left posed by a render that ended early, or by one drawn inside this one, is put back first.
        restore();
        Optional<ModelLimbs> found = FlansEquipmentRender.limbsOf(model);
        if (found.isEmpty())
            return;
        ModelLimbs limbs = found.get();
        HumanoidModel<?> view = limbs.model();
        view.attackTime = model.attackTime;
        view.young = model.young;
        view.riding = model.riding;
        ModelPart[] parts = {view.head, view.hat, view.rightArm, view.leftArm};
        PartPose[] before = {view.head.storePose(), view.hat.storePose(), view.rightArm.storePose(), view.leftArm.storePose()};
        FlansEquipmentRender.applyWeaponPose(view, npc);
        boolean aiming = moved(view.rightArm, before[2]) || moved(view.leftArm, before[3]);
        posed = new Posed(npc, limbs, parts, before, aiming, aiming ? uncross(model, limbs, view) : null);
    }

    /**
     * Shows the arms the NPC aims on a model drawing its own crossed over its chest instead, an idle illager's above all:
     * the model it is borrowed from never turns on a target, so its arms stay crossed while the NPC levels its weapon at
     * one, and the weapon is drawn at a hand that is not there.
     *
     * @return the crossed arms hidden for this render, or null where the model had already put its own arms on show
     */
    @Nullable
    private static ModelPart uncross(EntityModel<?> model, ModelLimbs limbs, HumanoidModel<?> view)
    {
        if (limbs.sharedArms() || view.rightArm.visible || !(model instanceof HierarchicalModel<?> hierarchical))
            return null;
        ModelPart root = hierarchical.root();
        if (!root.hasChild(JOINED_ARMS))
            return null;
        ModelPart crossed = root.getChild(JOINED_ARMS);
        // A model holding the aimed arms themselves under that name has nothing to swap.
        if (!crossed.visible || crossed == view.rightArm || crossed == view.leftArm)
            return null;
        crossed.visible = false;
        view.rightArm.visible = true;
        view.leftArm.visible = true;
        return crossed;
    }

    /** Whether the equipment poses wrote this arm at all; the rotations are compared as they were written, without rounding. */
    @SuppressWarnings("java:S1244") // The question is whether the pose replaced these exact values, not whether they are close.
    private static boolean moved(ModelPart arm, PartPose before)
    {
        return arm.xRot != before.xRot || arm.yRot != before.yRot || arm.zRot != before.zRot;
    }

    /**
     * Draws what the NPC holds at the hands of the borrowed model, in place of a layer that would keep it in front of the
     * model's chest. Joined arms, as a villager's are, hold the main hand alone.
     *
     * @return whether the items were drawn, so that the layer is left out
     */
    public static boolean heldItems(PoseStack pose, MultiBufferSource buffers, int light, EntityCustomNpc npc)
    {
        Posed current = posed;
        if (current == null || current.npc != npc || !current.aiming)
            return false;
        HumanoidArm main = npc.getMainArm();
        FlansEquipmentRender.renderHeldItem(current.limbs, pose, buffers, light, npc, main);
        if (!current.limbs.sharedArms())
            FlansEquipmentRender.renderHeldItem(current.limbs, pose, buffers, light, npc, main.getOpposite());
        return true;
    }

    /**
     * Hands the borrowed model entity the NPC's equipment. Custom NPCs copies it there when it builds that entity and
     * never again, while the mob renderer's own layers and arm poses read it: without this, an NPC that changes weapon
     * goes on being drawn with the one it replaced, and an illager's model goes on posing for it.
     */
    public static void equip(Entity borrowed, EntityCustomNpc npc)
    {
        // An NPC wearing another NPC's skin is handed the live owner by the layers themselves.
        if (!(borrowed instanceof LivingEntity worn) || borrowed instanceof EntityCustomNpc)
            return;
        for (EquipmentSlot slot : EquipmentSlot.values())
        {
            // The same stack the NPC holds, so the next render finds it already there and this costs one comparison.
            ItemStack held = npc.getItemBySlot(slot);
            if (worn.getItemBySlot(slot) != held)
                worn.setItemSlot(slot, held);
        }
    }

    /** Puts the borrowed model back the way its own renderer left it, once the NPC has been drawn. */
    public static void restore()
    {
        Posed current = posed;
        posed = null;
        if (current != null)
            current.restore();
    }
}
