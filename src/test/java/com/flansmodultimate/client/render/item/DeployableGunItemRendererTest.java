package com.flansmodultimate.client.render.item;

import com.flansmod.client.model.ModelMG;
import com.flansmod.client.tmt.ModelRendererTurbo;
import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import net.minecraft.world.item.ItemDisplayContext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeployableGunItemRendererTest
{
    private static final float EPSILON = 1.0E-4F;

    /** Legs from the ground up to a barrel that points down negative Z. */
    @Test
    void theGripLiesAtTheHeightOfTheBarrelNearTheRear()
    {
        TestGun model = new TestGun();
        model.aim(-0.5F); // A gun of the same type may just have been drawn aiming up

        HeldDeployableShape shape = HeldDeployableShape.of(model);

        assertEquals(2F, shape.length(), EPSILON);
        assertVector(0F, 0.5F, 0.4F, shape.grip());
        assertVector(0F, 0.3125F, 0F, shape.center());
        assertEquals(0F, shape.yaw());
    }

    @ParameterizedTest
    @CsvSource({"-16, 90, 0.2", "-48, -90, -0.2"})
    void aMountInOnePieceThatLiesAlongXIsTurnedAhead(float startX, float yaw, float gripX)
    {
        HeldDeployableShape shape = HeldDeployableShape.of(new TestMount(startX));

        assertEquals(yaw, shape.yaw());
        assertVector(gripX, 0.25F, 0F, shape.grip());
        Vector3f muzzle = new Vector3f(Math.signum(yaw), 0F, 0F).rotateY((float) Math.toRadians(shape.yaw()));
        assertVector(0F, 0F, -1F, muzzle);
    }

    @Test
    void aModelWithoutPartsHasNothingToDraw()
    {
        assertEquals(0F, HeldDeployableShape.of(new ModelMG()).drawnSize(1F));
    }

    @ParameterizedTest
    @CsvSource({"0.1, 0.5", "0.6, 1.2", "5, 2"})
    void realSizeIsKeptWithinLimits(float modelScale, float expected)
    {
        assertEquals(expected, HeldDeployableShape.of(new TestGun()).drawnSize(modelScale), EPSILON);
    }

    /** From the holder's eyes, negative Z is ahead and X is to the right. */
    @Test
    void firstPersonPointsAheadAndInwardFromEitherHand()
    {
        Vector3f right = direction(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, 0F, 0F, -1F);
        Vector3f left = direction(ItemDisplayContext.FIRST_PERSON_LEFT_HAND, 0F, 0F, -1F);

        assertTrue(right.x < 0F && right.z < right.x, right.toString());
        assertVector(-right.x, right.y, right.z, left);
    }

    /** The held-item frame has negative Z down the arm; the gun keeps its own handedness in the left hand. */
    @ParameterizedTest
    @CsvSource({"THIRD_PERSON_RIGHT_HAND", "THIRD_PERSON_LEFT_HAND"})
    void thirdPersonPointsAlongTheArm(ItemDisplayContext context)
    {
        assertVector(0F, 0F, -1F, direction(context, 0F, 0F, -1F));
        assertVector(0F, 1F, 0F, direction(context, 0F, 1F, 0F));
        assertVector(1F, 0F, 0F, direction(context, 1F, 0F, 0F));
    }

    @Test
    void aFramedGunPointsLikeOtherGuns()
    {
        assertVector(-1F, 0F, 0F, direction(ItemDisplayContext.FIXED, 0F, 0F, -1F));
    }

    private static Vector3f direction(ItemDisplayContext context, float x, float y, float z)
    {
        PoseStack pose = new PoseStack();
        DeployableGunItemRenderer.place(context, pose, 1.5F);
        return pose.last().pose().transformDirection(new Vector3f(x, y, z)).normalize();
    }

    private static void assertVector(float x, float y, float z, Vector3f actual)
    {
        assertEquals(x, actual.x, EPSILON);
        assertEquals(y, actual.y, EPSILON);
        assertEquals(z, actual.z, EPSILON);
    }

    private static final class TestGun extends ModelMG
    {
        private TestGun()
        {
            bipodModel = new ModelRendererTurbo[] {part(this, -4F, 0F, -4F, 8, 6, 8)};
            gunModel = new ModelRendererTurbo[] {part(this, -1F, 0F, -16F, 2, 2, 32)};
            gunModel[0].setRotationPoint(0F, 8F, 0F);
            ammoBoxModel = new ModelRendererTurbo[] {part(this, 20F, 0F, 0F, 40, 40, 40)};
        }

        private void aim(float pitch)
        {
            gunModel[0].rotateAngleX = pitch;
        }
    }

    private static final class TestMount extends ModelMG
    {
        private TestMount(float startX)
        {
            bipodModel = new ModelRendererTurbo[] {part(this, startX, 0F, -4F, 64, 8, 8)};
        }
    }

    private static ModelRendererTurbo part(ModelMG model, float x, float y, float z, int width, int height, int depth)
    {
        ModelRendererTurbo part = new ModelRendererTurbo(model, 0, 0);
        part.addBox(x, y, z, width, height, depth);
        return part;
    }
}
