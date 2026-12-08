package com.flansmodultimate.client.model;

import com.flansmodultimate.api.client.equipment.ModelLimbs;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;

import java.util.*;

/**
 * A humanoid view of a two-legged model that is none, built from the parts a vanilla model names: head, body, the arms,
 * whether they are one part or two, and the legs. The view holds the real parts, so posing it poses the model it was
 * built from. One view is kept per model, as models outlive the entities drawn with them.
 */
public final class BorrowedModelLimbs implements ModelLimbs
{
    /** Model pixels per block, as the held-item layer counts them. */
    private static final float PIXELS = 16F;
    /** Where a humanoid arm ends and how deep it is, for an arm drawn with no box of its own. */
    private static final float DEFAULT_LENGTH = 10F;
    private static final float DEFAULT_DEPTH = 2F;
    private static final float DEFAULT_CENTER = 1F;
    /** The names a root part gives the limbs this view needs; a model that names them otherwise is left alone. */
    private static final String HEAD = "head";
    private static final String HAT = "hat";
    private static final String BODY = "body";
    private static final String RIGHT_ARM = "right_arm";
    private static final String LEFT_ARM = "left_arm";
    private static final String RIGHT_LEG = "right_leg";
    private static final String LEFT_LEG = "left_leg";
    private static final String JOINED_ARMS = "arms";
    /** Built views, by the model they were built from; the render thread reads them, and nothing else writes them. */
    private static final Map<EntityModel<?>, Optional<ModelLimbs>> VIEWS = Collections.synchronizedMap(new WeakHashMap<>());

    private final HumanoidModel<?> model;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final boolean sharedArms;
    private final Hand rightHand;
    private final Hand leftHand;

    /** Where an arm holds its item, in model pixels: the middle of its box across, how far it reaches down, and its depth. */
    private record Hand(float center, float depth, float length)
    {}

    private BorrowedModelLimbs(HumanoidModel<?> model, ModelPart rightArm, ModelPart leftArm, boolean sharedArms)
    {
        this.model = model;
        this.rightArm = rightArm;
        this.leftArm = leftArm;
        this.sharedArms = sharedArms;
        rightHand = hand(rightArm, true);
        leftHand = hand(leftArm, false);
    }

    /**
     * @return the limbs of the model, or empty for one this view cannot be built from, such as a four-legged mob's or a
     *         model whose parts carry names of its own
     */
    public static Optional<ModelLimbs> of(EntityModel<?> model)
    {
        return VIEWS.computeIfAbsent(model, BorrowedModelLimbs::build);
    }

    private static Optional<ModelLimbs> build(EntityModel<?> model)
    {
        if (model instanceof HumanoidModel<?> humanoid)
            return Optional.of(new BorrowedModelLimbs(humanoid, humanoid.rightArm, humanoid.leftArm, false));
        if (!(model instanceof HierarchicalModel<?> hierarchical))
            return Optional.empty();
        ModelPart root = hierarchical.root();
        ModelPart head = child(root, HEAD);
        ModelPart body = child(root, BODY);
        ModelPart right = child(root, RIGHT_ARM);
        ModelPart left = child(root, LEFT_ARM);
        boolean shared = right == null || left == null;
        if (shared)
        {
            right = child(root, JOINED_ARMS);
            left = right;
        }
        if (head == null || body == null || right == null)
            return Optional.empty();
        // Only a hat beside the head is copied from it; one drawn below the head already follows it.
        Map<String, ModelPart> parts = Map.of(HEAD, head, HAT, spare(child(root, HAT)), BODY, body, RIGHT_ARM, right, LEFT_ARM, left, RIGHT_LEG, spare(child(root, RIGHT_LEG)), LEFT_LEG,
            spare(child(root, LEFT_LEG)));
        return Optional.of(new BorrowedModelLimbs(new HumanoidModel<LivingEntity>(new ModelPart(List.of(), parts)), right, left, shared));
    }

    @Nullable
    private static ModelPart child(ModelPart parent, String name)
    {
        return parent.hasChild(name) ? parent.getChild(name) : null;
    }

    /** A part of its own for a limb the model does not draw, so that whatever is written to it is simply not shown. */
    private static ModelPart spare(@Nullable ModelPart part)
    {
        return part == null ? new ModelPart(List.of(), Map.of()) : part;
    }

    /** Reads the hand off the arm's own boxes; joined arms hold the main hand at the outer edge of the box on that side. */
    private static Hand hand(ModelPart arm, boolean right)
    {
        List<ModelPart.Cube> boxes = new ArrayList<>();
        arm.visit(new PoseStack(), (pose, path, index, box) ->
        {
            if (path.isEmpty())
                boxes.add(box);
        });
        if (boxes.isEmpty())
            return new Hand(right ? -DEFAULT_CENTER : DEFAULT_CENTER, DEFAULT_DEPTH, DEFAULT_LENGTH);
        float depth = DEFAULT_DEPTH;
        float length = 0F;
        float center = right ? Float.MAX_VALUE : -Float.MAX_VALUE;
        for (ModelPart.Cube box : boxes)
        {
            depth = Math.max(depth, box.maxZ);
            length = Math.max(length, box.maxY);
            float middle = (box.minX + box.maxX) / 2F;
            center = right ? Math.min(center, middle) : Math.max(center, middle);
        }
        return new Hand(center, depth, length);
    }

    @Override
    public HumanoidModel<?> model()
    {
        return model;
    }

    @Override
    public boolean sharedArms()
    {
        return sharedArms;
    }

    @Override
    public void translateToHand(PoseStack pose, HumanoidArm arm)
    {
        boolean right = arm == HumanoidArm.RIGHT;
        Hand hand = right ? rightHand : leftHand;
        (right ? rightArm : leftArm).translateAndRotate(pose);
        pose.mulPose(Axis.XP.rotationDegrees(-90F));
        pose.mulPose(Axis.YP.rotationDegrees(180F));
        pose.translate(-hand.center() / PIXELS, hand.depth() / PIXELS, -hand.length() / PIXELS);
    }
}
