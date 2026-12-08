package com.wolffsmod.npcs.client;

import com.flansmodultimate.api.client.equipment.FlansEquipmentRender;
import com.flansmodultimate.api.client.equipment.ModelLimbs;
import com.mojang.blaze3d.vertex.PoseStack;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.entity.EntityCustomNpc;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.HumanoidArm;

import java.util.Optional;

/**
 * Aims what an NPC holds while it wears another mob's model. A villager's model is the case that needs it: it is no
 * humanoid model, so the equipment poses never reached it, and the layer that draws what it holds keeps the item in
 * front of its chest whatever its arms do, so such an NPC pointed nothing at its target.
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

        private Posed(EntityCustomNpc npc, ModelLimbs limbs, ModelPart[] parts, PartPose[] before, boolean aiming)
        {
            this.npc = npc;
            this.limbs = limbs;
            this.parts = parts;
            this.before = before;
            this.aiming = aiming;
        }

        private void restore()
        {
            for (int i = 0; i < parts.length; i++)
                parts[i].loadPose(before[i]);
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
        posed = new Posed(npc, limbs, parts, before, moved(view.rightArm, before[2]) || moved(view.leftArm, before[3]));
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

    /** Puts the borrowed model back the way its own renderer left it, once the NPC has been drawn. */
    public static void restore()
    {
        Posed current = posed;
        posed = null;
        if (current != null)
            current.restore();
    }
}
