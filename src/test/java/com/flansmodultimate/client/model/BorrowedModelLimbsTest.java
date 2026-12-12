package com.flansmodultimate.client.model;

import com.flansmodultimate.api.client.equipment.ModelLimbs;
import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A villager's model is the case this view exists for: its two arms are one part, it is no humanoid model, and its own
 * renderer holds what it carries in front of its chest rather than at its hands.
 */
class BorrowedModelLimbsTest
{
    private static final float EPSILON = 0.0001F;
    /** The texture the boxes claim; nothing here is drawn, so any size does. */
    private static final int TEXTURE = 64;

    /** A model that names its parts as a villager's does, with the hat below the head rather than beside it. */
    private record Villager(ModelPart root, ModelPart arms, ModelPart hat)
    {}

    private static Villager villager()
    {
        List<ModelPart.Cube> boxes = new ArrayList<>();
        // One box an arm and the piece between them, reaching six pixels below the pivot the two arms share.
        boxes.add(box(-8F, -2F, -2F, 4F, 8F, 4F));
        boxes.add(box(4F, -2F, -2F, 4F, 8F, 4F));
        boxes.add(box(-4F, 2F, -2F, 8F, 4F, 4F));
        ModelPart arms = new ModelPart(boxes, Map.of());
        ModelPart hat = part();
        ModelPart head = new ModelPart(List.of(), Map.of("hat", hat));
        return new Villager(new ModelPart(List.of(), Map.of("head", head, "body", part(), "arms", arms, "right_leg", part(), "left_leg", part())), arms, hat);
    }

    private static ModelPart.Cube box(float x, float y, float z, float width, float height, float depth)
    {
        return new ModelPart.Cube(0, 0, x, y, z, width, height, depth, 0F, 0F, 0F, false, TEXTURE, TEXTURE, Set.of(Direction.values()));
    }

    private static ModelPart part()
    {
        return new ModelPart(List.of(), Map.of());
    }

    private static HierarchicalModel<Entity> model(ModelPart root)
    {
        return new HierarchicalModel<>()
        {
            @Override
            public ModelPart root()
            {
                return root;
            }

            @Override
            public void setupAnim(Entity entity, float limbSwing, float limbSwingAmount, float age, float headYaw, float headPitch)
            {
                // Nothing is animated here; the view built from the parts is what is under test.
            }
        };
    }

    /** @return where the pose stack stands after the limbs have placed it at that hand */
    private static Vector3f hand(ModelLimbs limbs, HumanoidArm arm)
    {
        PoseStack pose = new PoseStack();
        limbs.translateToHand(pose, arm);
        return pose.last().pose().transformPosition(new Vector3f());
    }

    @Test
    void joinedArmsArePosedTogetherAndHoldTheirItemAtTheirOwnLength()
    {
        Villager villager = villager();
        ModelLimbs limbs = BorrowedModelLimbs.of(model(villager.root())).orElseThrow();
        assertTrue(limbs.sharedArms());
        assertSame(villager.arms(), limbs.model().rightArm);
        assertSame(villager.arms(), limbs.model().leftArm);
        // The view holds the real part, so posing it aims the mob.
        limbs.model().rightArm.xRot = 1.5F;
        assertEquals(1.5F, villager.arms().xRot, EPSILON);
        villager.arms().xRot = 0F;
        // Six pixels down the arm and two forward, at the middle of the box on that side, where the vanilla layer puts a hand.
        Vector3f right = hand(limbs, HumanoidArm.RIGHT);
        assertEquals(-6F / 16F, right.x(), EPSILON);
        assertEquals(6F / 16F, right.y(), EPSILON);
        assertEquals(-2F / 16F, right.z(), EPSILON);
        assertEquals(6F / 16F, hand(limbs, HumanoidArm.LEFT).x(), EPSILON);
    }

    @Test
    void aHatBelowTheHeadIsLeftToFollowIt()
    {
        Villager villager = villager();
        HumanoidModel<?> view = BorrowedModelLimbs.of(model(villager.root())).orElseThrow().model();
        // A villager's hat already turns with its head: writing the head's pose onto it a second time would turn it twice.
        assertNotSame(villager.hat(), view.hat);
        assertNotSame(view.head, view.hat);
    }

    @Test
    void aHumanoidModelIsItsOwnViewWithTwoArms()
    {
        HumanoidModel<LivingEntity> humanoid = new HumanoidModel<>(HumanoidModel.createMesh(CubeDeformation.NONE, 0F).getRoot().bake(TEXTURE, TEXTURE));
        ModelLimbs limbs = BorrowedModelLimbs.of(humanoid).orElseThrow();
        assertFalse(limbs.sharedArms());
        assertSame(humanoid, limbs.model());
        // Ten pixels down an arm whose pivot stands five out and two down, as vanilla's own held-item layer reaches.
        Vector3f right = hand(limbs, HumanoidArm.RIGHT);
        assertEquals(-6F / 16F, right.x(), EPSILON);
        assertEquals(12F / 16F, right.y(), EPSILON);
        assertEquals(-2F / 16F, right.z(), EPSILON);
    }

    @Test
    void aModelWithoutArmsIsLeftAlone()
    {
        assertTrue(BorrowedModelLimbs.of(model(new ModelPart(List.of(), Map.of("head", part(), "body", part())))).isEmpty());
    }
}
