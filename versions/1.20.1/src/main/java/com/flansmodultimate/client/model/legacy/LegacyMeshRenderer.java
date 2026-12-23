package com.flansmodultimate.client.model.legacy;

import com.flansmod.client.model.ModelDriveable;
import com.flansmodultimate.common.driveables.visual.DriveableVisual;
import com.flansmodultimate.util.FlansLog;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;

/**
 * Draws the meshes of legacy models that render themselves in immediate mode: their texture binds, colour and
 * matrix calls and {@code renderPart} draws land here and are written to the frame's buffers. Render thread only;
 * outside {@link #begin} every call is ignored, so a model constructed or measured elsewhere draws nothing.
 */
public final class LegacyMeshRenderer
{
    private static final Map<ResourceLocation, LegacyObjModel.Mesh> MESHES = new HashMap<>();
    private static final Set<ResourceLocation> REPORTED = new HashSet<>();

    @Nullable
    private static MultiBufferSource buffers;
    @Nullable
    private static PoseStack pose;
    /** Matrices the legacy model pushed and has not popped yet. */
    private static int pushed;
    private static int light;
    private static int overlay;
    @Nullable
    private static ResourceLocation texture;
    private static final float[] TINT = {1F, 1F, 1F};
    private static final float[] COLOUR = {1F, 1F, 1F, 1F};

    private LegacyMeshRenderer()
    {}

    /** Starts drawing legacy meshes into {@code target} at the current pose of {@code poseStack}. */
    public static void begin(MultiBufferSource target, PoseStack poseStack, int packedLight, int packedOverlay, float red, float green, float blue)
    {
        buffers = target;
        pose = poseStack;
        poseStack.pushPose();
        pushed = 0;
        light = packedLight;
        overlay = packedOverlay;
        texture = null;
        TINT[0] = red;
        TINT[1] = green;
        TINT[2] = blue;
        color(1F, 1F, 1F, 1F);
    }

    /**
     * Draws the meshes of {@code model} at the current pose of {@code poseStack} when it is a {@link LegacyMeshModel};
     * does nothing for any other model.
     *
     * @param driveable
     *            the driveable drawn, or {@code null} for a preview of its type
     */
    @SuppressWarnings("java:S107") // The draw state every driveable model render call carries
    public static void renderMeshes(Object model, @Nullable DriveableVisual driveable, ModelDriveable.RenderState state, MultiBufferSource target, PoseStack poseStack, int packedLight,
        int packedOverlay, float[] tint)
    {
        if (!(model instanceof LegacyMeshModel meshModel))
            return;
        begin(target, poseStack, packedLight, packedOverlay, tint[0], tint[1], tint[2]);
        try
        {
            meshModel.renderMeshes(driveable, state, poseStack);
        }
        finally
        {
            end();
        }
    }

    /** Ends drawing, dropping any matrix a legacy model pushed and never popped. */
    public static void end()
    {
        if (pose != null)
        {
            for (; pushed > 0; pushed--)
                pose.popPose();
            pose.popPose();
        }
        buffers = null;
        pose = null;
        texture = null;
    }

    public static boolean isActive()
    {
        return buffers != null && pose != null;
    }

    /** Forgets the meshes read so far, so a resource reload reads them again. */
    public static void clearCache()
    {
        MESHES.clear();
        REPORTED.clear();
    }

    public static void bindTexture(LegacyResourceLocation location)
    {
        if (isActive())
            texture = location.toResourceLocation();
    }

    public static void color(float red, float green, float blue, float alpha)
    {
        COLOUR[0] = red;
        COLOUR[1] = green;
        COLOUR[2] = blue;
        COLOUR[3] = alpha;
    }

    public static void pushMatrix()
    {
        if (pose != null)
        {
            pose.pushPose();
            pushed++;
        }
    }

    public static void popMatrix()
    {
        if (pose != null && pushed > 0)
        {
            pose.popPose();
            pushed--;
        }
    }

    public static void translate(float x, float y, float z)
    {
        if (pose != null)
            pose.translate(x, y, z);
    }

    public static void rotate(float degrees, float x, float y, float z)
    {
        if (pose == null || degrees == 0F)
            return;
        Vector3f axis = new Vector3f(x, y, z);
        if (axis.lengthSquared() == 0F)
            return;
        pose.mulPose(Axis.of(axis.normalize()).rotationDegrees(degrees));
    }

    public static void scale(float x, float y, float z)
    {
        if (pose != null)
            pose.scale(x, y, z);
    }

    static void drawGroup(LegacyObjModel model, String name)
    {
        if (!isActive() || texture == null)
            return;
        List<LegacyObjModel.Group> groups = mesh(model).byName().get(name.toLowerCase(Locale.ROOT));
        if (groups != null)
            groups.forEach(LegacyMeshRenderer::emit);
    }

    static void drawAll(LegacyObjModel model, Set<String> excluded)
    {
        if (!isActive() || texture == null)
            return;
        for (LegacyObjModel.Group group : mesh(model).groups())
        {
            if (!excluded.contains(group.name()))
                emit(group);
        }
    }

    private static LegacyObjModel.Mesh mesh(LegacyObjModel model)
    {
        ResourceLocation location = model.getLocation().toResourceLocation();
        if (location == null)
            return LegacyObjModel.Mesh.EMPTY;
        return MESHES.computeIfAbsent(location, LegacyMeshRenderer::read);
    }

    private static LegacyObjModel.Mesh read(ResourceLocation location)
    {
        Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(location);
        if (resource.isEmpty())
        {
            if (REPORTED.add(location))
                FlansLog.log.warn("Legacy model mesh {} is missing", location);
            return LegacyObjModel.Mesh.EMPTY;
        }
        try (InputStream input = resource.get().open())
        {
            return LegacyObjModel.parse(input);
        }
        catch (IOException | RuntimeException e)
        {
            if (REPORTED.add(location))
                FlansLog.log.warn("Could not read legacy model mesh {}: {}", location, e.toString());
            return LegacyObjModel.Mesh.EMPTY;
        }
    }

    @SuppressWarnings("DataFlowIssue") // isActive() was checked by the callers
    private static void emit(LegacyObjModel.Group group)
    {
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityCutoutNoCull(texture));
        Matrix4f matrix = pose.last().pose();
        Matrix3f normals = pose.last().normal();
        float red = COLOUR[0] * TINT[0];
        float green = COLOUR[1] * TINT[1];
        float blue = COLOUR[2] * TINT[2];
        float alpha = COLOUR[3];
        float[] v = group.vertices();
        for (int i = 0; i < v.length; i += LegacyObjModel.FLOATS_PER_VERTEX)
        {
            consumer.vertex(matrix, v[i], v[i + 1], v[i + 2]).color(red, green, blue, alpha).uv(v[i + 3], v[i + 4]).overlayCoords(overlay).uv2(light)
                .normal(normals, v[i + 5], v[i + 6], v[i + 7]).endVertex();
        }
    }
}
