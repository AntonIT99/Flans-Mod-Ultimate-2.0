package com.flansmodultimate.client.render.hud;

import com.flansmodultimate.client.model.ModelPreloader;
import com.flansmodultimate.client.render.entity.DriveableRenderer;
import com.flansmodultimate.client.render.preview.TypeModelPreview;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.Plane;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.platform.client.ClientPlatform;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/**
 * A small model of the player's own driveable in the lower right corner, seen from behind. Its heading stays fixed, so it shows
 * where the turret points in relation to the hull, and how far an aircraft is pitched and banked.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class VehicleAttitudeHud
{
    private static final int SIZE = 38;
    private static final int MARGIN = 3;
    /** Room the lines right of the hotbar take, from the middle of the screen. */
    private static final int SIDE_LINES_RIGHT = 96 + 98;
    /** How far the camera looks down on the model. */
    private static final float TILT = 30F;
    /** Share of the box the model fills at rest, which leaves room for a gun barrel swung to the side. */
    private static final float FILL = 0.9F;
    private static final double DEPTH = 100D;
    /** Lighter than the panels of the text, since most models are dark. */
    private static final int BACKGROUND = 0x48A0B0B8;
    /** How far down the screen the model may reach at the left edge, above the chat. */
    private static final float LOWEST_AT_LEFT = 0.6F;

    /**
     * Draws the model in the lower right corner, or below the readout at the left in a window too narrow for that.
     *
     * @param left
     *            left edge of the readout at the left
     * @param leftBottom
     *            its lower edge
     * @return the lower edge of what is at the left now
     */
    static float render(GuiGraphics g, Driveable driveable, int sw, int sh, float left, float leftBottom)
    {
        if (!ModClientConfig.showVehicleAttitude() || driveable.isWreck())
            return leftBottom;
        DriveableType type = driveable.getConfigType();
        if (type == null || ModelPreloader.isLoadPending(type))
            return leftBottom;
        boolean corner = hasRoom(sw);
        float top = leftBottom + MARGIN;
        if (!corner && top + SIZE > sh * LOWEST_AT_LEFT)
            return leftBottom;
        AABB bounds = TypeModelPreview.bounds(type).orElse(null);
        if (bounds == null)
            return leftBottom;
        render(g, driveable, bounds, corner ? sw - MARGIN - SIZE : left, corner ? sh - MARGIN - SIZE : top);
        return corner ? leftBottom : top + SIZE;
    }

    private static void render(GuiGraphics g, Driveable driveable, AABB bounds, float x, float y)
    {
        Minecraft mc = Minecraft.getInstance();
        float partialTick = ClientPlatform.partialTick();
        float scale = scale(bounds.getXsize(), bounds.getYsize(), bounds.getZsize(), driveable instanceof Plane);
        if (scale <= 0F)
            return;

        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(x, y, 0F);
        g.fill(0, 0, SIZE, SIZE, BACKGROUND);
        g.flush();
        pose.translate(SIZE / 2D, SIZE / 2D, DEPTH);
        pose.scale(scale, scale, -scale);
        pose.mulPose(Axis.ZP.rotationDegrees(180F));
        pose.mulPose(Axis.XP.rotationDegrees(-TILT));
        // The model is measured facing away from where it faces here.
        pose.translate(bounds.getCenter().x, -bounds.getCenter().y, bounds.getCenter().z);
        // Takes the heading out again, which the renderer puts in. The nose lies a quarter turn off the hull's own yaw.
        pose.mulPose(Axis.YP.rotationDegrees(driveable.getEntityFacingYaw(Mth.rotLerp(partialTick, driveable.getPrevYaw(), driveable.getYaw()))));

        Lighting.setupForEntityInInventory();
        RenderSystem.enableDepthTest();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        var renderer = mc.getEntityRenderDispatcher().getRenderer(driveable);
        DriveableRenderer.renderMiniature((float) mc.getWindow().getGuiScale(), () -> renderer.render(driveable, 0F, partialTick, pose, buffers, LightTexture.FULL_BRIGHT));
        buffers.endBatch();
        Lighting.setupFor3DItems();
        pose.popPose();
    }

    /** @return whether the corner is free of the lines that start beside the hotbar */
    static boolean hasRoom(int screenWidth)
    {
        return screenWidth / 2 + SIDE_LINES_RIGHT <= screenWidth - MARGIN - SIZE;
    }

    /**
     * GUI pixels per block at which the model fits the box. An aircraft may turn any side to the camera, so its longest one
     * counts; anything else is always seen from behind and above, which shortens a long hull.
     */
    static float scale(double width, double height, double length, boolean aircraft)
    {
        double tilt = Math.toRadians(TILT);
        double vertical = aircraft ? length : height * Math.cos(tilt) + length * Math.sin(tilt);
        double extent = Math.max(width, vertical);
        return Double.isFinite(extent) && extent > 0D ? (float) (SIZE * FILL / extent) : 0F;
    }
}
