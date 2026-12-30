package com.flansmodultimate.client.render.hud;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.client.ModClient;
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
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/**
 * A small model of the player's own driveable in the lower right corner, seen from behind. Its heading stays fixed, so it shows
 * where the turret points in relation to the hull, and how far an aircraft is pitched and banked.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class VehicleAttitudeHud
{
    private static final int SIZE = 42;
    /** How far the camera looks down on the model. */
    private static final float TILT = 30F;
    /** Share of the gauge the model fills at rest, which keeps it inside the rim. */
    private static final float FILL = 0.8F;
    private static final double DEPTH = 100D;
    /** A round gauge, so that the model is not taken for another vehicle in the distance. Light in the middle, since most models are dark. */
    private static final ResourceLocation FRAME = ResourceLocation.fromNamespaceAndPath(FlansMod.FLANSMOD_ID, "textures/gui/vehicle_attitude.png");

    static void render(GuiGraphics g, Driveable driveable, int sw, int sh)
    {
        DriveableType type = driveable.getConfigType();
        if (!isShown(driveable) || type == null || ModelPreloader.isLoadPending(type))
            return;
        TypeModelPreview.bounds(type).ifPresent(bounds -> render(g, driveable, bounds, position(sw, sh)));
    }

    private static boolean isShown(Driveable driveable)
    {
        return ModClientConfig.vehicleHudShows(ModClientConfig.SHOW_VEHICLE_ATTITUDE) && !driveable.isWreck() && !ModClient.isDebug();
    }

    private static RadarLayout.Position position(int sw, int sh)
    {
        return VehicleHudLayout.corner(ModClientConfig.vehicleHudPosition(ModClientConfig.VEHICLE_ATTITUDE_POSITION), ModClientConfig.vehicleHudOffset(ModClientConfig.VEHICLE_ATTITUDE_X),
            ModClientConfig.vehicleHudOffset(ModClientConfig.VEHICLE_ATTITUDE_Y), SIZE, SIZE, sw, sh);
    }

    /** How far the lines right of the hotbar move up, to stay clear of the model. */
    static float sideLinesLift(@Nullable Driveable driveable, float linesLeft, float lowest, int sw, int sh)
    {
        return driveable != null && isShown(driveable) ? VehicleHudLayout.sideLinesLift(position(sw, sh), SIZE, linesLeft, lowest) : 0F;
    }

    private static void render(GuiGraphics g, Driveable driveable, AABB bounds, RadarLayout.Position position)
    {
        Minecraft mc = Minecraft.getInstance();
        float partialTick = ClientPlatform.partialTick();
        float scale = scale(bounds.getXsize(), bounds.getYsize(), bounds.getZsize(), driveable instanceof Plane);
        if (scale <= 0F)
            return;

        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(position.x(), position.y(), 0F);
        pose.translate(SIZE / 2D, SIZE / 2D, 0D);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RadarHud.disc(g, FRAME, SIZE, 0F);
        g.flush();
        pose.translate(0D, 0D, DEPTH);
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
