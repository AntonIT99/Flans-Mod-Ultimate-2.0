package com.flansmodultimate.client.distant;

import com.flansmodultimate.client.render.WhiteTexture;
import com.flansmodultimate.client.render.entity.DriveableImpostorCache;
import com.flansmodultimate.client.render.entity.LargeHullView;
import com.flansmodultimate.client.render.thermal.ThermalVision;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.platform.render.VertexPlatform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws the distant shapes that lie within the vanilla chunks. A far-terrain renderer draws before the
 * vanilla terrain, which then covers whatever it drew there, so these shapes go through the vanilla pipeline
 * instead, depth tested against the vanilla terrain like any entity.
 *
 * <p>
 * Without a far-terrain renderer, the aircraft in flight beyond the vanilla chunks are drawn here too, against the
 * sky. Each is brought within the far clip plane by a scale about the camera, which leaves it where and as large as
 * it was on screen and still behind all of the vanilla terrain, and is covered by a haze of the fog's colour that
 * thickens with its distance in place of the vanilla fog, which would hide it altogether out there.
 * </p>
 *
 * <p>
 * A driveable too thin on screen to be sure of a pixel is given a dot of its skin's colour and of a least size, so
 * that it does not flicker between pixels or vanish. Render thread.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DistantBoxRenderer
{
    /** Full sky light and no block light, which is what reaches an aircraft in the open. */
    private static final int SKY_LIGHT = LightTexture.pack(0, 15);
    /** Blocks between the start and the end of the fog that hazes an aircraft, far more than any vertex is away, so that every one is hazed alike. */
    private static final float HAZE_FOG_SPAN = 1.0E6F;

    /** Pixels a block one block away covered in the last frame drawn, for what is laid out between frames. */
    private static float lastPixelsPerBlock;

    /** Receives one shape: boxes relative to an origin, drawn in a style. */
    @FunctionalInterface
    public interface ShapeConsumer
    {
        void accept(IDistantBoxGroup.Origin origin, List<DistantBox> boxes, DistantBoxStyle style);
    }

    /** Draws the distant contacts and explosion cues after the entities, in the camera-relative pose. */
    public static void render(PoseStack poseStack, Camera camera, float partialTick)
    {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null)
            return;

        Vec3 cameraPosition = camera.getPosition();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        ShapeConsumer draw = (origin, boxes, style) -> {
            Vec3 position = origin.at(partialTick);
            int light = style == DistantBoxStyle.GLOW ? LightTexture.FULL_BRIGHT
                : LevelRenderer.getLightColor(level, BlockPos.containing(position));
            emit(poseStack, buffers.getBuffer(renderType(style)), position.subtract(cameraPosition), boxes, light);
        };
        lastPixelsPerBlock = DistantContactOptics.pixelsPerBlock(RenderSystem.getProjectionMatrix().m11(), minecraft.getWindow().getHeight());
        View view = new View(poseStack, buffers, camera, partialTick, minPixels(), lastPixelsPerBlock,
            // A thermal sight shows heat, which the boxes carry and an impostor's picture of the skin does not
            !ThermalVision.active());
        List<DistantContactsClient.Shape> sky = new ArrayList<>();
        DistantContactsClient.forEachDrawn(shape -> {
            if (shape.sky())
                sky.add(shape);
            else
                drawContact(view, shape, 1F, LevelRenderer.getLightColor(level, BlockPos.containing(shape.at(partialTick))));
        });
        DistantExplosionCues.forEachNear(draw);
        flush(buffers);
        if (!sky.isEmpty())
            renderSky(view, sky, minecraft.gameRenderer.getDepthFar());
    }

    /** Adds the nearby driveable shapes to a thermal sight's heat mask, which recolours whatever it is given. */
    public static void renderHeatMask(PoseStack poseStack, VertexConsumer mask, Vec3 camera, float partialTick)
    {
        DistantContactsClient.forEachNear((origin, boxes, style) ->
            emit(poseStack, mask, origin.at(partialTick).subtract(camera), boxes, LightTexture.FULL_BRIGHT));
    }

    /** Pixels a block one block away from the camera covered in the last frame drawn; 0 before the first. */
    static float pixelsPerBlock()
    {
        return lastPixelsPerBlock;
    }

    /** The least size on screen of a distant driveable, in pixels; 0 for none. */
    static float minPixels()
    {
        ModClientConfig config = ModClientConfig.get();
        return config == null ? 0F : (float) config.distantContactMinPixelSize;
    }

    /** What one frame's contacts are drawn with. */
    private record View(PoseStack poseStack, MultiBufferSource.BufferSource buffers, Camera camera, float partialTick, float minPixels, float pixelsPerBlock, boolean impostors)
    {}

    /** Draws what is buffered, so that what follows can be drawn with another fog. */
    private static void flush(MultiBufferSource.BufferSource buffers)
    {
        for (DistantBoxStyle style : DistantBoxStyle.values())
            buffers.endBatch(renderType(style));
        // Each atlas page has a render type of its own, of which the last one drawn is still open
        buffers.endLastBatch();
    }

    /**
     * Draws the aircraft beyond the vanilla chunks, each under a haze of its own. The fog is put back as it was.
     *
     * @param depthFar
     *            distance of the far clip plane, in blocks
     */
    private static void renderSky(View view, List<DistantContactsClient.Shape> shapes, double depthFar)
    {
        Vec3 cameraPosition = view.camera().getPosition();
        double edge = DistantHorizonsClient.handoffDistance();
        double range = DistantHorizonsClient.aircraftRange();
        float fogStart = RenderSystem.getShaderFogStart();
        float fogEnd = RenderSystem.getShaderFogEnd();
        try
        {
            for (DistantContactsClient.Shape shape : shapes)
            {
                if (shape.model() != null)
                {
                    // A model is drawn where it is, in the haze of the ships drawn as entities, so that nothing changes when it becomes one
                    RenderSystem.setShaderFogStart(fogStart);
                    RenderSystem.setShaderFogEnd(fogEnd);
                    LargeHullView.inHaze(() -> drawContact(view, shape, 1F, SKY_LIGHT));
                    continue;
                }
                double distance = shape.at(view.partialTick()).distanceTo(cameraPosition);
                // Every vertex lies the same small way into a fog that starts far behind the camera, so all take the same share of its colour
                float position = DistantContactOptics.fogPosition(DistantContactOptics.haze(distance, edge, range));
                RenderSystem.setShaderFogStart(-position * HAZE_FOG_SPAN);
                RenderSystem.setShaderFogEnd((1F - position) * HAZE_FOG_SPAN);
                drawContact(view, shape, DistantContactOptics.depthScale(distance, depthFar), SKY_LIGHT);
                flush(view.buffers());
            }
        }
        finally
        {
            RenderSystem.setShaderFogStart(fogStart);
            RenderSystem.setShaderFogEnd(fogEnd);
        }
    }

    /**
     * Draws one distant driveable: from its model while it looks large, else as the picture of its model when it has one, else as its boxes. One whose thinnest
     * side spans less than the least size on screen also gets a dot of that size, behind whatever of it still
     * reaches past the dot; an aircraft far away is a line too thin to show, long before it is too short.
     *
     * @param depthScale
     *            scale about the camera that the shape is drawn nearer by, which leaves it as it was on screen
     */
    private static void drawContact(View view, DistantContactsClient.Shape shape, float depthScale, int light)
    {
        PoseStack poseStack = view.poseStack();
        Vec3 offset = shape.at(view.partialTick()).subtract(view.camera().getPosition());
        double distance = offset.length();
        DistantModel model = shape.model();
        if (model != null)
        {
            drawModel(view, shape, model, offset, light);
            return;
        }
        poseStack.pushPose();
        // The pose's origin is the camera
        poseStack.scale(depthScale, depthScale, depthScale);
        boolean dot = DistantContactOptics.needsDot(shape.thickness(), distance, view.pixelsPerBlock(), view.minPixels());
        if (dot)
            emitDot(poseStack, view.buffers().getBuffer(renderType(DistantBoxStyle.SOLID)), view.camera(), offset, DistantContactOptics.dotHalfSize(view.minPixels(), distance, view.pixelsPerBlock()),
                shape.color(), light);
        // Nothing of a shape that fits inside its dot is left to draw
        boolean hidden = dot && DistantContactOptics.fitsInDot(shape.reach(), distance, view.pixelsPerBlock(), view.minPixels());
        if (!hidden && (!view.impostors() || !shape.hasImpostor() || !DriveableImpostorCache.renderDistantBillboard(shape.atlas(),
            new DriveableImpostorCache.DistantPose(offset, shape.rotation(view.partialTick(), new Quaternionf()), shape.turretYaw(view.partialTick()), shape.pull(), shape.tint()), poseStack, view.buffers(), light)))
            emit(poseStack, view.buffers().getBuffer(renderType(DistantBoxStyle.SOLID)), offset, shape.boxes(), light);
        poseStack.popPose();
    }

    /** Draws a distant driveable that looks too large for a picture from its own model. */
    private static void drawModel(View view, DistantContactsClient.Shape shape, DistantModel model, Vec3 offset, int light)
    {
        PoseStack poseStack = view.poseStack();
        poseStack.pushPose();
        poseStack.translate(offset.x, offset.y, offset.z);
        var pose = new DriveableImpostorCache.DistantPose(offset, shape.rotation(view.partialTick(), new Quaternionf()), shape.turretYaw(view.partialTick()), 0F, shape.tint());
        DriveableImpostorCache.renderDistantModel(model.model(), model.type(), model.texture(), pose, poseStack, view.buffers(), light, view.pixelsPerBlock());
        poseStack.popPose();
        // Its render types are its own, and have to be drawn with the fog set now
        view.buffers().endBatch();
    }

    /** A square facing the camera, wound both ways so that it shows whichever side the pipeline culls. */
    private static void emitDot(PoseStack poseStack, VertexConsumer consumer, Camera camera, Vec3 offset, float halfSize, int argb, int light)
    {
        if (argb >>> 24 == 0 || halfSize <= 0F)
            return;
        float r = (argb >> 16 & 0xFF) / 255F;
        float g = (argb >> 8 & 0xFF) / 255F;
        float b = (argb & 0xFF) / 255F;
        float a = (argb >>> 24) / 255F;
        Vector3f left = new Vector3f(camera.getLeftVector()).mul(halfSize);
        Vector3f up = new Vector3f(camera.getUpVector()).mul(halfSize);
        float x = (float) offset.x;
        float y = (float) offset.y;
        float z = (float) offset.z;
        float[] corners = {
            x + left.x - up.x, y + left.y - up.y, z + left.z - up.z,
            x - left.x - up.x, y - left.y - up.y, z - left.z - up.z,
            x - left.x + up.x, y - left.y + up.y, z - left.z + up.z,
            x + left.x + up.x, y + left.y + up.y, z + left.z + up.z};
        float[] reversed = new float[corners.length];
        for (int corner = 0; corner < 4; corner++)
            System.arraycopy(corners, corner * 3, reversed, (3 - corner) * 3, 3);
        // Lit from above like the top of a box, whichever way the camera looks
        PoseStack.Pose pose = poseStack.last();
        quad(pose, consumer, r, g, b, a, light, 0F, 1F, 0F, corners);
        quad(pose, consumer, r, g, b, a, light, 0F, 1F, 0F, reversed);
    }

    private static RenderType renderType(DistantBoxStyle style)
    {
        return switch (style)
        {
            case SOLID -> RenderType.entitySolid(WhiteTexture.get());
            case GLOW -> RenderType.entityTranslucentEmissive(WhiteTexture.get());
            case SMOKE -> RenderType.entityTranslucent(WhiteTexture.get());
        };
    }

    private static void emit(PoseStack poseStack, VertexConsumer consumer, Vec3 offset, List<DistantBox> boxes, int light)
    {
        poseStack.pushPose();
        poseStack.translate(offset.x, offset.y, offset.z);
        PoseStack.Pose pose = poseStack.last();
        for (DistantBox box : boxes)
        {
            if (box.argb() >>> 24 == 0 || box.maxX() <= box.minX() || box.maxY() <= box.minY() || box.maxZ() <= box.minZ())
                continue;
            emitBox(pose, consumer, box, light);
        }
        poseStack.popPose();
    }

    /** The six faces of a box, wound counter-clockwise as seen from outside. */
    private static void emitBox(PoseStack.Pose pose, VertexConsumer consumer, DistantBox box, int light)
    {
        float r = (box.argb() >> 16 & 0xFF) / 255F;
        float g = (box.argb() >> 8 & 0xFF) / 255F;
        float b = (box.argb() & 0xFF) / 255F;
        float a = (box.argb() >>> 24) / 255F;
        float x0 = box.minX();
        float y0 = box.minY();
        float z0 = box.minZ();
        float x1 = box.maxX();
        float y1 = box.maxY();
        float z1 = box.maxZ();

        quad(pose, consumer, r, g, b, a, light, 0F, -1F, 0F, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
        quad(pose, consumer, r, g, b, a, light, 0F, 1F, 0F, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        quad(pose, consumer, r, g, b, a, light, 0F, 0F, -1F, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
        quad(pose, consumer, r, g, b, a, light, 0F, 0F, 1F, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
        quad(pose, consumer, r, g, b, a, light, -1F, 0F, 0F, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
        quad(pose, consumer, r, g, b, a, light, 1F, 0F, 0F, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer consumer, float r, float g, float b, float a, int light,
                             float nx, float ny, float nz, float... corners)
    {
        for (int i = 0; i < 12; i += 3)
        {
            VertexPlatform.vertex(consumer, pose, corners[i], corners[i + 1], corners[i + 2], r, g, b, a, 0.5F, 0.5F,
                OverlayTexture.NO_OVERLAY, light, nx, ny, nz);
        }
    }
}
