package com.flansmod.client.model;

import com.flansmod.client.tmt.ModelRendererTurbo;
import com.flansmodultimate.client.model.ArmorPatchOverlay;
import com.flansmodultimate.client.model.IFlanTypeModel;
import com.flansmodultimate.client.model.ModelRenderer;
import com.flansmodultimate.client.render.EnumRenderPass;
import com.flansmodultimate.common.guns.GunArmPoses;
import com.flansmodultimate.common.types.ArmorPatch;
import com.flansmodultimate.common.types.ArmorType;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.wolffsmod.api.client.model.IModelRenderer;
import com.wolffsmod.api.client.model.TextureOffset;
import lombok.Getter;
import lombok.Setter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Consumer;

public class ModelCustomArmour extends HumanoidModel<LivingEntity> implements IFlanTypeModel<ArmorType>
{
    // The arm of the player model, in pixels from its shoulder
    private static final float PLAYER_ARM_LENGTH = 12F;
    private static final float PLAYER_HAND_END = 10F;
    private static final float PLAYER_ARM_MIDDLE = 1F;
    // How far an arm of another length is resized to be seen like a player's in first person
    private static final float MIN_ARM_FIT = 0.5F;
    private static final float MAX_ARM_FIT = 2F;

    @Getter
    protected ArmorType type;

