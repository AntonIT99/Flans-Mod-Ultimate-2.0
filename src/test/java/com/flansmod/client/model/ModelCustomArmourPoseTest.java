package com.flansmod.client.model;

import com.flansmod.client.tmt.ModelRendererTurbo;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ModelCustomArmourPoseTest
{
    private static final float EPSILON = 1.0E-4F;
    private static final Vector3f SHOULDER = new Vector3f(-4.75F, 1F, 0.5F);
    private static final Vector3f ELBOW = new Vector3f(-5F, 6F, 0.5F);

    private static class JointedArmour extends ModelCustomArmour
    {
        private float elbowAngle;

        @Override
        public boolean hasOwnPose()
        {
            return true;
        }

        @Override
        protected void poseUpperBody(LivingEntity wearer)
        {
            attachToBody(rightArm, SHOULDER);
            bend(rightForearm, rightArm, ELBOW, elbowAngle);
        }
    }

    /** Where a point of the right arm, given in whole-model coordinates at rest, ends up. */
    private static Vector3f place(Vector3f point, ModelPart... chain)
    {
        PoseStack pose = new PoseStack();
        for (ModelPart part : chain)
            part.translateAndRotate(pose);
        return pose.last().pose().transformPosition(new Vector3f(point).sub(-5F, 2F, 0F).div(16F)).mul(16F);
    }

    private static void assertPoint(Vector3f expected, Vector3f actual)
    {
        assertEquals(0F, expected.distance(actual), EPSILON, () -> expected + " but was " + actual);
    }

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    private static JointedArmour armour()
    {
        JointedArmour model = new JointedArmour();
        model.young = false;
        model.rightArm.setPos(-5F, 2F, 0F);
        return model;
    }

    @Test
    void armsTurnAroundTheirOwnShoulderAndElbow()
    {
        JointedArmour model = armour();
        model.rightArm.setRotation(-1.2F, 0.3F, 0.1F);
        model.elbowAngle = -0.8F;
        model.applyUpperBodyPose(null);

        assertPoint(SHOULDER, place(SHOULDER, model.rightArm));
        assertPoint(place(ELBOW, model.rightArm), place(ELBOW, model.rightArm, model.rightForearm));
    }

    @Test
    void crouchesWithAWearerWhoseModelDoesNotSaySo()
    {
        LivingEntity wearer = mock(LivingEntity.class);
        when(wearer.isCrouching()).thenReturn(true);
        JointedArmour model = armour();
        model.applyUpperBodyPose(wearer);

        assertTrue(model.crouching);
    }

    @Test
    void shouldersFollowALeaningBody()
    {
        JointedArmour model = armour();
        model.body.setPos(0F, 3.2F, 0F);
        model.body.xRot = 0.5F;
        model.applyUpperBodyPose(null);

        Vector3f expected = new Vector3f(SHOULDER).rotateX(0.5F).add(0F, 3.2F, 0F);
        assertPoint(expected, place(SHOULDER, model.rightArm));
    }

    @Test
    void theHandFollowsTheBentForearm()
    {
        JointedArmour model = armour();
        model.elbowAngle = -(float) Math.PI / 2F;
        model.applyUpperBodyPose(null);
        PoseStack hand = new PoseStack();
        model.translateToModelHand(hand, HumanoidArm.RIGHT);

        // Ten pixels down the straight arm is six below the elbow, which now points forward.
        Vector3f grip = hand.last().pose().transformPosition(new Vector3f(0F, 10F, 0.5F).div(16F)).mul(16F);
        assertPoint(new Vector3f(-5F, 6F, -5.5F), grip);
    }

    @Test
    void babiesAndModelsWithoutAPoseKeepTheCopiedOne()
    {
        JointedArmour model = armour();
        model.elbowAngle = -0.8F;
        model.applyUpperBodyPose(null);
        model.young = true;
        model.rightArm.setPos(-5F, 2F, 0F);
        model.applyUpperBodyPose(null);

        assertPoint(new Vector3f(-5F, 2F, 0F), new Vector3f(model.rightArm.x, model.rightArm.y, model.rightArm.z));
        assertPoint(ELBOW, place(ELBOW, model.rightArm, model.rightForearm));
        assertEquals(0F, model.rightForearm.xRot, EPSILON);
        assertFalse(new ModelCustomArmour().hasOwnArms());
    }

    @Test
    void addedLimbsTurnAroundTheirJointAndFollowTheirParents()
    {
        Vector3f hip = new Vector3f(0F, 13F, 3F);
        Vector3f knee = new Vector3f(0F, 15F, 10F);
        JointedArmour model = armour();
        ModelPart thigh = model.addJoint(new ModelRendererTurbo[0], model.body);
        ModelPart calf = model.addJoint(new ModelRendererTurbo[0], model.body, thigh);
        model.body.setPos(0F, 3F, 0F);
        model.body.yRot = 0.4F;
        Quaternionf rotation = new Quaternionf().rotationXYZ(0.7F, -0.4F, 0.3F);
        model.turn(thigh, model.body, hip, rotation);
        model.turn(calf, thigh, knee, new Quaternionf().rotationX(-0.9F));

        assertPoint(placeOnBody(hip, model.body), placeOnBody(hip, model.body, thigh));
        assertPoint(placeOnBody(knee, model.body, thigh), placeOnBody(knee, model.body, thigh, calf));
        assertPoint(new Vector3f(knee).sub(hip).rotate(rotation).add(hip), placeOnBody(knee, thigh));

        model.applyUpperBodyPose(null);
        assertPoint(knee, placeOnBody(knee, thigh, calf));
    }

    @Test
    void leftoverBoxTransformsOfLegacyPacksDoNotMoveTheBoxes()
    {
        ModelCustomArmour model = new ModelCustomArmour();
        ModelRendererTurbo sleeve = new ModelRendererTurbo(model, 0, 0);
        sleeve.addBox(-6.5F, -4.2F, -4.5F, 9, 15, 9);
        double[] expected = sleeve.restBounds();
        sleeve.setRotationPoint(-16.5F, 0.2F, -4.5F);
        sleeve.rotateAngleZ = 0.5F;
        model.rightArmModel = new ModelRendererTurbo[]{sleeve, null};

        model.setType(null);

        assertNotNull(expected);
        assertArrayEquals(expected, sleeve.restBounds(), EPSILON);
    }

    @Test
    void partsLaidOutByRotationPointsAloneKeepThem()
    {
        ModelCustomArmour model = new ModelCustomArmour();
        ModelRendererTurbo earpiece = new ModelRendererTurbo(model, 0, 0);
        earpiece.addBox(0F, 0F, 0F, 1, 2, 4);
        earpiece.setRotationPoint(4F, -6F, -2F);
        ModelRendererTurbo band = new ModelRendererTurbo(model, 0, 0);
        // A shaped box may be cut back from the corner it was built at
        band.addShapeBox(0F, 0F, 0F, 8, 2, 1, 0F, 0F, -1F, 0F, 0F, -1F, 0F, 0F, -1F, 0F, 0F, -1F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F);
        band.setRotationPoint(-4F, -5.5F, 4F);
        model.headModel = new ModelRendererTurbo[]{earpiece, band};

        model.setType(null);

        assertArrayEquals(new double[]{4, -6, -2, 5, -4, 2}, earpiece.restBounds(), EPSILON);
        assertArrayEquals(new double[]{-4, -4.5, 4, 4, -3.5, 5}, band.restBounds(), EPSILON);
    }

    private static Vector3f placeOnBody(Vector3f point, ModelPart... chain)
    {
        PoseStack pose = new PoseStack();
        for (ModelPart part : chain)
            part.translateAndRotate(pose);
        return pose.last().pose().transformPosition(new Vector3f(point).div(16F)).mul(16F);
    }
}
