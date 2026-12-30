package com.flansmodultimate.client.render;

import com.flansmodultimate.client.teams.ArenaGuideState;
import com.flansmodultimate.common.teams.centre.ArenaGuide;
import com.flansmodultimate.platform.client.ClientPlatform;
import com.flansmodultimate.platform.render.VertexPlatform;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.joml.Matrix4f;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Outlines the bases and spawner plates around an operator who sets up an arena, with their links and what is missing on them. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ArenaMarkerRenderer
{
    private static final int PROBLEM_COLOUR = 0xFF9020;
    private static final int LABEL_COLOUR = 0xFFFFFF;
    private static final float LABEL_SCALE = 0.025F;
    /** Labels further away than this grow with the distance, so that they stay readable. */
    private static final double FULL_SIZE_DISTANCE = 10D;
    private static final double MAX_LABEL_GROWTH = 5D;
    private static final double BASE_HEIGHT = 2D;
    private static final double PLATE_HEIGHT = 0.15D;
    private static final double LINK_HEIGHT = 0.2D;

    static void render(PoseStack poseStack, MultiBufferSource.BufferSource buffer, Camera camera, LocalPlayer player)
    {
        ArenaGuide.Guide guide = ArenaGuideState.get(player);
        if (guide == null || guide.markers().isEmpty())
            return;
        Vec3 eye = camera.getPosition();
        VertexConsumer lines = buffer.getBuffer(CustomRenderType.debugLinesSeeThrough());
        for (ArenaGuide.Marker marker : guide.markers())
        {
            int colour = marker.problem() == null ? marker.colour() : PROBLEM_COLOUR;
            Vec3 at = marker.position().subtract(eye);
            boolean plate = marker.label().isEmpty();
            double half = plate ? 0.5D : 0.4D;
            addBox(poseStack.last(), lines, new AABB(at.x - half, at.y, at.z - half, at.x + half, at.y + (plate ? PLATE_HEIGHT : BASE_HEIGHT), at.z + half), colour);
            if (marker.base() != null)
                addLine(poseStack.last(), lines, at.add(0D, LINK_HEIGHT, 0D), marker.base().subtract(eye).add(0D, LINK_HEIGHT, 0D), marker.colour());
        }
        buffer.endBatch(CustomRenderType.debugLinesSeeThrough());

        Font font = Minecraft.getInstance().font;
        for (ArenaGuide.Marker marker : guide.markers())
            renderLabels(marker, poseStack, buffer, camera, font);
        buffer.endBatch();
    }

    private static void renderLabels(ArenaGuide.Marker marker, PoseStack poseStack, MultiBufferSource.BufferSource buffer, Camera camera, Font font)
    {
        if (marker.label().isEmpty() && marker.problem() == null)
            return;
        Vec3 at = marker.position().subtract(camera.getPosition()).add(0D, marker.label().isEmpty() ? 0.7D : BASE_HEIGHT + 0.5D, 0D);
        poseStack.pushPose();
        poseStack.translate(at.x, at.y, at.z);
        poseStack.mulPose(camera.rotation());
        ClientPlatform.scaleCameraFacingLabel(poseStack, LABEL_SCALE * (float) Mth.clamp(at.length() / FULL_SIZE_DISTANCE, 1D, MAX_LABEL_GROWTH));
        Matrix4f pose = poseStack.last().pose();
        if (!marker.label().isEmpty())
            renderLine(font, Component.literal(marker.label()), marker.problem() == null ? 0F : -10F, LABEL_COLOUR, pose, buffer);
        if (marker.problem() != null)
            renderLine(font, Component.translatable("gui.flansmodultimate.arena.marker." + marker.problem().id()), 0F, PROBLEM_COLOUR, pose, buffer);
        poseStack.popPose();
    }

    private static void renderLine(Font font, Component text, float y, int colour, Matrix4f pose, MultiBufferSource buffer)
    {
        font.drawInBatch(text, -font.width(text) / 2F, y, 0xFF000000 | colour, false, pose, buffer, Font.DisplayMode.SEE_THROUGH, 0x70000000, LightTexture.FULL_BRIGHT);
    }

    private static void addBox(PoseStack.Pose pose, VertexConsumer lines, AABB box, int colour)
    {
        for (int corner = 0; corner < 4; corner++)
        {
            Vec3 low = corner(box, corner, box.minY);
            Vec3 high = corner(box, corner, box.maxY);
            addLine(pose, lines, low, high, colour);
            addLine(pose, lines, low, corner(box, corner + 1, box.minY), colour);
            addLine(pose, lines, high, corner(box, corner + 1, box.maxY), colour);
        }
    }

    /** The corners of the box seen from above, one after another around it. */
    private static Vec3 corner(AABB box, int index, double y)
    {
        int corner = index % 4;
        return new Vec3(corner == 0 || corner == 3 ? box.minX : box.maxX, y, corner < 2 ? box.minZ : box.maxZ);
    }

    static void addLine(PoseStack.Pose pose, VertexConsumer consumer, Vec3 from, Vec3 to, int colour)
    {
        Vec3 delta = to.subtract(from);
        if (delta.lengthSqr() < 1.0E-6D)
            return;
        Vec3 normal = delta.normalize();
        float red = (colour >> 16 & 255) / 255F;
        float green = (colour >> 8 & 255) / 255F;
        float blue = (colour & 255) / 255F;
        VertexPlatform.lineVertex(consumer, pose, (float) from.x, (float) from.y, (float) from.z, red, green, blue, 1F, (float) normal.x, (float) normal.y, (float) normal.z);
        VertexPlatform.lineVertex(consumer, pose, (float) to.x, (float) to.y, (float) to.z, red, green, blue, 1F, (float) normal.x, (float) normal.y, (float) normal.z);
    }
}
