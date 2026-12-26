package com.flansmodultimate.client.render.item;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GripHeldFramesTest
{
    private static final float EPSILON = 1.0E-4F;

    @Test
    void thrownWeaponFliesTipFirst()
    {
        PoseStack pose = new PoseStack();
        GripHeldFrames.flight(pose, 1.5F);

        assertPosition(GripHeldFrames.TIP_LEAD, 0F, 0F, position(pose, 1.5F));
        assertPosition(GripHeldFrames.TIP_LEAD - 1.5F, 0F, 0F, position(pose, 0F));
    }

    /** The turns are those of the flat handheld item models: 25 degrees at rest and 70 while a throw is charged. */
    @ParameterizedTest
    @CsvSource({"false, 25", "true, 70"})
    void firstPersonFollowsTheFlatItem(boolean chargingThrow, float flatTurn)
    {
        PoseStack model = new PoseStack();
        GripHeldFrames.firstPerson(model);
        GripHeldFrames.lean(model, true, chargingThrow);
        Vector3f direction = position(model, 1F).sub(position(model, 0F)).normalize();

        PoseStack flat = new PoseStack();
        flat.mulPose(Axis.YP.rotationDegrees(-90F));
        flat.mulPose(Axis.ZP.rotationDegrees(flatTurn));
        Vector3f expected = flat.last().pose().transformDirection(new Vector3f(1F, 1F, 0F)).normalize();

        assertPosition(expected.x, expected.y, expected.z, direction);
    }

    @Test
    void chargedThrowTurnsTheWeaponOverInTheFist()
    {
        PoseStack held = new PoseStack();
        GripHeldFrames.lean(held, false, false);
        PoseStack raised = new PoseStack();
        GripHeldFrames.lean(raised, false, true);

        Vector3f heldTip = position(held, 1F);
        assertTrue(heldTip.y > 0.9F);
        assertPosition(-heldTip.x, -heldTip.y, -heldTip.z, position(raised, 1F));
        assertPosition(0F, 0F, 0F, position(raised, 0F));
    }

    @Test
    void droppedWeaponLiesLevel()
    {
        PoseStack pose = new PoseStack();
        GripHeldFrames.ground(pose);
        assertEquals(0F, position(pose, 1F).y, EPSILON);
    }

    private static Vector3f position(PoseStack pose, float height)
    {
        return pose.last().pose().transformPosition(new Vector3f(0F, height, 0F));
    }

    private static void assertPosition(float x, float y, float z, Vector3f actual)
    {
        assertEquals(x, actual.x, EPSILON);
        assertEquals(y, actual.y, EPSILON);
        assertEquals(z, actual.z, EPSILON);
    }
}