    protected ModelRendererTurbo[] headModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] bodyModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] leftArmModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] rightArmModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] leftLegModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] rightLegModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] skirtFrontModel = new ModelRendererTurbo[0]; // Acts like a leg piece, but its pitch is set to the maximum of the two legs
    protected ModelRendererTurbo[] skirtRearModel = new ModelRendererTurbo[0]; // Acts like a leg piece, but its pitch is set to the minimum of the two legs

    // Lower limbs that hang on the arm or leg above them. Their boxes use the same coordinates as that limb's own boxes, so splitting a limb
    // only means moving boxes to another array. They follow the limb rigidly until the model bends them in its own pose.
    protected ModelRendererTurbo[] leftForearmModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] rightForearmModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] leftShinModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] rightShinModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] leftFootModel = new ModelRendererTurbo[0]; // Hangs on the shin
    protected ModelRendererTurbo[] rightFootModel = new ModelRendererTurbo[0]; // Hangs on the shin
    protected ModelRendererTurbo[] hipModel = new ModelRendererTurbo[0]; // Hangs on the body, for a torso that turns at the waist

    /** Boxes of the body that make way for an attached jetpack, see {@link #detachableBackpack}. */
    private ModelRendererTurbo[] backpackModel = new ModelRendererTurbo[0];

    /** Whether a jetpack is attached to the piece that is drawn next, in the place of its own backpack. */
    @Setter
    private boolean backpackHidden;

    /** Where a model that is worn as an attachment sits, in pixels from where it was built. Armour itself has no such offset. */
    @Nullable
    private Vector3f attachmentOffset;
    /** The scale of a model that is worn as an attachment; armour has that of its type. */
    private float attachmentScale = 1F;

    /** The areas of the texture sheet attachments are drawn on, with the faces that show them. */
    private final Map<PatchKey, ArmorPatchOverlay> patchOverlays = new HashMap<>();
    /** The area that is being drawn instead of the whole model. */
    @Nullable
    private ArmorPatchOverlay activeOverlay;

    protected final ModelPart leftForearm = emptyPart();
    protected final ModelPart rightForearm = emptyPart();
    protected final ModelPart leftShin = emptyPart();
    protected final ModelPart rightShin = emptyPart();
    protected final ModelPart leftFoot = emptyPart();
    protected final ModelPart rightFoot = emptyPart();
    protected final ModelPart hips = emptyPart();

    /** Limbs the player model has no counterpart for, in the order they were added. */
    private final List<Joint> joints = new ArrayList<>();
    @Nullable
    private double[] leftArmBounds;
    @Nullable
    private double[] rightArmBounds;

    private final List<ModelRenderer> boxList = new ArrayList<>();
    private final Map<String, TextureOffset> modelTextureMap = new HashMap<>();
    @Getter @Setter
    private ResourceLocation texture;

    @Setter
    private boolean scaleHead = true;
    @Setter
    private float babyYHeadOffset = 16F;
    @Setter
    private float babyZHeadOffset;
    @Setter
    private float babyHeadScale = 2F;
    @Setter
    private float babyBodyScale = 2F;
    @Setter
    private float bodyYOffset = 24F;

    public ModelCustomArmour()
    {
        super(initRoot());
    }

    @Override
    public void setType(ArmorType type)
    {
        this.type = type;
        discardOwnBoxTransforms();
    }

    /**
     * Clears the rotation points and angles the boxes of the wearer's body parts were built with. Legacy Flan's Mod replaced them with those of
     * the body part before every draw, so content packs carry leftovers that never had an effect. Here the body part's transform is applied
     * around the boxes instead, and a leftover would move them a second time. Limbs with joints of their own are not legacy and keep theirs, and
     * so does a part that would collapse into a heap without its rotation points.
     */
    private void discardOwnBoxTransforms()
    {
        for (ModelRendererTurbo[] boxes : new ModelRendererTurbo[][]{headModel, bodyModel, backpackModel, leftArmModel, rightArmModel, leftLegModel, rightLegModel})
        {
            if (isLaidOutByRotationPoints(boxes))
                continue;
            for (ModelRendererTurbo box : boxes)
            {
                if (box == null)
                    continue;
                box.setPosition(0F, 0F, 0F);
                box.rotateAngleX = 0F;
                box.rotateAngleY = 0F;
                box.rotateAngleZ = 0F;
            }
        }
    }

    /**
     * Marks finished boxes of the body as a backpack, which is left out while a jetpack is attached to the armour piece. Call it at the end of
     * the constructor of a model whose backpack is where the jetpack goes.
     */
    protected void detachableBackpack(int firstBox, int lastBox)
    {
        backpackModel = Arrays.copyOfRange(bodyModel, firstBox, lastBox + 1);
        List<ModelRendererTurbo> body = new ArrayList<>(Arrays.asList(bodyModel));
        body.subList(firstBox, lastBox + 1).clear();
        bodyModel = body.toArray(ModelRendererTurbo[]::new);
    }

    /** Prepares a model that is worn as an attachment for being drawn next on a piece of armour. */
    public void setAttachment(@Nullable Vector3f offset, float scale)
    {
        attachmentOffset = offset;
        attachmentScale = scale;
    }

    private float modelScale()
    {
        return type != null ? type.getModelScale() : attachmentScale;
    }

    /** Moves an attachment along with the body part it is on; the pose stack must be at that part. */
    private void applyAttachmentOffset(PoseStack poseStack)
    {
        if (attachmentOffset != null)
            poseStack.translate(attachmentOffset.x / 16F, attachmentOffset.y / 16F, attachmentOffset.z / 16F);
    }

    /** Whether all boxes of a part were built at the origin, so that only their rotation points tell them apart. */
    private static boolean isLaidOutByRotationPoints(ModelRendererTurbo[] boxes)
    {
        int count = 0;
        for (ModelRendererTurbo box : boxes)
        {
            if (box == null)
                continue;
            if (!box.isBuiltAtOrigin())
                return false;
            count++;
        }
        return count > 1;
    }

    private static ModelPart initRoot()
    {
        Map<String, ModelPart> children = new HashMap<>();
        children.put("head", emptyPart());
        children.put("hat", emptyPart());
        children.put("body", emptyPart());
        children.put("right_arm", emptyPart());
        children.put("left_arm", emptyPart());
        children.put("right_leg", emptyPart());
        children.put("left_leg", emptyPart());
        return new ModelPart(new ArrayList<>(), children);
    }

    private static ModelPart emptyPart()
    {
        return new ModelPart(new ArrayList<>(), new HashMap<>());
    }

    /** Boxes that hang on the last part of a chain, which starts at the wearer's body part. */
    private record Joint(ModelRendererTurbo[] models, ModelPart[] chain)
    {}

    /**
     * Adds a limb the player model has no counterpart for, such as a third leg. Its boxes use the coordinates of the part at the start of the
     * chain, and it follows that part rigidly until the model turns it in its own pose.
     *
     * @param models
     *            the boxes of the limb
     * @param parents
     *            the parts it hangs on, from the wearer's body part outwards
     * @return the new part, to be turned around its joint with {@link #turn}
     */
    protected ModelPart addJoint(ModelRendererTurbo[] models, ModelPart... parents)
    {
        ModelPart[] chain = Arrays.copyOf(parents, parents.length + 1);
        chain[parents.length] = emptyPart();
        joints.add(new Joint(models, chain));
        return chain[parents.length];
    }

    /**
     * Whether this model moves by joints and a stance of its own instead of the player model's. Then {@link #poseUpperBody} and
     * {@link #poseLegs} run after the wearer's pose has been copied, and what the wearer holds follows the arms of this model.
     */
    public boolean hasOwnPose()
    {
        return false;
    }

    /**
     * Turns the copied pose of the wearer's head, body and arms into this model's own. It also runs on its own to find the hands before the
     * armour is drawn, so it may read the copied leg rotations but must not depend on {@link #poseLegs}.
     */
    protected void poseUpperBody(LivingEntity wearer)
    {
        // The player model's pose is kept by default.
    }

    /** Turns the copied pose of the wearer's legs into this model's own; runs after {@link #poseUpperBody}. */
    protected void poseLegs(LivingEntity wearer, float limbSwing, float limbSwingAmount)
    {
        // The player model's pose is kept by default.
    }

    /** Applies this model's own pose of the parts that carry the hands. The wearer's pose must have just been copied. */
    public final void applyUpperBodyPose(LivingEntity wearer)
    {
        if (!hasOwnPose())
            return;
        // Custom NPCs lean the parts of a crouching wearer without telling the model.
        crouching |= wearer != null && wearer.isCrouching();
        resetOwnPose();
        if (canUseOwnPose())
            poseUpperBody(wearer);
    }

    /** Lets every limb with a joint of its own follow the wearer's body part rigidly. A model that keeps more of its pose than that takes it back here as well. */
    public void resetOwnPose()
    {
        for (ModelPart part : new ModelPart[]{leftForearm, rightForearm, leftShin, rightShin, leftFoot, rightFoot, hips})
            part.loadPose(PartPose.ZERO);
        for (Joint joint : joints)
            joint.chain()[joint.chain().length - 1].loadPose(PartPose.ZERO);
    }

    /** Applies this model's own pose of the legs, after {@link #applyUpperBodyPose}. */
    public final void applyLegPose(LivingEntity wearer, float limbSwing, float limbSwingAmount)
    {
        if (canUseOwnPose())
            poseLegs(wearer, limbSwing, limbSwingAmount);
    }

    /** Babies and wearers whose body parts are resized individually keep the player model's joints, which their armour is scaled around. */
    private boolean canUseOwnPose()
    {
        if (!hasOwnPose() || young)
            return false;
        for (ModelPart part : new ModelPart[]{head, body, rightArm, leftArm, rightLeg, leftLeg})
            if (part.xScale != 1F || part.yScale != 1F || part.zScale != 1F)
                return false;
        return true;
    }

    /** Moves the pose stack to the hand of this model's posed arm, as {@link HumanoidModel#translateToHand} does for a straight arm. */
    public void translateToModelHand(PoseStack poseStack, HumanoidArm side)
    {
        boolean left = side == HumanoidArm.LEFT;
        (left ? leftArm : rightArm).translateAndRotate(poseStack);
        (left ? leftForearm : rightForearm).translateAndRotate(poseStack);
    }

    /** Whether the arms of this model are its own, so that a held item has to follow them. */
    public boolean hasOwnArms()
    {
        return hasOwnPose() && (rightArmModel.length > 0 || leftArmModel.length > 0);
    }

    /** Whether the wearer holds this arm up with a gun, a shield or an item in use, as opposed to letting it hang or swing. */
    protected static boolean isArmRaised(LivingEntity wearer, HumanoidArm side)
    {
        InteractionHand hand = side == wearer.getMainArm() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        GunArmPoses.Arm pose = GunArmPoses.resolve(wearer).get(hand);
        return pose != GunArmPoses.Arm.NONE && pose != GunArmPoses.Arm.RELAXED || wearer.isUsingItem() && wearer.getUsedItemHand() == hand;
    }

    /** Whether this arm is free and reaches across to support the gun or blocking weapon raised in the other hand. */
    protected static boolean isArmSupporting(LivingEntity wearer, HumanoidArm side)
    {
        InteractionHand hand = side == wearer.getMainArm() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        InteractionHand other = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        GunArmPoses.Result poses = GunArmPoses.resolve(wearer);
        return poses.get(hand) == GunArmPoses.Arm.SUPPORT || poses.get(hand) == GunArmPoses.Arm.GUARD_SUPPORT || poses.get(other) == GunArmPoses.Arm.BOW;
    }

    /**
     * Hangs the head, an arm or a leg on a joint of the body and lets it turn around that joint, keeping its rotation.
     *
     * @param joint
     *            the joint in the coordinates the whole model is drawn in, standing upright with the feet at 24
     */
    protected void attachToBody(ModelPart part, Vector3f joint)
    {
        Vector3f position = rotation(body).transform(scaled(joint, null)).add(body.x, body.y, body.z);
        Vector3f arm = rotation(part).transform(scaled(joint, part));
        part.setPos(position.x - arm.x, position.y - arm.y, position.z - arm.z);
    }

    /**
     * Bends a forearm, shin or foot around its joint, relative to the part it hangs on.
     *
     * @param limb
     *            the arm or leg the part belongs to
     * @param joint
     *            the joint in the same coordinates as for {@link #attachToBody}
     */
    protected void bend(ModelPart part, ModelPart limb, Vector3f joint, float angle)
    {
        turn(part, limb, joint, new Quaternionf().rotationX(angle));
    }

    /**
     * Turns a part around its joint in any direction, relative to the part it hangs on.
     *
     * @param base
     *            the wearer's body part whose coordinates the boxes of the part use
     * @param joint
     *            the joint in the same coordinates as for {@link #attachToBody}
     */
    protected void turn(ModelPart part, ModelPart base, Vector3f joint, Quaternionf rotation)
    {
        Vector3f local = scaled(joint, base);
        setRotation(part, rotation);
        Vector3f turned = rotation(part).transform(new Vector3f(local));
        part.setPos(local.x - turned.x, local.y - turned.y, local.z - turned.z);
    }

    /** A joint relative to the point the player model turns the given part around, which its boxes are drawn from. */
    private Vector3f scaled(Vector3f joint, @Nullable ModelPart part)
    {
        Vector3f local = new Vector3f(joint);
        if (part == rightArm || part == leftArm)
            local.sub(part == leftArm ? 5F : -5F, 2F, 0F);
        else if (part == rightLeg || part == leftLeg)
            local.sub(part == leftLeg ? 1.9F : -1.9F, 12F, 0F);
        return local.mul(modelScale());
    }

    protected static Quaternionf rotation(ModelPart part)
    {
        return new Quaternionf().rotationZYX(part.zRot, part.yRot, part.xRot);
    }

    protected static void setRotation(ModelPart part, Quaternionf rotation)
    {
        // Not Quaternionf's own conversion, which is wrong in the JOML version Minecraft ships with.
        Vector3f angles = rotation.get(new Matrix3f()).getEulerAnglesZYX(new Vector3f());
        part.setRotation(angles.x, angles.y, angles.z);
    }

    @Override
    public void addModelBox(IModelRenderer modelRenderer)
    {
        if (!(modelRenderer instanceof ModelRenderer renderer))
            throw new IllegalArgumentException("Unsupported model renderer implementation: " + modelRenderer);
        boxList.add(renderer);
    }

    @Override
    public void forEachModelBox(Consumer<IModelRenderer> action)
    {
        boxList.forEach(action);
    }

    @Override
    public TextureOffset getTextureOffset(String partName)
    {
        return modelTextureMap.get(partName);
    }

    @Override
    public void setTextureOffset(String partName, int x, int y)
    {
        modelTextureMap.put(partName, new TextureOffset(x, y));
    }

    @Override
    public ModelRenderer getRandomModelBox(Random rand)
    {
        return boxList.get(rand.nextInt(boxList.size()));
    }

    @Override
    public Class<ArmorType> typeClass()
    {
        return ArmorType.class;
    }

    /** An area of the texture sheet, and how far above the cloth its faces lie. */
    private record PatchKey(ArmorPatch.Area area, float lift)
    {}

    /** @return the faces that show an area of the texture sheet to a viewer that many blocks away, found when they are first drawn */
    public ArmorPatchOverlay getPatchOverlay(ArmorPatch.Area area, double distance)
    {
        return patchOverlays.computeIfAbsent(new PatchKey(area, ArmorPatchOverlay.liftAt(distance)), key -> new ArmorPatchOverlay(key.area, key.lift));
    }

    /** Draws only the faces of an overlay in the pose of the model, for the ordinary pass of its small image. */
    @SuppressWarnings("java:S107") // Passes the renderer's usual arguments on.
    public void renderPatch(ArmorPatchOverlay overlay, PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green, float blue)
    {
        activeOverlay = overlay;
        try
        {
            renderToBuffer(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, 1F, EnumRenderPass.DEFAULT);
        }
        finally
        {
            activeOverlay = null;
        }
    }

    public void renderToBuffer(@NotNull PoseStack poseStack, @NotNull VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green, float blue, float alpha,
        EnumRenderPass renderPass)
    {
        float modelScale = modelScale();

        if (young)
        {
            poseStack.pushPose();
            if (scaleHead)
            {
                float f = 1.5F / babyHeadScale;
                poseStack.scale(f, f, f);
            }
            poseStack.translate(0.0F, babyYHeadOffset * 0.0625F, babyZHeadOffset * 0.0625F);
            renderHeadModels(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, modelScale, renderPass);
            poseStack.popPose();

            poseStack.pushPose();
            float f1 = 1.0F / babyBodyScale;
            poseStack.scale(f1, f1, f1);
            poseStack.translate(0.0F, bodyYOffset * 0.0625F, 0.0F);
            renderBodyModels(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, modelScale, renderPass);
            poseStack.popPose();
        }
        else
        {
            renderHeadModels(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, modelScale, renderPass);
            renderBodyModels(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, modelScale, renderPass);
        }
    }

    protected void renderHeadModels(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float pRed, float pGreen, float pBlue, float pAlpha, float modelScale,
        EnumRenderPass renderPass)
    {
        render(headModel, head, poseStack, vertexConsumer, packedLight, packedOverlay, pRed, pGreen, pBlue, pAlpha, modelScale, renderPass);
    }

    protected void renderBodyModels(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float pRed, float pGreen, float pBlue, float pAlpha, float modelScale,
        EnumRenderPass renderPass)
    {
        render(bodyModel, body, poseStack, vertexConsumer, packedLight, packedOverlay, pRed, pGreen, pBlue, pAlpha, modelScale, renderPass);
        if (!backpackHidden)
            render(backpackModel, body, poseStack, vertexConsumer, packedLight, packedOverlay, pRed, pGreen, pBlue, pAlpha, modelScale, renderPass);
        render(leftArmModel, leftArm, poseStack, vertexConsumer, packedLight, packedOverlay, pRed, pGreen, pBlue, pAlpha, modelScale, renderPass);
        render(rightArmModel, rightArm, poseStack, vertexConsumer, packedLight, packedOverlay, pRed, pGreen, pBlue, pAlpha, modelScale, renderPass);
        render(leftLegModel, leftLeg, poseStack, vertexConsumer, packedLight, packedOverlay, pRed, pGreen, pBlue, pAlpha, modelScale, renderPass);
        render(rightLegModel, rightLeg, poseStack, vertexConsumer, packedLight, packedOverlay, pRed, pGreen, pBlue, pAlpha, modelScale, renderPass);
        renderJoint(leftForearmModel, poseStack, vertexConsumer, packedLight, packedOverlay, pRed, pGreen, pBlue, pAlpha, modelScale, renderPass, leftArm, leftForearm);
        renderJoint(rightForearmModel, poseStack, vertexConsumer, packedLight, packedOverlay, pRed, pGreen, pBlue, pAlpha, modelScale, renderPass, rightArm, rightForearm);
        renderJoint(leftShinModel, poseStack, vertexConsumer, packedLight, packedOverlay, pRed, pGreen, pBlue, pAlpha, modelScale, renderPass, leftLeg, leftShin);
        renderJoint(rightShinModel, poseStack, vertexConsumer, packedLight, packedOverlay, pRed, pGreen, pBlue, pAlpha, modelScale, renderPass, rightLeg, rightShin);
        renderJoint(leftFootModel, poseStack, vertexConsumer, packedLight, packedOverlay, pRed, pGreen, pBlue, pAlpha, modelScale, renderPass, leftLeg, leftShin, leftFoot);
        renderJoint(rightFootModel, poseStack, vertexConsumer, packedLight, packedOverlay, pRed, pGreen, pBlue, pAlpha, modelScale, renderPass, rightLeg, rightShin, rightFoot);
        renderJoint(hipModel, poseStack, vertexConsumer, packedLight, packedOverlay, pRed, pGreen, pBlue, pAlpha, modelScale, renderPass, body, hips);
        for (Joint joint : joints)
            renderJoint(joint.models(), poseStack, vertexConsumer, packedLight, packedOverlay, pRed, pGreen, pBlue, pAlpha, modelScale, renderPass, joint.chain());
        ModelRendererTurbo[] skirtFront = ArmorPatchOverlay.select(activeOverlay, skirtFrontModel);
        for (ModelRendererTurbo mod : skirtFront)
        {
            mod.rotationPointX = (leftLeg.x + rightLeg.x) / 2F / modelScale;
            mod.rotationPointY = (leftLeg.y + rightLeg.y) / 2F / modelScale;
            mod.rotationPointZ = (leftLeg.z + rightLeg.z) / 2F / modelScale;
        }
        ModelRendererTurbo.renderRotated(skirtFront, Math.min(leftLeg.xRot, rightLeg.xRot), leftLeg.yRot, leftLeg.zRot, poseStack, vertexConsumer, packedLight, packedOverlay, pRed, pGreen, pBlue,
            pAlpha, modelScale, renderPass, false);
        ModelRendererTurbo[] skirtRear = ArmorPatchOverlay.select(activeOverlay, skirtRearModel);
        for (ModelRendererTurbo mod : skirtRear)
        {
            mod.rotationPointX = (leftLeg.x + rightLeg.x) / 2F / modelScale;
            mod.rotationPointY = (leftLeg.y + rightLeg.y) / 2F / modelScale;
            mod.rotationPointZ = (leftLeg.z + rightLeg.z) / 2F / modelScale;
        }
        ModelRendererTurbo.renderRotated(skirtRear, Math.max(leftLeg.xRot, rightLeg.xRot), leftLeg.yRot, leftLeg.zRot, poseStack, vertexConsumer, packedLight, packedOverlay, pRed, pGreen, pBlue,
            pAlpha, modelScale, renderPass, false);
    }

    /**
     * Draws only one arm and what hangs on it, held out straight as an arm of the player model is in first person.
     *
     * @param placed
     *            the arm of the player model, posed as it is drawn
     */
    @SuppressWarnings("java:S107") // Passes the renderer's usual arguments on.
    public void renderArm(HumanoidArm side, ModelPart placed, PoseStack poseStack, VertexConsumer consumer, int packedLight, int packedOverlay, EnumRenderPass renderPass)
    {
        boolean left = side == HumanoidArm.LEFT;
        ModelPart arm = left ? leftArm : rightArm;
        ModelPart forearm = left ? leftForearm : rightForearm;
        float scale = modelScale();
        arm.copyFrom(placed);
        forearm.loadPose(PartPose.ZERO);
        render(left ? leftArmModel : rightArmModel, arm, poseStack, consumer, packedLight, packedOverlay, 1F, 1F, 1F, 1F, scale, renderPass);
        renderJoint(left ? leftForearmModel : rightForearmModel, poseStack, consumer, packedLight, packedOverlay, 1F, 1F, 1F, 1F, scale, renderPass, arm, forearm);
        for (Joint joint : joints)
        {
            if (joint.chain()[0] != arm)
                continue;
            for (int i = 1; i < joint.chain().length; i++)
                joint.chain()[i].loadPose(PartPose.ZERO);
            renderJoint(joint.models(), poseStack, consumer, packedLight, packedOverlay, 1F, 1F, 1F, 1F, scale, renderPass, joint.chain());
        }
    }

    /**
     * Moves the pose stack from the arm of the player model to where {@link #renderArm} draws an arm of this model in its place. The arm
     * of another body has its shoulder elsewhere and a length of its own, so it is laid along the player's with the hands at the same end.
     */
    public void fitToPlayerArm(HumanoidArm side, PoseStack poseStack)
    {
        double[] bounds = armBounds(side);
        if (bounds == null)
            return;
        float drawn = modelScale();
        float length = (float) (bounds[4] - bounds[1]) * drawn;
        float fit = length <= 0F ? 1F : Mth.clamp(PLAYER_ARM_LENGTH / length, MIN_ARM_FIT, MAX_ARM_FIT);
        float middle = side == HumanoidArm.LEFT ? PLAYER_ARM_MIDDLE : -PLAYER_ARM_MIDDLE;
        float size = drawn * fit;
        poseStack.translate((middle - size * (float) (bounds[0] + bounds[3]) / 2F) / 16F, (PLAYER_HAND_END - size * (float) bounds[4]) / 16F, -size * (float) (bounds[2] + bounds[5]) / 2F / 16F);
        poseStack.scale(fit, fit, fit);
    }

    /** The space an arm takes held out straight, in the coordinates of its boxes, or null when this model has none on that side. */
    @Nullable
    private double[] armBounds(HumanoidArm side)
    {
        boolean left = side == HumanoidArm.LEFT;
        double[] known = left ? leftArmBounds : rightArmBounds;
        if (known != null)
            return known;
        ModelPart arm = left ? leftArm : rightArm;
        double[] bounds = growBounds(growBounds(null, left ? leftArmModel : rightArmModel), left ? leftForearmModel : rightForearmModel);
        for (Joint joint : joints)
        {
            if (joint.chain()[0] == arm)
                bounds = growBounds(bounds, joint.models());
        }
        if (left)
            leftArmBounds = bounds;
        else
            rightArmBounds = bounds;
        return bounds;
    }

    @Nullable
    private static double[] growBounds(@Nullable double[] bounds, ModelRendererTurbo[] boxes)
    {
        double[] grown = bounds;
        for (ModelRendererTurbo box : boxes)
        {
            double[] taken = box == null ? null : box.restBounds();
            if (grown == null)
                grown = taken;
            for (int axis = 0; taken != null && axis < 3; axis++)
            {
                grown[axis] = Math.min(grown[axis], taken[axis]);
                grown[axis + 3] = Math.max(grown[axis + 3], taken[axis + 3]);
            }
        }
        return grown;
    }

    /** Draws the pieces of a lower limb under the chain of parts it hangs on. */
    @SuppressWarnings("java:S107") // Passes the renderer's usual arguments on.
    private void renderJoint(ModelRendererTurbo[] models, PoseStack poseStack, VertexConsumer consumer, int packedLight, int packedOverlay, float red, float green, float blue, float alpha,
        float scale, EnumRenderPass renderPass, ModelPart... chain)
    {
        ModelRendererTurbo[] drawn = ArmorPatchOverlay.select(activeOverlay, models);
        if (drawn.length == 0)
            return;

        poseStack.pushPose();
        for (ModelPart part : chain)
            part.translateAndRotate(poseStack);
        applyAttachmentOffset(poseStack);
        ModelRendererTurbo.renderArray(drawn, poseStack, consumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass, false);
        poseStack.popPose();
    }

    /**
     * Draws the pieces of one body part under that part's transform. The array goes to the shared renderer as a whole, so
     * batched geometry is drawn from its compact per-array cache instead of walking every box again each frame, exactly as
     * driveable parts are.
     */
    public void render(ModelRendererTurbo[] models, ModelPart bodyPart, PoseStack poseStack, VertexConsumer pBuffer, int packedLight, int packedOverlay, float pRed, float pGreen, float pBlue,
        float pAlpha, float scale, EnumRenderPass renderPass)
    {
        ModelRendererTurbo[] drawn = ArmorPatchOverlay.select(activeOverlay, models);
        if (drawn.length == 0)
            return;

        poseStack.pushPose();
        bodyPart.translateAndRotate(poseStack);
        applyAttachmentOffset(poseStack);
        ModelRendererTurbo.renderArray(drawn, poseStack, pBuffer, packedLight, packedOverlay, pRed, pGreen, pBlue, pAlpha, scale, renderPass, false);
        poseStack.popPose();
    }
}
