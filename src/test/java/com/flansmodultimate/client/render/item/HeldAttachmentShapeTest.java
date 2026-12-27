package com.flansmodultimate.client.render.item;

import com.flansmod.client.model.ModelAttachment;
import com.flansmod.client.tmt.ModelRendererTurbo;
import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import net.minecraft.world.item.ItemDisplayContext;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HeldAttachmentShapeTest
{
    private static final float EPSILON = 1.0E-4F;

    @Test
    void attachmentIsCentredOnItsParts()
    {
        ModelAttachment model = new ModelAttachment();
        model.setAttachmentModel(new ModelRendererTurbo[] {part(model, 32F, 16F, 8F, 4F), null, part(model, 40F, 16F, 8F, 2F)});

        HeldAttachmentShape shape = HeldAttachmentShape.of(model);

        assertEquals(2, shape.parts().size());
        assertEquals(1F, shape.length(), EPSILON);
        assertVector(2.5F, 1.125F, 0.125F, shape.center());
    }

    /** The parts drawn on a gun only while the laser is switched on. */
    @Test
    void switchablePartsAreLeftOut()
    {
        ModelAttachment model = new ModelAttachment();
        ModelRendererTurbo body = part(model, 0F, 0F, 8F, 4F);
        model.setAttachmentModel(new ModelRendererTurbo[] {body});
        model.setToggleModel(new ModelRendererTurbo[] {part(model, 8F, 0F, 512F, 1F)});

        HeldAttachmentShape shape = HeldAttachmentShape.of(model);

        assertEquals(List.of(body), shape.parts());
        assertEquals(0.5F, shape.length(), EPSILON);
    }

    /**
     * Long thin parts in the proportions of the bundled packs: the beams of the GLX and FNX lasers, the glowing one of
     * the short laser, a spike bayonet, and a rail that is as slender as a beam but lies along the body.
     */
    @ParameterizedTest
    @CsvSource({"4, 0, 130, 1, false, true", "4, 0, 512, 1, false, true", "3, 0, 24, 1, true, true", "4, 0, 24, 1, false, false", "4, 0, 34, 1, false, false", "80, -78, 77, 1, false, false"})
    void onlyBeamsAreLeftOutOfTheBody(float bodyLength, float start, float length, float thickness, boolean glowing, boolean beam)
    {
        ModelAttachment model = new ModelAttachment();
        ModelRendererTurbo body = part(model, 0F, 0F, bodyLength, 4F);
        ModelRendererTurbo thin = part(model, bodyLength + start, 0F, length, thickness);
        thin.glow = glowing;
        model.setAttachmentModel(new ModelRendererTurbo[] {body, thin});

        assertEquals(beam ? List.of(body) : List.of(body, thin), HeldAttachmentShape.of(model).parts());
    }

    @Test
    void modelWithoutPartsHasNothingToDraw()
    {
        assertEquals(0F, HeldAttachmentShape.of(new ModelAttachment()).drawnSize(1F));
    }

    @ParameterizedTest
    @CsvSource({"0.0001, 0", "0.1, 0.25", "0.4, 0.4", "3, 1"})
    void realSizeIsKeptWithinLimits(float modelScale, float expected)
    {
        ModelAttachment model = new ModelAttachment();
        model.setAttachmentModel(new ModelRendererTurbo[] {part(model, 0F, 0F, 16F, 4F)});

        assertEquals(expected, HeldAttachmentShape.of(model).drawnSize(modelScale), EPSILON);
    }

    /** From the holder's eyes, negative Z is ahead and X is to the right. */
    @Test
    void firstPersonPointsAheadAndInwardFromEitherHand()
    {
        Vector3f right = direction(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, 1F, 0F, 0F);
        Vector3f left = direction(ItemDisplayContext.FIRST_PERSON_LEFT_HAND, 1F, 0F, 0F);

        assertTrue(right.x < 0F && right.y > 0F && right.z < right.x, right.toString());
        assertVector(-right.x, right.y, right.z, left);
    }

    /** With the arm hanging down, the held-item frame has Y ahead of the holder and Z up the arm. */
    @ParameterizedTest
    @CsvSource({"THIRD_PERSON_RIGHT_HAND", "THIRD_PERSON_LEFT_HAND"})
    void thirdPersonPointsAheadAndUpright(ItemDisplayContext context)
    {
        assertVector(0F, 1F, 0F, direction(context, 1F, 0F, 0F));
        assertVector(0F, 0F, 1F, direction(context, 0F, 1F, 0F));
    }

    private static ModelRendererTurbo part(ModelAttachment model, float x, float y, float length, float thickness)
    {
        ModelRendererTurbo part = new ModelRendererTurbo(model, 0, 0);
        part.addBox(0F, 0F, 0F, (int) length, (int) thickness, (int) thickness);
        part.setRotationPoint(x, y, 0F);
        return part;
    }

    private static Vector3f direction(ItemDisplayContext context, float x, float y, float z)
    {
        PoseStack pose = new PoseStack();
        AttachmentItemRenderer.place(context, pose, 0.5F);
        return pose.last().pose().transformDirection(new Vector3f(x, y, z)).normalize();
    }

    private static void assertVector(float x, float y, float z, Vector3f actual)
    {
        assertEquals(x, actual.x, EPSILON);
        assertEquals(y, actual.y, EPSILON);
        assertEquals(z, actual.z, EPSILON);
    }
}
