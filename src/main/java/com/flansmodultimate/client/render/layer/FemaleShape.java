package com.flansmodultimate.client.render.layer;

import com.flansmodultimate.platform.render.VertexPlatform;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.joml.Vector3f;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;

/**
 * The body of a woman who keeps the skin she has, whichever that is.
 *
 * <p>
 * The chest is drawn with the part of the skin that lies on the front of the body at the same place, so every player skin fits
 * without being made for it. What the skin has on its second layer lies above, as on the rest of the body.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class FemaleShape
{
    private static final float PIXEL = 1F / 16F;
    private static final float SHEET = 64F;
    /** Where the front of the body starts on a skin, on its first and second layer. */
    private static final int FRONT_U = 20;
    private static final int FRONT_V = 20;
    private static final int JACKET_V = 36;
    private static final float HALF_WIDTH = 4F;
    /** How far the second layer stands off the first, and how much larger that makes it. */
    private static final float JACKET_GAP = 0.25F;
    private static final float JACKET_WIDTH = 8.5F / 8F;
    private static final float JACKET_HEIGHT = 12.5F / 12F;
    private static final float BODY_MIDDLE = 6F;

    /** Corners in pixels of the body. The back ones lie inside it. */
    private static final float[] TOP_BACK = {3.7F, 1.7F, -1.5F};
    private static final float[] TOP_FRONT = {3.5F, 1.7F, -2.3F};
    private static final float[] LOW_FRONT = {3.3F, 4.7F, -3.2F};
    private static final float[] LOW_BACK = {3.7F, 5.5F, -1.5F};

    /** A corner in pixels of the body, and its place on the skin. */
    record Corner(float x, float y, float z, float u, float v)
    {}

    static void render(HumanoidModel<?> parent, ResourceLocation skin, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int overlay)
    {
        if (!parent.body.visible)
            return;
        VertexConsumer consumer = buffer.getBuffer(parent.renderType(skin));
        poseStack.pushPose();
        parent.body.translateAndRotate(poseStack);
        draw(faces(false), poseStack.last(), consumer, packedLight, overlay);
        if (parent instanceof PlayerModel<?> player && player.jacket.visible)
            draw(faces(true), poseStack.last(), consumer, packedLight, overlay);
        poseStack.popPose();
    }

    /** The faces of the chest: front, below and both sides. */
    static Corner[][] faces(boolean jacket)
    {
        return new Corner[][] {
            {corner(TOP_FRONT, -1, jacket), corner(LOW_FRONT, -1, jacket), corner(LOW_FRONT, 1, jacket), corner(TOP_FRONT, 1, jacket)},
            {corner(LOW_FRONT, -1, jacket), corner(LOW_BACK, -1, jacket), corner(LOW_BACK, 1, jacket), corner(LOW_FRONT, 1, jacket)},
            {corner(TOP_BACK, -1, jacket), corner(LOW_BACK, -1, jacket), corner(LOW_FRONT, -1, jacket), corner(TOP_FRONT, -1, jacket)},
            {corner(TOP_FRONT, 1, jacket), corner(LOW_FRONT, 1, jacket), corner(LOW_BACK, 1, jacket), corner(TOP_BACK, 1, jacket)}};
    }

    private static Corner corner(float[] place, int side, boolean jacket)
    {
        float x = side * place[0];
        float y = place[1];
        float u = (FRONT_U + HALF_WIDTH + x) / SHEET;
        float v = ((jacket ? JACKET_V : FRONT_V) + y) / SHEET;
        if (!jacket)
            return new Corner(x, y, place[2], u, v);
        return new Corner(x * JACKET_WIDTH, BODY_MIDDLE + (y - BODY_MIDDLE) * JACKET_HEIGHT, place[2] - JACKET_GAP, u, v);
    }

    /** The direction a face looks to, away from the body. */
    static Vector3f normal(Corner[] face)
    {
        Vector3f down = new Vector3f(face[1].x - face[0].x, face[1].y - face[0].y, face[1].z - face[0].z);
        Vector3f across = new Vector3f(face[2].x - face[0].x, face[2].y - face[0].y, face[2].z - face[0].z);
        return down.cross(across).normalize();
    }

    private static void draw(Corner[][] faces, PoseStack.Pose pose, VertexConsumer consumer, int packedLight, int overlay)
    {
        for (Corner[] face : faces)
        {
            Vector3f normal = normal(face);
            for (Corner corner : face)
                VertexPlatform.vertex(consumer, pose, corner.x * PIXEL, corner.y * PIXEL, corner.z * PIXEL, 1F, 1F, 1F, 1F, corner.u, corner.v, overlay, packedLight, normal.x, normal.y, normal.z);
        }
    }
}
