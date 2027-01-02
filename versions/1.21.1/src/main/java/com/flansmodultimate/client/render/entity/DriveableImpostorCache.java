package com.flansmodultimate.client.render.entity;

import com.flansmod.client.model.ModelDriveable;
import com.flansmod.client.model.ModelVehicle;
import com.flansmod.client.tmt.ModelRendererTurbo;
import com.flansmodultimate.client.model.ModelCache;
import com.flansmodultimate.client.render.CustomRenderType;
import com.flansmodultimate.client.render.EnumRenderPass;
import com.flansmodultimate.client.render.LegacyTransformApplier;
import com.flansmodultimate.client.render.gpu.GpuModelCache;
import com.flansmodultimate.client.render.texture.PackTextures;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.common.types.VehicleType;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.platform.render.ImpostorShaders;
import com.flansmodultimate.platform.render.PositionCollector;
import com.flansmodultimate.platform.render.SurfaceCollector;
import com.flansmodultimate.platform.render.VertexPlatform;
import com.flansmodultimate.util.FlansLog;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * Lazily generated far-distance driveable impostors.
 *
 * <p>
 * Every atlas cell is captured independently and at most one cell is generated
 * per client tick. Rendering only requests a cell; it is captured at the start of the
 * next frame, outside level rendering, so neither fog, the current view's lighting nor
 * a shader mod's world and shadow passes can reach the atlas. Until a requested view is
 * ready, callers retain the exact model renderer. The cache is render-thread-only and
 * deliberately excludes entity state:
 * captures use the existing neutral preview renderer so damaged or animated entities
 * cannot contaminate other instances of the same model and paintjob.
 * </p>
 *
 * <p>
 * Every view is captured under the level's lights as they fall on the model when it is not
 * turned. Where the mod's own shaders draw, a second page holds which way each texel of a view
 * faces, and a picture is drawn with the light its model has as it is turned now; under a shader
 * mod it keeps the light it was captured under.
 * </p>
 *
 * <p>
 * A vehicle whose turret turns is pictured in two layers, its hull and its turret, each with
 * views of its own. The turret's billboard is turned with the turret and drawn just in front of
 * the hull's, which it stands on. A view is drawn once every layer holds it.
 * </p>
 */
@NoArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public final class DriveableImpostorCache
{
    private static final int PITCH_ANGLES = 9;
    private static final float PITCH_STEP = 180F / (PITCH_ANGLES - 1);
    // Keep expanded angular coverage cheap until those views are actually visited.
    private static final int PAGE_COLUMNS = 4;
    private static final int PAGE_ROWS = 3;
    private static final float CAPTURE_MARGIN = 1.12F;
    private static final float HYSTERESIS = 1.2F;
    private static final float PREWARM_MULTIPLIER = 2F;
    private static final long CACHE_RETENTION_MILLIS = 2_000L;
    /** Least distance in blocks by which a turret's billboard lies in front of its hull's, and how it grows with distance for the depth buffer's precision. */
    private static final float MIN_TURRET_LEAD = 0.5F;
    private static final float TURRET_LEAD_PER_BLOCK = 0.002F;
    /** Vanilla's level light directions, before the view rotation is applied. */
    private static final Vector3f LEVEL_LIGHT_0 = new Vector3f(0.2F, 1F, -0.7F).normalize();
    private static final Vector3f LEVEL_LIGHT_1 = new Vector3f(-0.2F, 1F, 0.7F).normalize();

    /** Small MRU list; reverse lookup avoids allocating a cache key for every rendered entity. */
    private static final List<Entry> entries = new ArrayList<>(16);
    // Geometry LOD must also work for damaged vehicles and when the atlas cache is full.
    private static final IdentityHashMap<ModelDriveable, IdentityHashMap<DriveableType, ModelShape>> boundsCache = new IdentityHashMap<>();
    private static TextureTarget captureTarget;
    private static final ImpostorAtlasBlitter atlasBlitter = new ImpostorAtlasBlitter();
    private static Settings settings;
    private static long lastCaptureTick = Long.MIN_VALUE;
    /** The first cell requested since the last capture, captured before the next frame. */
    @Nullable
    private static Entry pendingEntry;
    private static int pendingLayer;
    private static int pendingYawIndex;
    private static int pendingPitchIndex;

    public record Result(boolean rendered, boolean usingImpostor, float projectedPixelDiameter, float modelRadius)
    {
        private static final Result EXACT_UNKNOWN = new Result(false, false, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY);

        /** The exact model must be drawn, with no distance measurement to base a threshold on. */
        public static Result notRendered()
        {
            return EXACT_UNKNOWN;
        }

        private static Result exact(float projectedPixelDiameter, float radius)
        {
            if (projectedPixelDiameter == Float.POSITIVE_INFINITY)
                return EXACT_UNKNOWN;
            return new Result(false, false, projectedPixelDiameter, radius);
        }
    }

    /**
     * Prepare the requested view and render it if it is ready and below the LOD
     * threshold. Returning {@code rendered == false} always means the exact model
     * must be rendered by the caller.
     */
    public static Result renderOrPrepare(ModelDriveable model, DriveableType type, ResourceLocation sourceTexture, boolean translucent, boolean cull, float red, float green, float blue,
        PoseStack poseStack, MultiBufferSource buffer, int packedLight, float projectionPixels, double cameraDistance, Vec3 cameraOffset, float entityYaw, float entityPitch, float entityRoll,
        float turretYaw, boolean allowImpostor, boolean wasUsingImpostor, float drawTint)
    {
        return renderOrPrepare(model, type, sourceTexture, translucent, cull, red, green, blue, poseStack, buffer, packedLight, projectionPixels, cameraDistance, cameraOffset, entityYaw, entityPitch,
            entityRoll, turretYaw, null, allowImpostor, wasUsingImpostor, 1F, OverlayTexture.NO_OVERLAY, drawTint, drawTint, drawTint, 1F);
    }

    /** Neutral-model atlas shared with externally posed instances; tint and damage overlays stay per draw. */
    public static Result renderPosedOrPrepare(ModelDriveable model, DriveableType type, ResourceLocation texture, boolean translucent, boolean cull, float typeRed, float typeGreen, float typeBlue,
        PoseStack pose, MultiBufferSource buffers, int light, int overlay, float red, float green, float blue, float alpha, float parentScale, float projectionPixels, double distance,
        Vec3 localCameraOffset, Quaternionf rotation, boolean allowImpostor, boolean wasUsingImpostor)
    {
        // A posed instance shows its model at rest, turret forward
        return renderOrPrepare(model, type, texture, translucent, cull, typeRed, typeGreen, typeBlue, pose, buffers, light, projectionPixels, distance, localCameraOffset, 0F, 0F, 0F, 0F,
            rotation, allowImpostor, wasUsingImpostor, parentScale, overlay, red, green, blue, alpha);
    }

    private static Result renderOrPrepare(ModelDriveable model, DriveableType type, ResourceLocation sourceTexture, boolean translucent, boolean cull, float red, float green, float blue,
        PoseStack poseStack, MultiBufferSource buffer, int packedLight, float projectionPixels, double cameraDistance, Vec3 cameraOffset, float entityYaw, float entityPitch, float entityRoll,
        float turretYaw, @Nullable Quaternionf suppliedRotation, boolean allowImpostor, boolean wasUsingImpostor, float parentScale, int overlay, float drawRed, float drawGreen, float drawBlue,
        float alpha)
    {
        ModClientConfig config = ModClientConfig.get();
        if (config == null || !config.enableDriveableLod || projectionPixels <= 0F || cameraDistance <= 0D)
            return Result.notRendered();

        ensureSettings(config);
        ModelBounds bounds = cachedBounds(model, type);
        if (!bounds.valid())
            return Result.notRendered();
        float radius = bounds.radius() * parentScale;
        float projectedPixels = DriveableLodPolicy.projectedDiameter(radius, projectionPixels, cameraDistance);
        Result exact = Result.exact(projectedPixels, radius);
        if (!allowImpostor)
            return exact;

        boolean groundVehicle = type instanceof VehicleType && !type.isFloatOnWater();
        float sizeDistanceScale = DriveableLodPolicy.distanceScale(radius, groundVehicle, (float) config.groundVehicleLodDistanceFactor);
        float minimumDistance = config.driveableImpostorMinimumDistance * sizeDistanceScale;
        float maximumDistance = config.driveableImpostorMaximumDistance > 0F ? config.driveableImpostorMaximumDistance * sizeDistanceScale : 0F;
        float impostorThreshold = DriveableLodPolicy.impostorThreshold((float) config.driveableImpostorPixelSize, cameraDistance, minimumDistance, maximumDistance, groundVehicle,
            settings.resolution(), screenHeight());
        if ((impostorThreshold <= 0F && maximumDistance <= 0F) || cameraDistance < minimumDistance / PREWARM_MULTIPLIER)
            return exact;

        Entry entry = getOrCreate(model, type, sourceTexture, translucent, cull, red, green, blue);
        if (entry == null || entry.failed)
            return exact;
        Quaternionf entityRotation = suppliedRotation != null
            ? suppliedRotation
            : new Quaternionf().rotateY(entityYaw * Mth.DEG_TO_RAD).rotateZ(entityPitch * Mth.DEG_TO_RAD).rotateX(entityRoll * Mth.DEG_TO_RAD);
        boolean withinPrewarmRange = impostorThreshold > 0F && projectedPixels <= impostorThreshold * PREWARM_MULTIPLIER;
        if (maximumDistance > 0F)
            withinPrewarmRange |= cameraDistance >= maximumDistance / PREWARM_MULTIPLIER;
        Vec3 offset = cameraOffset.reverse();
        LayerPose[] poses = new LayerPose[entry.layers.length];
        boolean captured = true;
        for (int layer = 0; layer < poses.length; layer++)
        {
            LayerPose pose = placeLayer(entry, layer, offset, entityRotation, turretYaw);
            ModelBounds layerBounds = entry.layers[layer].bounds;
            pose.view = selectView(pose.cameraOffset(), pose.rotation, layerBounds.centerX(), layerBounds.centerY(), layerBounds.centerZ(), settings.yawAngles());
            poses[layer] = pose;
            int cell = pose.view.pitchIndex() * settings.yawAngles() + pose.view.yawIndex();
            boolean pictured = entry.layers[layer].captured[cell];
            if (!pictured)
                captured = false;
            if ((!pictured || needsNormals(entry.layers[layer], cell)) && withinPrewarmRange && pendingEntry == null)
                request(entry, layer, pose.view);
        }

        if (!captured || cameraDistance < minimumDistance || !DriveableLodPolicy.withinImageQuality(projectedPixels, settings.resolution(), screenHeight(), wasUsingImpostor)
            || !shouldUseImpostor(projectedPixels, cameraDistance, impostorThreshold, maximumDistance, wasUsingImpostor))
            return exact;

        renderLayers(entry, poses, 0F, cameraOffset, poseStack, buffer, new Tint(packedLight, overlay, drawRed, drawGreen, drawBlue, alpha));
        return new Result(true, true, projectedPixels, radius);
    }

    static boolean shouldUseImpostor(float projectedPixels, double cameraDistance, float pixelThreshold, float maximumDistance, boolean wasUsingImpostor)
    {
        float activePixelThreshold = wasUsingImpostor ? pixelThreshold * HYSTERESIS : pixelThreshold;
        double activeDistanceThreshold = wasUsingImpostor ? maximumDistance / HYSTERESIS : maximumDistance;
        return (pixelThreshold > 0F && projectedPixels <= activePixelThreshold) || (maximumDistance > 0F && cameraDistance >= activeDistanceThreshold);
    }

    private static int screenHeight()
    {
        return Minecraft.getInstance().getWindow().getHeight();
    }

    /**
     * Whether a distant shape of this model looks too large for a picture of it, and has to be drawn from the model itself.
     *
     * @param projectionPixels
     *            pixels a block one block away covers; 0 before the first frame
     * @param wasPicture
     *            whether the shape was drawn as a picture until now, which it then stays a little longer
     */
    public static boolean needsModel(ModelDriveable model, DriveableType type, float projectionPixels, double cameraDistance, boolean wasPicture)
    {
        ModClientConfig config = ModClientConfig.get();
        if (config == null || projectionPixels <= 0F)
            return false;
        ModelBounds bounds = cachedBounds(model, type);
        if (!bounds.valid())
            return false;
        ensureSettings(config);
        return !DriveableLodPolicy.withinImageQuality(DriveableLodPolicy.projectedDiameter(bounds.radius(), projectionPixels, cameraDistance), settings.resolution(), screenHeight(), wasPicture);
    }

    public static void clear()
    {
        if (RenderSystem.isOnRenderThreadOrInit())
            clearNow();
        else
            RenderSystem.recordRenderCall(DriveableImpostorCache::clearNow);
    }

    private static void ensureSettings(ModClientConfig config)
    {
        Settings requested = new Settings(DriveableLodPolicy.resolution(config.driveableImpostorResolution, config.driveableImpostorQualityMultiplier),
            DriveableLodPolicy.yawAngles(config.driveableImpostorYawAngles, config.driveableImpostorQualityMultiplier), config.driveableImpostorCacheEntries);
        if (requested.equals(settings))
            return;
        clearNow();
        settings = requested;
    }

    @Nullable
    private static Entry getOrCreate(ModelDriveable model, DriveableType type, ResourceLocation sourceTexture, boolean translucent, boolean cull, float red, float green, float blue)
    {
        long now = net.minecraft.Util.getMillis();
        for (int index = entries.size() - 1; index >= 0; index--)
        {
            Entry existing = entries.get(index);
            if (!existing.matches(model, type, sourceTexture, translucent, cull, red, green, blue))
                continue;
            existing.lastUsedMillis = now;
            if (index != entries.size() - 1)
            {
                entries.remove(index);
                entries.add(existing);
            }
            return existing;
        }

        if (entries.size() >= settings.maxEntries())
        {
            Entry eldest = entries.get(0);
            if (now - eldest.lastUsedMillis < CACHE_RETENTION_MILLIS)
                return null;
            entries.remove(0);
            release(eldest);
        }

        Entry created = new Entry(model, type, sourceTexture, translucent, cull, red, green, blue, shape(model, type), now);
        entries.add(created);
        return created;
    }

    private static ModelBounds measureBounds(ModelDriveable model, DriveableType type, LayerKind kind)
    {
        BoundsConsumer bounds = new BoundsConsumer();
        PoseStack poseStack = new PoseStack();
        renderNeutralModel(model, type, kind, poseStack, bounds, LightTexture.FULL_BRIGHT, 1F, 1F, 1F, ModelCache.getRenderPasses(model));
        return bounds.toBounds();
    }

    /** The layers a model is pictured in: its hull and its turret apart when the turret turns on its own, else the whole. */
    private static ModelShape measureShape(ModelDriveable model, DriveableType type)
    {
        ModelBounds whole = measureBounds(model, type, LayerKind.WHOLE);
        if (whole.valid() && model instanceof ModelVehicle vehicle && vehicle.hasSeparableTurret())
        {
            ModelBounds hull = measureBounds(model, type, LayerKind.HULL);
            ModelBounds turret = measureBounds(model, type, LayerKind.TURRET);
            TurretFrame frame = TurretFrame.of(model, type);
            if (hull.valid() && turret.valid() && frame != null)
                return new ModelShape(whole, new LayerKind[]{LayerKind.HULL, LayerKind.TURRET}, new ModelBounds[]{hull, turret}, frame);
        }
        return new ModelShape(whole, new LayerKind[]{LayerKind.WHOLE}, new ModelBounds[]{whole}, null);
    }

    private static ModelShape shape(ModelDriveable model, DriveableType type)
    {
        return boundsCache.computeIfAbsent(model, ignored -> new IdentityHashMap<>()).computeIfAbsent(type, ignored -> measureShape(model, type));
    }

    private static ModelBounds cachedBounds(ModelDriveable model, DriveableType type)
    {
        return shape(model, type).whole;
    }

    /** Conservative radius about the model origin, including an off-center hull; needs no atlas entry. */
    public static float modelRadius(ModelDriveable model, DriveableType type)
    {
        ModelBounds bounds = cachedBounds(model, type);
        if (!bounds.valid())
            return Float.POSITIVE_INFINITY;
        return bounds.radius() + (float) Math.sqrt(bounds.centerX() * bounds.centerX() + bounds.centerY() * bounds.centerY() + bounds.centerZ() * bounds.centerZ());
    }

    /**
     * The surface of each layer the model is pictured in, as quads of four corners with a position in blocks and a
     * texture coordinate each, in the frame the model's rotation turns: the whole model, or its hull followed by its
     * turret when {@link #turnTurret} turns that apart. Empty for a model that cannot be measured.
     */
    public static float[][] surfaceQuads(ModelDriveable model, DriveableType type)
    {
        ModelShape shape = shape(model, type);
        if (!shape.whole.valid())
            return new float[0][];
        float[][] layers = new float[shape.kinds.length][];
        for (int layer = 0; layer < layers.length; layer++)
        {
            SurfaceConsumer surface = new SurfaceConsumer();
            renderNeutralModel(model, type, shape.kinds[layer], new PoseStack(), surface, LightTexture.FULL_BRIGHT, 1F, 1F, 1F, ModelCache.getRenderPasses(model));
            layers[layer] = surface.toArray();
        }
        return layers;
    }

    /** The way each corner of {@link #surfaceQuads} faces, three values each in the same order and frame. */
    public static float[][] surfaceNormals(ModelDriveable model, DriveableType type)
    {
        ModelShape shape = shape(model, type);
        if (!shape.whole.valid())
            return new float[0][];
        float[][] layers = new float[shape.kinds.length][];
        for (int layer = 0; layer < layers.length; layer++)
        {
            NormalConsumer normals = new NormalConsumer();
            renderNeutralModel(model, type, shape.kinds[layer], new PoseStack(), normals, LightTexture.FULL_BRIGHT, 1F, 1F, 1F, ModelCache.getRenderPasses(model));
            layers[layer] = Arrays.copyOf(normals.values, normals.size);
        }
        return layers;
    }

    /**
     * Draws the model itself for a distant shape, without an entity to take its state from: at rest, with the turret turned. The
     * pose's origin is the shape's. Parts too small on screen are left out as for any driveable.
     */
    public static void renderDistantModel(ModelDriveable model, DriveableType type, ResourceLocation texture, DistantPose shape, PoseStack poseStack, MultiBufferSource buffers, int light,
        float projectionPixels)
    {
        ModClientConfig config = ModClientConfig.get();
        ModelShape layers = shape(model, type);
        float minimumPixels = 0F;
        if (config.enableDriveableLod)
        {
            float distanceScale = DriveableLodPolicy.distanceScale(layers.whole.radius(), type instanceof VehicleType && !type.isFloatOnWater(), (float) config.groundVehicleLodDistanceFactor);
            minimumPixels = DriveableLodPolicy.partThreshold((float) config.minimumDriveablePartPixelSize, (float) config.maximumDriveableLodPartPixelSize, (float) config.driveableLodDetailMultiplier,
                shape.offset().length(), distanceScale);
        }
        int colour = type.getColour();
        float red = (colour >> 16 & 255) / 255F * shape.tint();
        float green = (colour >> 8 & 255) / 255F * shape.tint();
        float blue = (colour & 255) / 255F * shape.tint();
        boolean culling = minimumPixels > 0F && projectionPixels > 0F;
        poseStack.pushPose();
        poseStack.mulPose(shape.rotation());
        if (culling)
            ModelRendererTurbo.beginScreenSpaceCulling(minimumPixels, projectionPixels);
        try
        {
            for (LayerKind kind : layers.kinds)
            {
                poseStack.pushPose();
                if (kind == LayerKind.TURRET && layers.turret != null)
                {
                    Quaternionf turn = new Quaternionf();
                    Vector3f shift = new Vector3f();
                    layers.turret.turn(shape.turretYaw(), turn, shift);
                    poseStack.translate(shift.x(), shift.y(), shift.z());
                    poseStack.mulPose(turn);
                }
                for (EnumRenderPass renderPass : ModelCache.getRenderPasses(model))
                    GpuModelCache.render(buffers, renderPass, texture, config.useTranslucentRendering(type), config.useCullingRendering(type), true,
                        vertices -> renderNeutralModel(model, type, kind, poseStack, vertices, light, red, green, blue, List.of(renderPass)));
                poseStack.popPose();
            }
        }
        finally
        {
            if (culling)
                ModelRendererTurbo.endScreenSpaceCulling();
            poseStack.popPose();
        }
    }

    /**
     * Puts the turn of the model's turret by {@code turretYaw} degrees into {@code rotation} and {@code translation},
     * for the second layer of {@link #surfaceQuads}. False for a model whose turret does not turn apart from its hull.
     */
    public static boolean turnTurret(ModelDriveable model, DriveableType type, float turretYaw, Quaternionf rotation, Vector3f translation)
    {
        TurretFrame turret = shape(model, type).turret;
        if (turret == null)
            return false;
        turret.turn(turretYaw, rotation, translation);
        return true;
    }

    /**
     * The atlas a distant shape of this model and skin is drawn from, after asking for the views the camera has
     * of it. Null while some layer of it holds no captured view yet, while the cache holds no room for it, or when
     * the model cannot be pictured; the shape is then drawn another way. Unlike {@link #renderOrPrepare}, this does
     * not depend on the level of detail settings: a distant shape is always a picture once one is ready. The atlas
     * is shared with driveables of the same type and skin drawn as entities.
     *
     * @param cameraOffset
     *            the camera position minus the shape's origin
     * @param rotation
     *            the model's rotation about its origin, built as {@link #renderOrPrepare} builds it
     * @param turretYaw
     *            the yaw in degrees the model turns its turret by, as the driveable renderer turns it
     */
    @Nullable
    public static DistantAtlas requestDistant(ModelDriveable model, DriveableType type, ResourceLocation texture, Vec3 cameraOffset, Quaternionf rotation, float turretYaw)
    {
        ModClientConfig config = ModClientConfig.get();
        if (config == null)
            return null;
        ensureSettings(config);
        if (!cachedBounds(model, type).valid())
            return null;
        // As the driveable renderer draws the type, so that both find the same atlas
        int colour = type.getColour();
        Entry entry = getOrCreate(model, type, texture, config.useTranslucentRendering(type), config.useCullingRendering(type), (colour >> 16 & 255) / 255F, (colour >> 8 & 255) / 255F,
            (colour & 255) / 255F);
        if (entry == null || entry.failed)
            return null;
        Vec3 offset = cameraOffset.reverse();
        for (int layer = 0; layer < entry.layers.length; layer++)
        {
            if (distantView(entry, layer, placeLayer(entry, layer, offset, rotation, turretYaw)) == null)
                return null;
        }
        return new DistantAtlas(entry);
    }

    /**
     * Draws a distant shape as billboards of its model, in a pose whose origin is the camera. Each billboard is
     * pulled towards the camera and shrunk so that it keeps its size on screen, which keeps the ground a vehicle
     * stands on from cutting into its picture. False once nothing captured can be drawn.
     */
    public static boolean renderDistantBillboard(DistantAtlas atlas, DistantPose shape, PoseStack poseStack, MultiBufferSource buffers, int light)
    {
        LayerPose[] poses = distantPoses(atlas, shape);
        if (poses == null)
            return false;
        for (int layer = 0; layer < poses.length; layer++)
        {
            AtlasPage page = atlas.entry.layers[layer].pages[atlasCell(poses[layer].view.yawIndex(), poses[layer].view.pitchIndex(), settings.yawAngles()).pageIndex()];
            if (page == null || page.location == null)
                return false;
        }
        renderLayers(atlas.entry, poses, shape.pull(), Vec3.ZERO, poseStack, buffers, new Tint(light, OverlayTexture.NO_OVERLAY, shape.tint(), shape.tint(), shape.tint(), 1F));
        return true;
    }

    /**
     * Puts the billboards of a distant shape into {@code out}, relative to the camera and pulled towards it as
     * {@link #renderDistantBillboard} pulls them: one, or a hull's followed by its turret's. {@code out} holds at
     * least {@link DistantBillboard#MAX_LAYERS}.
     *
     * @return how many billboards were put into {@code out}; none once nothing captured can be drawn
     */
    public static int fillDistantBillboards(DistantAtlas atlas, DistantPose shape, DistantBillboard[] out)
    {
        LayerPose[] poses = distantPoses(atlas, shape);
        if (poses == null || out.length < poses.length)
            return 0;
        Entry entry = atlas.entry;
        AtlasCell[] cells = new AtlasCell[poses.length];
        for (int layer = 0; layer < poses.length; layer++)
        {
            cells[layer] = atlasCell(poses[layer].view.yawIndex(), poses[layer].view.pitchIndex(), settings.yawAngles());
            AtlasPage page = entry.layers[layer].pages[cells[layer].pageIndex()];
            if (page == null || page.texture == null)
                return 0;
        }

        float[] scales = layerScales(entry, poses, shape.pull());
        for (int layer = 0; layer < poses.length; layer++)
        {
            Layer pictured = entry.layers[layer];
            LayerPose pose = poses[layer];
            DistantBillboard billboard = out[layer];
            float[] uvs = cellUvs(cells[layer]);
            AtlasPage page = pictured.pages[cells[layer].pageIndex()];
            billboard.texture = page.texture.getId();
            billboard.normalTexture = page.normals != null && pictured.lit[poses[layer].view.pitchIndex() * settings.yawAngles() + poses[layer].view.yawIndex()] ? page.normals.getId() : 0;
            billboard.rotation.set(pose.rotation);
            billboard.atlasWidth = (float) settings.resolution() * PAGE_COLUMNS;
            billboard.atlasHeight = (float) settings.resolution() * PAGE_ROWS;
            billboard.u0 = uvs[0];
            billboard.u1 = uvs[1];
            billboard.v0 = uvs[2];
            billboard.v1 = uvs[3];
            Quaternionf facing = pose.view.billboardRotation(pose.rotation);
            float halfExtent = pictured.bounds.halfExtent();
            billboard.center.set(layerCenter(pictured, pose));
            billboard.right.set(halfExtent, 0F, 0F).rotate(facing);
            billboard.up.set(0F, halfExtent, 0F).rotate(facing);
            billboard.center.mul(scales[layer]);
            billboard.right.mul(scales[layer]);
            billboard.up.mul(scales[layer]);
        }
        return poses.length;
    }

    /** Radius in blocks of the model the atlas pictures, about the model's centre. */
    public static float distantRadius(DistantAtlas atlas)
    {
        return atlas.entry.shape.whole.radius();
    }

    /** Each layer of a distant shape placed and given the view to draw, or null once some layer has none. */
    @Nullable
    private static LayerPose[] distantPoses(DistantAtlas atlas, DistantPose shape)
    {
        Entry entry = atlas.entry;
        LayerPose[] poses = new LayerPose[entry.layers.length];
        for (int layer = 0; layer < poses.length; layer++)
        {
            LayerPose pose = placeLayer(entry, layer, shape.offset(), shape.rotation(), shape.turretYaw());
            pose.view = distantView(entry, layer, pose);
            if (pose.view == null)
                return null;
            poses[layer] = pose;
        }
        return poses;
    }

    /**
     * The view of a layer of a distant shape to draw: the camera's own once captured, else the nearest captured
     * one, still facing the camera. Asks for the camera's own when it is missing. Null once the atlas is gone or
     * the layer holds none.
     */
    @Nullable
    private static ViewSelection distantView(Entry entry, int layerIndex, LayerPose pose)
    {
        // A clear or an eviction releases the entry's pages; a settings change also replaces the cell layout
        if (settings == null || entry.failed || !entries.contains(entry))
            return null;
        Layer layer = entry.layers[layerIndex];
        int yawAngles = settings.yawAngles();
        ViewSelection view = selectView(pose.cameraOffset(), pose.rotation, layer.bounds.centerX(), layer.bounds.centerY(), layer.bounds.centerZ(), yawAngles);
        int wanted = view.pitchIndex() * yawAngles + view.yawIndex();
        if ((!layer.captured[wanted] || needsNormals(layer, wanted)) && pendingEntry == null)
            request(entry, layerIndex, view);
        int cell = nearestCaptured(layer.captured, yawAngles, view.yawIndex(), view.pitchIndex());
        if (cell < 0)
            return null;
        return new ViewSelection(cell % yawAngles, cell / yawAngles, view.viewYaw(), view.viewPitch());
    }

    /** Whether a captured view still lacks the normals it could be lit from. */
    private static boolean needsNormals(Layer layer, int cell)
    {
        return layer.captured[cell] && !layer.lit[cell] && ImpostorShaders.usable();
    }

    /** Asks for a view of a layer to be captured before the next frame. */
    private static void request(Entry entry, int layer, ViewSelection view)
    {
        pendingEntry = entry;
        pendingLayer = layer;
        pendingYawIndex = view.yawIndex();
        pendingPitchIndex = view.pitchIndex();
    }

    /**
     * Where a layer of a shape is drawn: the hull or the whole model at the shape's origin with its rotation, the
     * turret turned about its pivot on top of that.
     *
     * @param offset
     *            the shape's origin minus the camera position
     */
    private static LayerPose placeLayer(Entry entry, int layer, Vec3 offset, Quaternionf rotation, float turretYaw)
    {
        LayerPose pose = new LayerPose();
        pose.rotation.set(rotation);
        pose.origin.set((float) offset.x, (float) offset.y, (float) offset.z);
        TurretFrame turret = entry.shape.turret;
        if (entry.layers[layer].kind == LayerKind.TURRET && turret != null)
        {
            Quaternionf turn = new Quaternionf();
            Vector3f shift = new Vector3f();
            turret.turn(turretYaw, turn, shift);
            pose.origin.add(shift.rotate(rotation));
            pose.rotation.mul(turn);
        }
        return pose;
    }

    /** The centre of a layer's billboard relative to the camera, before it is pulled. */
    private static Vector3f layerCenter(Layer layer, LayerPose pose)
    {
        return new Vector3f(layer.bounds.centerX(), layer.bounds.centerY(), layer.bounds.centerZ()).rotate(pose.rotation).add(pose.origin);
    }

    /** Scales about the camera of each layer's billboard: the hull's pulled {@code pull} blocks nearer, the turret's in front of it. */
    private static float[] layerScales(Entry entry, LayerPose[] poses, float pull)
    {
        float[] scales = new float[poses.length];
        float hullDistance = layerCenter(entry.layers[0], poses[0]).length();
        scales[0] = pullScale(hullDistance, pull);
        for (int layer = 1; layer < poses.length; layer++)
            scales[layer] = turretScale(layerCenter(entry.layers[layer], poses[layer]).length(), hullDistance * scales[0], pull);
        return scales;
    }

    /**
     * Draws each layer's billboard. Each is scaled about the camera, which leaves its picture where it was on screen.
     *
     * @param camera
     *            the camera position in the pose
     */
    private static void renderLayers(Entry entry, LayerPose[] poses, float pull, Vec3 camera, PoseStack poseStack, MultiBufferSource buffer, Tint tint)
    {
        float[] scales = layerScales(entry, poses, pull);
        for (int layer = 0; layer < poses.length; layer++)
        {
            LayerPose pose = poses[layer];
            double scale = scales[layer];
            poseStack.pushPose();
            poseStack.translate(camera.x * (1D - scale), camera.y * (1D - scale), camera.z * (1D - scale));
            poseStack.scale((float) scale, (float) scale, (float) scale);
            poseStack.translate(camera.x + pose.origin.x, camera.y + pose.origin.y, camera.z + pose.origin.z);
            renderBillboard(entry.layers[layer], pose, poseStack, buffer, tint);
            poseStack.popPose();
        }
    }

    /**
     * The captured cell, numbered {@code pitchIndex * yawAngles + yawIndex}, whose view is nearest the given one,
     * or -1 when none is captured. A yaw step turns the view by less towards the poles, so it counts for less there.
     */
    static int nearestCaptured(boolean[] captured, int yawAngles, int yawIndex, int pitchIndex)
    {
        int wanted = pitchIndex * yawAngles + yawIndex;
        if (captured[wanted])
            return wanted;
        int best = -1;
        float bestCost = Float.POSITIVE_INFINITY;
        float yawStep = 360F / yawAngles;
        for (int pitch = 0; pitch < PITCH_ANGLES; pitch++)
        {
            float yawWeight = Math.abs(Mth.cos(capturePitch(pitch) * Mth.DEG_TO_RAD));
            float pitchCost = Math.abs(pitch - pitchIndex) * PITCH_STEP;
            for (int yaw = 0; yaw < yawAngles; yaw++)
            {
                int cell = pitch * yawAngles + yaw;
                if (!captured[cell])
                    continue;
                int steps = Math.abs(yaw - yawIndex);
                float cost = pitchCost + Math.min(steps, yawAngles - steps) * yawStep * yawWeight;
                if (cost < bestCost)
                {
                    bestCost = cost;
                    best = cell;
                }
            }
        }
        return best;
    }

    /** Scale about the camera that brings a billboard {@code distance} blocks away {@code pull} blocks nearer; 1 when it is too near to move. */
    static float pullScale(double distance, float pull)
    {
        // Written so that a NaN distance or pull leaves the billboard where it is
        if (pull > 0F && distance > 2D * pull)
            return (float) ((distance - pull) / distance);
        return 1F;
    }

    /**
     * Scale about the camera of a turret's billboard {@code turretDistance} blocks away: pulled as its hull's is, and
     * further where needed to lie a little in front of the hull's, drawn {@code hullDistance} blocks away, so that
     * the turret, which stands on the hull, is drawn over it.
     */
    static float turretScale(float turretDistance, float hullDistance, float pull)
    {
        float pulled = pullScale(turretDistance, pull);
        float lead = Math.max(MIN_TURRET_LEAD, hullDistance * TURRET_LEAD_PER_BLOCK);
        float target = Math.min(turretDistance * pulled, hullDistance - lead);
        // Written so that a NaN distance leaves the pulled scale, and a camera between the two does not flip the turret
        if (turretDistance > 0F && target > turretDistance * 0.5F)
            return target / turretDistance;
        return pulled;
    }

    /**
     * Captures the cell requested while rendering. Call at the start of a frame, before
     * any level rendering, with the main render target bound.
     */
    public static void capturePending()
    {
        Entry entry = pendingEntry;
        if (entry == null)
            return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null)
        {
            pendingEntry = null;
            return;
        }
        long gameTick = minecraft.level.getGameTime();
        if (lastCaptureTick == gameTick)
            return;
        pendingEntry = null;
        // Eviction or a settings change may have released the entry since the request.
        if (entry.failed || !entries.contains(entry))
            return;
        if (pendingLayer < 0 || pendingLayer >= entry.layers.length)
            return;
        Layer layer = entry.layers[pendingLayer];
        int cellIndex = pendingPitchIndex * settings.yawAngles() + pendingYawIndex;
        if (layer.captured[cellIndex] && !needsNormals(layer, cellIndex))
            return;
        // The picture is kept, so it has to wait for a skin still loading in the background; the cell is requested again
        if (!PackTextures.isReady(entry.sourceTexture))
            return;
        lastCaptureTick = gameTick;
        captureOneCell(entry, layer, pendingYawIndex, pendingPitchIndex, cellIndex);
    }

    private static void captureOneCell(Entry entry, Layer layer, int yawIndex, int pitchIndex, int cellIndex)
    {
        try
        {
            ensureAtlas(layer, yawIndex, pitchIndex);
            ensureCaptureTarget();
            if (!layer.captured[cellIndex])
            {
                capture(entry, layer, yawIndex, pitchIndex, false);
                layer.captured[cellIndex] = true;
            }
            if (needsNormals(layer, cellIndex))
            {
                ensureNormals(layer.pages[atlasCell(yawIndex, pitchIndex, settings.yawAngles()).pageIndex()]);
                capture(entry, layer, yawIndex, pitchIndex, true);
                layer.lit[cellIndex] = true;
            }
        }
        catch (Exception | LinkageError e)
        {
            entry.failed = true;
            release(entry);
            FlansLog.log.warn("Disabling generated LOD impostor for model {} and texture {}: {}", entry.model.getClass().getName(), entry.sourceTexture, e.toString());
        }
    }

    /**
     * Draws one view of a layer into its cell: its picture, or with {@code normals} which way each texel of that
     * picture faces in the model's frame.
     */
    private static void capture(Entry entry, Layer layer, int yawIndex, int pitchIndex, boolean normals)
    {
        int restoreDrawFramebuffer = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int restoreReadFramebuffer = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int[] restoreViewport = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, restoreViewport);
        Matrix4f restoreProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting restoreSorting = RenderSystem.getVertexSorting();
        boolean modelViewPushed = false;

        try
        {
            float halfExtent = layer.bounds.halfExtent();
            Matrix4f projection = new Matrix4f().setOrtho(-halfExtent, halfExtent, -halfExtent, halfExtent, -halfExtent * 4F, halfExtent * 4F);

            captureTarget.setClearColor(0F, 0F, 0F, 0F);
            captureTarget.clear(Minecraft.ON_OSX);
            captureTarget.bindWrite(true);
            RenderSystem.setProjectionMatrix(projection, VertexSorting.ORTHOGRAPHIC_Z);

            VertexPlatform.pushModelView();
            modelViewPushed = true;
            VertexPlatform.resetModelView();
            RenderSystem.applyModelViewMatrix();

            PoseStack capturePose = new PoseStack();
            capturePose.mulPose(Axis.XP.rotationDegrees(capturePitch(pitchIndex)));
            capturePose.mulPose(Axis.YP.rotationDegrees(360F * yawIndex / settings.yawAngles()));
            capturePose.translate(-layer.bounds.centerX(), -layer.bounds.centerY(), -layer.bounds.centerZ());
            // Light every cell from above as in the level, rotated into this view, and without fog.
            Matrix4f view = capturePose.last().pose();
            RenderSystem.setShaderLights(view.transformDirection(new Vector3f(LEVEL_LIGHT_0)), view.transformDirection(new Vector3f(LEVEL_LIGHT_1)));
            FogRenderer.setupNoFog();

            // 1.21 buffers own off-heap memory: one per capture, closed even when a custom model fails midway.
            try (ByteBufferBuilder captureBuilder = new ByteBufferBuilder(256))
            {
                MultiBufferSource.BufferSource captureBuffer = MultiBufferSource.immediate(captureBuilder);
                for (EnumRenderPass renderPass : ModelCache.getRenderPasses(entry.model))
                {
                    PoseStack layerPose = new PoseStack();
                    layerPose.last().pose().mul(capturePose.last().pose());
                    RenderType renderType;
                    if (normals)
                    {
                        // Only positions are turned into the view, so that normals arrive in the model's frame; what lights itself gets none
                        if (renderPass != EnumRenderPass.DEFAULT)
                            layerPose.last().normal().zero();
                        renderType = CustomRenderType.impostorNormals(entry.sourceTexture);
                    }
                    else
                    {
                        // Normals are turned with the positions, towards the lights turned the same way above
                        layerPose.last().normal().mul(capturePose.last().normal());
                        renderType = renderPass.getRenderType(entry.sourceTexture, entry.translucent, entry.cull);
                    }
                    renderNeutralModel(entry.model, entry.type, layer.kind, layerPose, captureBuffer.getBuffer(renderType), LightTexture.FULL_BRIGHT, entry.red, entry.green, entry.blue,
                        List.of(renderPass));
                    captureBuffer.endBatch();
                }
            }

            AtlasCell cell = atlasCell(yawIndex, pitchIndex, settings.yawAngles());
            AtlasPage page = layer.pages[cell.pageIndex()];
            atlasBlitter.copyFlipped(captureTarget.frameBufferId, (normals ? page.normals : page.texture).getId(), settings.resolution(), cell.column(), cell.row());
        }
        finally
        {
            if (modelViewPushed)
            {
                VertexPlatform.popModelView();
                RenderSystem.applyModelViewMatrix();
            }
            RenderSystem.setProjectionMatrix(restoreProjection, restoreSorting);
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, restoreReadFramebuffer);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, restoreDrawFramebuffer);
            RenderSystem.viewport(restoreViewport[0], restoreViewport[1], restoreViewport[2], restoreViewport[3]);
        }
    }

    private static void renderNeutralModel(ModelDriveable model, DriveableType type, LayerKind kind, PoseStack poseStack, VertexConsumer vertices, int packedLight, float red, float green,
        float blue, List<EnumRenderPass> passes)
    {
        poseStack.pushPose();
        LegacyTransformApplier.applyModelTransform(model, type, poseStack);
        float scale = type.getModelScale();
        poseStack.scale(scale, scale, scale);
        for (EnumRenderPass renderPass : passes)
        {
            // Only a vehicle model is ever split into a hull and a turret
            if (kind == LayerKind.HULL && model instanceof ModelVehicle vehicle)
                vehicle.renderHullPreview(type, poseStack, vertices, packedLight, OverlayTexture.NO_OVERLAY, red, green, blue, 1F, 1F, renderPass);
            else if (kind == LayerKind.TURRET && model instanceof ModelVehicle vehicle)
                vehicle.renderTurretPreview(type, poseStack, vertices, packedLight, OverlayTexture.NO_OVERLAY, red, green, blue, 1F, 1F, renderPass);
            else
                model.render(type, poseStack, vertices, packedLight, OverlayTexture.NO_OVERLAY, red, green, blue, 1F, 1F, renderPass);
        }
        poseStack.popPose();
    }

    private static void ensureAtlas(Layer layer, int yawIndex, int pitchIndex)
    {
        int pageIndex = atlasCell(yawIndex, pitchIndex, settings.yawAngles()).pageIndex();
        if (layer.pages[pageIndex] != null)
            return;
        AtlasPage page = new AtlasPage();
        // Install first so the failure path also releases a partially created page.
        layer.pages[pageIndex] = page;
        int width = settings.resolution() * PAGE_COLUMNS;
        int height = settings.resolution() * PAGE_ROWS;
        page.texture = new DynamicTexture(new NativeImage(width, height, true));
        page.texture.setFilter(true, false);
        page.location = Minecraft.getInstance().getTextureManager().register("flans_driveable_impostor", page.texture);
    }

    /** Makes the page that holds which way the texels of a page of pictures face. */
    private static void ensureNormals(AtlasPage page)
    {
        if (page.normals != null)
            return;
        page.normals = new DynamicTexture(new NativeImage(settings.resolution() * PAGE_COLUMNS, settings.resolution() * PAGE_ROWS, true));
        page.normals.setFilter(false, false);
        page.normalLocation = Minecraft.getInstance().getTextureManager().register("flans_driveable_impostor_normals", page.normals);
    }

    private static void ensureCaptureTarget()
    {
        if (captureTarget != null && captureTarget.width == settings.resolution() && captureTarget.height == settings.resolution())
            return;
        if (captureTarget != null)
            captureTarget.destroyBuffers();
        captureTarget = new TextureTarget(settings.resolution(), settings.resolution(), true, Minecraft.ON_OSX);
    }

    /** Draws one layer's billboard, in a pose whose origin is the layer's. */
    private static void renderBillboard(Layer layer, LayerPose layerPose, PoseStack poseStack, MultiBufferSource buffer, Tint tint)
    {
        ViewSelection view = layerPose.view;
        AtlasCell cell = atlasCell(view.yawIndex(), view.pitchIndex(), settings.yawAngles());
        AtlasPage page = layer.pages[cell.pageIndex()];
        float[] uvs = cellUvs(cell);
        float u0 = uvs[0];
        float u1 = uvs[1];
        float v0 = uvs[2];
        float v1 = uvs[3];

        Vector3f offset = new Vector3f(layer.bounds.centerX(), layer.bounds.centerY(), layer.bounds.centerZ()).rotate(layerPose.rotation);
        float halfExtent = layer.bounds.halfExtent();
        // The pose so far turns the model's frame, turned as the model is, into the space the level's lights are given in
        Quaternionf turn = page.normalLocation != null && layer.lit[view.pitchIndex() * settings.yawAngles() + view.yawIndex()] && ImpostorShaders.usable()
            ? lightTurn(poseStack.last().normal(), layerPose.rotation)
            : null;
        poseStack.pushPose();
        poseStack.translate(offset.x(), offset.y(), offset.z());
        poseStack.mulPose(view.billboardRotation(layerPose.rotation));
        PoseStack.Pose pose = poseStack.last();
        if (turn == null)
        {
            VertexConsumer vertices = buffer.getBuffer(EnumRenderPass.DEFAULT.getRenderType(page.location, true, false));
            vertex(pose, vertices, -halfExtent, -halfExtent, u0, v1, tint);
            vertex(pose, vertices, halfExtent, -halfExtent, u1, v1, tint);
            vertex(pose, vertices, halfExtent, halfExtent, u1, v0, tint);
            vertex(pose, vertices, -halfExtent, halfExtent, u0, v0, tint);
        }
        else
        {
            if (page.litType == null)
                page.litType = CustomRenderType.impostorLit(page.location, page.normalLocation);
            VertexConsumer vertices = buffer.getBuffer(page.litType);
            litVertex(pose, vertices, -halfExtent, -halfExtent, u0, v1, tint, turn);
            litVertex(pose, vertices, halfExtent, -halfExtent, u1, v1, tint, turn);
            litVertex(pose, vertices, halfExtent, halfExtent, u1, v0, tint, turn);
            litVertex(pose, vertices, -halfExtent, halfExtent, u0, v0, tint, turn);
        }
        poseStack.popPose();
    }

    /**
     * The unit quaternion that turns a normal in the frame of a model into the space of {@code normalMatrix}, with a
     * scalar part that is not negative, so that its vector part alone tells it.
     */
    static Quaternionf lightTurn(Matrix3f normalMatrix, Quaternionf modelRotation)
    {
        Quaternionf turn = new Quaternionf().setFromUnnormalized(normalMatrix).mul(modelRotation).normalize();
        if (turn.w() < 0F)
            turn.set(-turn.x(), -turn.y(), -turn.z(), -turn.w());
        return turn;
    }

    /** A corner of a billboard lit from its normals, which carries the turn of those normals where its own normal would be. */
    // One argument per value of the corner, as its unlit counterpart, and the turn.
    @SuppressWarnings("java:S107")
    private static void litVertex(PoseStack.Pose pose, VertexConsumer vertices, float x, float y, float u, float v, Tint tint, Quaternionf turn)
    {
        Vector3f position = pose.pose().transformPosition(x, y, 0F, new Vector3f());
        VertexPlatform.vertex(vertices, position.x(), position.y(), position.z(), tint.red(), tint.green(), tint.blue(), tint.alpha(), u, v, tint.overlay(), tint.light(), turn.x(), turn.y(),
            turn.z());
    }

    /**
     * Texture coordinates of a cell, {@code u0, u1, v0, v1}, half a texel inside its edges so that filtering never
     * reads a neighbouring cell.
     */
    private static float[] cellUvs(AtlasCell cell)
    {
        int resolution = settings.resolution();
        float atlasWidth = (float) resolution * PAGE_COLUMNS;
        float atlasHeight = (float) resolution * PAGE_ROWS;
        float inset = 0.5F;
        return new float[]{(cell.column() * resolution + inset) / atlasWidth, ((cell.column() + 1) * resolution - inset) / atlasWidth, (cell.row() * resolution + inset) / atlasHeight,
            ((cell.row() + 1) * resolution - inset) / atlasHeight};
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer vertices, float x, float y, float u, float v, Tint tint)
    {
        VertexPlatform.vertex(vertices, pose, x, y, 0F, tint.red(), tint.green(), tint.blue(), tint.alpha(), u, v, tint.overlay(), tint.light(), 0F, 1F, 0F);
    }

    private static int yawIndex(float viewYaw, int yawAngles)
    {
        float normalized = Mth.positiveModulo(viewYaw, 360F);
        return Mth.floor(normalized / 360F * yawAngles + 0.5F) % yawAngles;
    }

    private static int pitchIndex(float viewPitch)
    {
        return Mth.clamp(Math.round((viewPitch + 90F) / PITCH_STEP), 0, PITCH_ANGLES - 1);
    }

    static float capturePitch(int pitchIndex)
    {
        return -90F + pitchIndex * PITCH_STEP;
    }

    static AtlasCell atlasCell(int yawIndex, int pitchIndex, int yawAngles)
    {
        int pagesPerPitch = (yawAngles + PAGE_COLUMNS - 1) / PAGE_COLUMNS;
        return new AtlasCell(pitchIndex / PAGE_ROWS * pagesPerPitch + yawIndex / PAGE_COLUMNS, yawIndex % PAGE_COLUMNS, pitchIndex % PAGE_ROWS);
    }

    record AtlasCell(int pageIndex, int column, int row)
    {}

    /**
     * Selects an atlas view from the camera's position in model space. Looking in
     * another direction without moving the camera must not make a different side
     * of the vehicle appear. The inverse entity rotation also handles pitched and
     * rolled aircraft without relying on the world render pose's Euler angles.
     */
    static ViewSelection selectView(Vec3 cameraOffset, Quaternionf entityRotation, float centerX, float centerY, float centerZ, int yawAngles)
    {
        Vector3f localCamera = new Vector3f((float) cameraOffset.x(), (float) cameraOffset.y(), (float) cameraOffset.z());
        new Quaternionf(entityRotation).conjugate().transform(localCamera);
        localCamera.sub(centerX, centerY, centerZ);
        if (!Float.isFinite(localCamera.lengthSquared()) || localCamera.lengthSquared() <= 1.0E-6F)
            return new ViewSelection(0, PITCH_ANGLES / 2, 0F, 0F);

        localCamera.normalize();
        // Azimuth is undefined at the poles. A stable view avoids noise from the
        // inverse rotation selecting arbitrary top/bottom captures.
        double horizontal = Math.hypot(localCamera.x(), localCamera.z());
        if (horizontal <= 1.0E-5D)
        {
            float polePitch = localCamera.y() < 0F ? -90F : 90F;
            return new ViewSelection(0, pitchIndex(polePitch), 0F, polePitch);
        }
        // Capturing rotates the model, so its yaw is opposite the model-space
        // azimuth from the model towards the camera.
        float captureYaw = -(float) Math.toDegrees(Math.atan2(localCamera.x(), localCamera.z()));
        float capturePitch = (float) Math.toDegrees(Math.atan2(localCamera.y(), horizontal));
        return new ViewSelection(yawIndex(captureYaw, yawAngles), pitchIndex(capturePitch), captureYaw, capturePitch);
    }

    record ViewSelection(int yawIndex, int pitchIndex, float viewYaw, float viewPitch)
    {
        /**
         * Undo the continuous capture rotation, then restore the entity rotation.
         * This faces the model center towards the camera while preserving bank and
         * screen orientation, including when the camera looks away from the model.
         */
        Quaternionf billboardRotation(Quaternionf entityRotation)
        {
            return new Quaternionf(entityRotation).rotateY(-viewYaw * Mth.DEG_TO_RAD).rotateX(-viewPitch * Mth.DEG_TO_RAD);
        }
    }

    private static void clearNow()
    {
        for (Entry entry : entries)
            release(entry);
        entries.clear();
        boundsCache.clear();
        pendingEntry = null;
        atlasBlitter.close();
        if (captureTarget != null)
        {
            captureTarget.destroyBuffers();
            captureTarget = null;
        }
        settings = null;
        lastCaptureTick = Long.MIN_VALUE;
    }

    private static void release(Entry entry)
    {
        for (Layer layer : entry.layers)
        {
            for (int index = 0; index < layer.pages.length; index++)
            {
                AtlasPage page = layer.pages[index];
                if (page == null)
                    continue;
                if (page.location != null)
                    Minecraft.getInstance().getTextureManager().release(page.location);
                else if (page.texture != null)
                    page.texture.close();
                if (page.normalLocation != null)
                    Minecraft.getInstance().getTextureManager().release(page.normalLocation);
                else if (page.normals != null)
                    page.normals.close();
                layer.pages[index] = null;
            }
        }
    }

    private record Settings(int resolution, int yawAngles, int maxEntries)
    {
        private int cellCount()
        {
            return yawAngles * PITCH_ANGLES;
        }

        private int pageCount()
        {
            return (yawAngles + PAGE_COLUMNS - 1) / PAGE_COLUMNS * ((PITCH_ANGLES + PAGE_ROWS - 1) / PAGE_ROWS);
        }
    }

    private static final class AtlasPage
    {
        private DynamicTexture texture;
        private ResourceLocation location;
        /** Which way the texels of the views lit from their normals face, or null while none is. */
        @Nullable
        private DynamicTexture normals;
        @Nullable
        private ResourceLocation normalLocation;
        /** Draws the page lit from its normals; made on first use. */
        @Nullable
        private RenderType litType;
    }

    private static final class Entry
    {
        private final ModelDriveable model;
        private final DriveableType type;
        private final ResourceLocation sourceTexture;
        private final boolean translucent;
        private final boolean cull;
        private final float red;
        private final float green;
        private final float blue;
        private final ModelShape shape;
        private final Layer[] layers;
        private boolean failed;
        private long lastUsedMillis;

        private Entry(ModelDriveable model, DriveableType type, ResourceLocation sourceTexture, boolean translucent, boolean cull, float red, float green, float blue, ModelShape shape,
            long lastUsedMillis)
        {
            this.model = model;
            this.type = type;
            this.sourceTexture = sourceTexture;
            this.translucent = translucent;
            this.cull = cull;
            this.red = red;
            this.green = green;
            this.blue = blue;
            this.shape = shape;
            this.layers = new Layer[shape.kinds.length];
            for (int layer = 0; layer < layers.length; layer++)
                layers[layer] = new Layer(shape.kinds[layer], shape.bounds[layer], settings.cellCount(), settings.pageCount());
            this.lastUsedMillis = lastUsedMillis;
        }

        private boolean matches(ModelDriveable otherModel, DriveableType otherType, ResourceLocation otherTexture, boolean otherTranslucent, boolean otherCull, float otherRed, float otherGreen,
            float otherBlue)
        {
            return model == otherModel && type == otherType && sourceTexture.equals(otherTexture) && translucent == otherTranslucent && cull == otherCull
                && Float.floatToIntBits(red) == Float.floatToIntBits(otherRed) && Float.floatToIntBits(green) == Float.floatToIntBits(otherGreen)
                && Float.floatToIntBits(blue) == Float.floatToIntBits(otherBlue);
        }
    }

    /** What a layer of an atlas pictures: the whole model, or the hull or the turret of one whose turret turns. */
    private enum LayerKind
    {
        WHOLE, HULL, TURRET
    }

    /** The views of one layer of a model, with the bounds they are captured about. */
    private static final class Layer
    {
        private final LayerKind kind;
        private final ModelBounds bounds;
        private final boolean[] captured;
        /** The views whose normals are captured too, which can be lit as the model is turned. */
        private final boolean[] lit;
        private final AtlasPage[] pages;

        private Layer(LayerKind kind, ModelBounds bounds, int cellCount, int pageCount)
        {
            this.kind = kind;
            this.bounds = bounds;
            this.captured = new boolean[cellCount];
            this.lit = new boolean[cellCount];
            this.pages = new AtlasPage[pageCount];
        }
    }

    /** How a model is pictured, measured once per model and type: its whole bounds, and the layers of its atlas. */
    private static final class ModelShape
    {
        private final ModelBounds whole;
        private final LayerKind[] kinds;
        private final ModelBounds[] bounds;
        @Nullable
        private final TurretFrame turret;

        private ModelShape(ModelBounds whole, LayerKind[] kinds, ModelBounds[] bounds, @Nullable TurretFrame turret)
        {
            this.whole = whole;
            this.kinds = kinds;
            this.bounds = bounds;
            this.turret = turret;
        }
    }

    /** Where one layer of a shape is drawn this frame, and the view of it that is drawn. */
    private static final class LayerPose
    {
        /** The layer's origin relative to the camera. */
        private final Vector3f origin = new Vector3f();
        private final Quaternionf rotation = new Quaternionf();
        @Nullable
        private ViewSelection view;

        private Vec3 cameraOffset()
        {
            return new Vec3(-origin.x, -origin.y, -origin.z);
        }
    }

    /** How a billboard is lit and coloured. */
    private record Tint(int light, int overlay, float red, float green, float blue, float alpha)
    {}

    /**
     * Turns the turret layer of a model about the turret's pivot, as {@code ModelVehicle#renderTurret} turns the
     * turret inside the model's own transform, but about the model origin the layers are pictured from.
     */
    static final class TurretFrame
    {
        private final Matrix4f model;
        private final Matrix4f inverse;
        private final float originX;
        private final float originY;
        private final float originZ;

        /**
         * @param model
         *            the transform from the model's own frame, which the turret turns in, to the frame it is pictured in
         */
        TurretFrame(Matrix4f model, float originX, float originY, float originZ)
        {
            this.model = new Matrix4f(model);
            this.inverse = new Matrix4f(model).invert();
            this.originX = originX;
            this.originY = originY;
            this.originZ = originZ;
        }

        /** The turret frame of a model as the driveable renderer transforms it, or null when it cannot be turned. */
        @Nullable
        static TurretFrame of(ModelDriveable model, DriveableType type)
        {
            PoseStack pose = new PoseStack();
            LegacyTransformApplier.applyModelTransform(model, type, pose);
            float scale = type.getModelScale();
            pose.scale(scale, scale, scale);
            Matrix4f transform = pose.last().pose();
            // A flattened transform has no inverse to turn the turret within
            if (!transform.isFinite() || Math.abs(transform.determinant()) <= 1.0E-9F)
                return null;
            com.flansmod.common.vector.Vector3f origin = type.getTurretOrigin();
            return origin == null ? new TurretFrame(transform, 0F, 0F, 0F) : new TurretFrame(transform, origin.x, origin.y, origin.z);
        }

        /**
         * Puts the turn of the turret by {@code turretYaw} degrees into {@code rotation} and {@code translation}: a
         * point of the turret at rest is then drawn at {@code rotation * point + translation}.
         */
        void turn(float turretYaw, Quaternionf rotation, Vector3f translation)
        {
            Matrix4f turned = new Matrix4f(model).translate(originX, originY, originZ).rotateY(-turretYaw * Mth.DEG_TO_RAD).translate(-originX, -originY, -originZ).mul(inverse);
            turned.getNormalizedRotation(rotation);
            turned.getTranslation(translation);
        }
    }

    /**
     * Where a distant shape is drawn this frame.
     *
     * @param offset
     *            the shape's origin minus the camera position
     * @param rotation
     *            the model's rotation about its origin, built as {@link #renderOrPrepare} builds it
     * @param turretYaw
     *            the yaw in degrees the model turns its turret by, as the driveable renderer turns it
     * @param pull
     *            blocks by which its billboards are pulled towards the camera
     * @param tint
     *            how much of its colour the picture keeps, between none and all
     */
    public record DistantPose(Vec3 offset, Quaternionf rotation, float turretYaw, float pull, float tint)
    {}

    /**
     * The atlas of one model and skin that a distant shape is drawn from. A clear or an eviction may release it at
     * any time, after which it draws nothing until requested again. Render thread.
     */
    public static final class DistantAtlas
    {
        private final Entry entry;

        private DistantAtlas(Entry entry)
        {
            this.entry = entry;
        }
    }

    /**
     * A camera-facing billboard of a distant shape relative to the camera, filled by {@link #fillDistantBillboards}.
     * Its corners are {@code center} plus or minus {@code right} and {@code up}; the lower left one shows
     * {@code u0, v1} and the upper right one {@code u1, v0}. The vectors belong to the billboard and change with it.
     */
    @Getter
    public static final class DistantBillboard
    {
        /** Most billboards a distant shape is drawn as: a hull and its turret. */
        public static final int MAX_LAYERS = 2;

        private final Vector3f center = new Vector3f();
        private final Vector3f right = new Vector3f();
        private final Vector3f up = new Vector3f();
        /** The model's rotation, which turns the normals of {@link #normalTexture} into the world. */
        private final Quaternionf rotation = new Quaternionf();
        /** OpenGL name of the atlas page. */
        private int texture;
        /** OpenGL name of the page that holds which way the texels of the atlas page face, or 0 when this view has none. */
        private int normalTexture;
        private float atlasWidth;
        private float atlasHeight;
        private float u0;
        private float u1;
        private float v0;
        private float v1;
    }

    private record ModelBounds(float centerX, float centerY, float centerZ, float radius, float halfExtent, boolean valid)
    {
        private static final ModelBounds INVALID = new ModelBounds(0F, 0F, 0F, 0F, 0F, false);
    }

    private static final class SurfaceConsumer extends SurfaceCollector
    {
        private float[] values = new float[4096];
        private int size;

        @Override
        public void surfaceVertex(float x, float y, float z, float u, float v)
        {
            if (size + 5 > values.length)
                values = Arrays.copyOf(values, values.length * 2);
            values[size++] = x;
            values[size++] = y;
            values[size++] = z;
            values[size++] = u;
            values[size++] = v;
        }

        private float[] toArray()
        {
            return Arrays.copyOf(values, size);
        }
    }

    private static final class NormalConsumer extends SurfaceCollector
    {
        private float[] values = new float[4096];
        private int size;

        @Override
        public void surfaceVertex(float x, float y, float z, float u, float v)
        {
            // Only the normals are collected
        }

        @Override
        public void surfaceNormal(float x, float y, float z)
        {
            if (size + 3 > values.length)
                values = Arrays.copyOf(values, values.length * 2);
            values[size++] = x;
            values[size++] = y;
            values[size++] = z;
        }
    }

    private static final class BoundsConsumer extends PositionCollector
    {
        private float minX = Float.POSITIVE_INFINITY;
        private float minY = Float.POSITIVE_INFINITY;
        private float minZ = Float.POSITIVE_INFINITY;
        private float maxX = Float.NEGATIVE_INFINITY;
        private float maxY = Float.NEGATIVE_INFINITY;
        private float maxZ = Float.NEGATIVE_INFINITY;

        @Override
        public void vertexPosition(float x, float y, float z)
        {
            minX = Math.min(minX, x);
            minY = Math.min(minY, y);
            minZ = Math.min(minZ, z);
            maxX = Math.max(maxX, x);
            maxY = Math.max(maxY, y);
            maxZ = Math.max(maxZ, z);
        }

        private ModelBounds toBounds()
        {
            if (!Float.isFinite(minX) || !Float.isFinite(minY) || !Float.isFinite(minZ) || !Float.isFinite(maxX) || !Float.isFinite(maxY) || !Float.isFinite(maxZ))
                return ModelBounds.INVALID;
            float centerX = (minX + maxX) * 0.5F;
            float centerY = (minY + maxY) * 0.5F;
            float centerZ = (minZ + maxZ) * 0.5F;
            float extentX = (maxX - minX) * 0.5F;
            float extentY = (maxY - minY) * 0.5F;
            float extentZ = (maxZ - minZ) * 0.5F;
            float radius = Mth.sqrt(extentX * extentX + extentY * extentY + extentZ * extentZ);
            if (!Float.isFinite(radius) || radius <= 0.001F)
                return ModelBounds.INVALID;
            return new ModelBounds(centerX, centerY, centerZ, radius, radius * CAPTURE_MARGIN, true);
        }
    }
}
