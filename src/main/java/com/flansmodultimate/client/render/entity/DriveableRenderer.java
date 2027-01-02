package com.flansmodultimate.client.render.entity;

import com.flansmodultimate.client.model.legacy.LegacyMeshRenderer;
import com.flansmod.client.model.*;
import com.flansmod.client.tmt.ModelRendererTurbo;
import com.flansmod.common.vector.Vector3f;
import com.flansmodultimate.FlansModTextures;
import com.flansmodultimate.client.ModClient;
import com.flansmodultimate.client.damage.DetachedPieces;
import com.flansmodultimate.client.debug.DebugHelper;
import com.flansmodultimate.client.model.ModelCache;
import com.flansmodultimate.client.model.ModelPreloader;
import com.flansmodultimate.client.render.EnumRenderPass;
import com.flansmodultimate.client.render.LegacyTransformApplier;
import com.flansmodultimate.client.render.gpu.GpuModelCache;
import com.flansmodultimate.client.render.gpu.RenderDiagnostics;
import com.flansmodultimate.client.render.item.GunItemRenderer;
import com.flansmodultimate.client.render.thermal.VehicleThermalRenderer;
import com.flansmodultimate.common.driveables.*;
import com.flansmodultimate.common.driveables.damage.DamageVisualCurves;
import com.flansmodultimate.common.driveables.visual.MechaVisual;
import com.flansmodultimate.common.driveables.weapons.DerivedMuzzle;
import com.flansmodultimate.common.driveables.weapons.ShootPoint;
import com.flansmodultimate.common.entity.*;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.item.MechaAddonItem;
import com.flansmodultimate.common.paintjob.Paintjob;
import com.flansmodultimate.common.types.*;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.hooks.ClientHooks;
import com.flansmodultimate.platform.render.ShaderPlatform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import org.jetbrains.annotations.NotNull;
import org.joml.Matrix4f;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** Shared renderer for plane, vehicle and mecha root entities. */
public class DriveableRenderer<T extends Driveable> extends FlanEntityRenderer<T>
{
    /** How far a walker leans with each step, in degrees, and how far it rises, in blocks. */
    private static final float WALKING_SWAY = 0.6F;
    private static final float WALKING_BOB = 0.02F;
    /** Marker colours for the authored shoot points of each weapon bank, as red, green, blue. */
    private static final float[] PRIMARY_MARKER = {0F, 1F, 1F};
    private static final float[] SECONDARY_MARKER = {1F, 0.5F, 0F};
    private static final float[] GUN_ORIGIN_MARKER = {0F, 1F, 0.25F};
    /** A point the shoot-point debug command has moved, so it reads apart from an authored one. */
    private static final float[] OVERRIDDEN_MARKER = {1F, 1F, 0F};
    /** A muzzle measured off the model rather than read from the type file. */
    private static final float[] MEASURED_MARKER = {1F, 1F, 1F};
    /** Parts of a miniature smaller than this many pixels are left out. */
    private static final float MINIATURE_PART_PIXELS = 1.5F;

    /** Weak keys avoid retaining entities after a world unload. Render-thread only. */
    private final Map<Driveable, DriveableAnimationHistory> animationStates = new WeakHashMap<>();
    /** Limits diagnostic markers to once per game tick, rather than once per frame. */
    private final Map<Driveable, Integer> diagnosticMarkerTicks = new WeakHashMap<>();

    /** Nesting depth of {@link #renderPreview(Runnable)}. Render thread only. */
    private static int previewDepth;
    /** Pixels per unit of the pose while {@link #renderMiniature} draws, else 0. Render thread only. */
    private static float miniaturePixels;
    /**
     * The camera projection's scale in the last ordinary world pass. A shader pack's shadow pass
     * replaces the projection with the shadow map's, which says nothing about on-screen size.
     */
    private static float viewProjectionPixels;

    /**
     * Renderers that cull entities by visible chunk section, such as Embeddium, reject everything outside
     * the loaded chunks. A driveable drawn out there falls back to the plain distance and frustum test.
     */
    @Override
    public boolean shouldRender(@NotNull T driveable, @NotNull Frustum frustum, double cameraX, double cameraY, double cameraZ)
    {
        if (super.shouldRender(driveable, frustum, cameraX, cameraY, cameraZ))
            return true;
        // The chunk of a large hull's centre can also be loaded but hidden while the rest of the hull is in view
        return EntityDistancePolicy.rendersBeyondChunks(driveable) && (driveable.hasLargeHull() || !driveable.level().hasChunkAt(driveable.blockPosition())) && driveable.shouldRender(cameraX, cameraY, cameraZ)
            && frustum.isVisible(driveable.getBoundingBoxForCulling().inflate(0.5D));
    }

    /**
     * Draws a driveable through the entity dispatcher for a menu preview.
     *
     * <p>
     * Both level of detail stages measure the entity in world space against
     * the game camera. A GUI supplies neither, so they are switched off for the
     * duration of the call instead of silently culling the whole model.
     * </p>
     */
    public static void renderPreview(Runnable render)
    {
        ++previewDepth;
        try
        {
            render.run();
        }
        finally
        {
            --previewDepth;
        }
    }

    /**
     * Like {@link #renderPreview(Runnable)}, for a model of a few dozen pixels that is drawn every frame: parts too small to
     * be seen at that size are left out, and tracks are drawn without the details of their links.
     *
     * @param pixelsPerUnit
     *            screen pixels one unit of the pose outside the model takes, which in a GUI is the GUI scale
     */
    public static void renderMiniature(float pixelsPerUnit, Runnable render)
    {
        miniaturePixels = pixelsPerUnit;
        try
        {
            renderPreview(render);
        }
        finally
        {
            miniaturePixels = 0F;
        }
    }

    public static boolean isRenderingPreview()
    {
        return previewDepth > 0;
    }

    public DriveableRenderer(EntityRendererProvider.Context context)
    {
        super(context);
        shadowRadius = 1F;
    }

    @Override
    public void render(@NotNull T driveable, float entityYaw, float partialTick, @NotNull PoseStack poseStack, @NotNull MultiBufferSource buffer, int packedLight)
    {
        long started = RenderDiagnostics.startTimer();
        // The game's round shadow is at most a few blocks wide, a spot below the middle of a warship.
        shadowRadius = driveable.hasLargeHull() ? 0F : 1F;
        try
        {
            if (driveable.hasLargeHull() && !isRenderingPreview() && !VehicleThermalRenderer.isRenderingMask() && !ShaderPlatform.isRenderingShadowPass())
                LargeHullView.renderInHaze(buffer, () -> renderDriveable(driveable, partialTick, poseStack, buffer, packedLight));
            else
                renderDriveable(driveable, partialTick, poseStack, buffer, packedLight);
        }
        finally
        {
            RenderDiagnostics.countDriveableTime(started);
        }
    }

    private static boolean isWhole(Driveable driveable, Set<EnumDriveablePart> parts, boolean charred)
    {
        for (EnumDriveablePart part : parts)
        {
            if (!driveable.isPartDrawn(part) || !charred && driveable.getPartTint(part) < 0.999F)
                return false;
        }
        return true;
    }

    // The projection scale of the world pass is shared by every driveable renderer.
    @SuppressWarnings("java:S2696")
    private void renderDriveable(T driveable, float partialTick, PoseStack poseStack, MultiBufferSource buffer, int packedLight)
    {
        DriveableType type = driveable.getConfigType();
        // A first sighting is drawn once its model is ready rather than stalling the frame; a menu preview waits for it.
        if (type == null || !isRenderingPreview() && ModelPreloader.isLoadPending(type) || !(ModelCache.getOrLoadDriveableModel(type, driveable.getMountedAttachments().types()) instanceof ModelDriveable model))
            return;
        // The pose the entity was handed over with, so the drawn model can be placed relative to the entity.
        Matrix4f entryPose = new Matrix4f(poseStack.last().pose());

        float yaw = Mth.rotLerp(partialTick, driveable.getPrevYaw(), driveable.getYaw());
        float pitch = Mth.rotLerp(partialTick, driveable.getPrevPitch(), driveable.getPitch());
        float roll = Mth.rotLerp(partialTick, driveable.getPrevRoll(), driveable.getRoll());

        DriveableAnimationHistory history = animationStates.computeIfAbsent(driveable, ignored -> new DriveableAnimationHistory());
        history.advance(driveable, type);
        history.updateModelAimPivots(driveable, type, model);
        boolean thermalMask = VehicleThermalRenderer.isRenderingMask();
        boolean shadowPass = ShaderPlatform.isRenderingShadowPass();
        if (!thermalMask && !shadowPass)
            renderDiagnosticMarkers(driveable, type);
        ResourceLocation texture = getTextureLocation(driveable);
        boolean translucent = ModClientConfig.get().useTranslucentRendering(type);
        boolean cull = ModClientConfig.get().useCullingRendering(type);
        float red = getRed(type);
        float green = getGreen(type);
        float blue = getBlue(type);
        float scale = type.getModelScale();
        // A shader pack's shadow pass replaces the projection with the shadow map's.
        float projectionPixels = viewProjectionPixels;
        if (!shadowPass)
        {
            projectionPixels = Math.abs(RenderSystem.getProjectionMatrix().m11()) * Minecraft.getInstance().getWindow().getHeight() * 0.5F;
            if (!isRenderingPreview())
                viewProjectionPixels = projectionPixels;
        }
        Vec3 cameraOffset = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(driveable.getPosition(partialTick));
        double cameraDistance = cameraOffset.length();

        float entityYawRotation = modelYaw(driveable, yaw);
        boolean locallyControlled = Minecraft.getInstance().player != null && Minecraft.getInstance().player.getVehicle() == driveable;
        // A burnt-out wreck has charred to one colour all over, which the billboard carries as a per-draw tint, so
        // the atlas of the clean model still describes it. Until it has, its parts are charring at their own rates.
        boolean charredWreck = driveable.isWreck() && driveable.getWreckAge() >= DamageVisualCurves.CHAR_TICKS;
        float impostorTint = charredWreck ? DamageVisualCurves.WRECK_TINT : 1F;
        // An impostor shows the clean, whole model, so anything shot off or scorched needs the real geometry.
        boolean intact = (!driveable.isWreck() || charredWreck) && isWhole(driveable, type.getHealth().keySet(), charredWreck)
            && isWhole(driveable, driveable.getMountedAttachments().boxes().keySet(), charredWreck);
        // Distance based level of detail measures the entity against the world
        // camera through a perspective projection. A menu draws the same entity
        // under the GUI's orthographic matrix at a pose only tens of pixels from
        // the origin, which those measurements read as vanishingly small.
        // A heat silhouette must use geometry: an impostor's transparent texels
        // cannot be recovered after the mask substitutes its white texture.
        boolean preview = isRenderingPreview() || thermalMask;
        DriveableImpostorCache.Result lodResult = DriveableImpostorCache.Result.notRendered();
        if (!preview && !locallyControlled)
        {
            // A shader pack's shadow pass must not replace the main pass's decision. A camera-facing
            // billboard would also cast an edge-on shadow, so a driveable drawn as an impostor casts none.
            if (shadowPass && history.usingImpostor)
            {
                RenderDiagnostics.countShadowDriveable(true);
                return;
            }
            poseStack.pushPose();
            poseStack.translate(0D, -wreckSettleOffset(driveable, partialTick), 0D);
            lodResult = DriveableImpostorCache.renderOrPrepare(model, type, texture, translucent, cull, red, green, blue, poseStack, buffer, packedLight, projectionPixels, cameraDistance,
                cameraOffset, entityYawRotation, pitch, roll, DriveableAnimationHistory.turretYaw(driveable, partialTick), !shadowPass && !(driveable instanceof Mecha) && intact,
                history.usingImpostor, impostorTint);
            poseStack.popPose();
            if (!shadowPass)
                history.usingImpostor = lodResult.usingImpostor();
            if (lodResult.rendered())
            {
                DriveableMuzzleFlashes.render(driveable, poseStack, buffer);
                return;
            }
        }
        if (shadowPass)
            RenderDiagnostics.countShadowDriveable(false);

        // Only exact geometry needs the interpolated wheel/track/turret state.
        // Tick history above still advances while an impostor is displayed.
        ModelDriveable.RenderState state = history.state(driveable, partialTick, yaw, pitch, roll);

        poseStack.pushPose();
        // A wreck settles onto what is left of its springs, and is taken down into the ground at the end of its life
        // rather than blinking out of the world. Its toppling, listing and lying along the ground are in its attitude.
        poseStack.translate(0D, -wreckSettleOffset(driveable, partialTick), 0D);
        poseStack.mulPose(Axis.YP.rotationDegrees(entityYawRotation));
        poseStack.mulPose(Axis.ZP.rotationDegrees(pitch));
        poseStack.mulPose(Axis.XP.rotationDegrees(roll));
        applyHullRecoil(driveable, poseStack, partialTick);
        if (type instanceof VehicleType vehicleType && vehicleType.isWalker())
            applyWalkingSway(driveable, state, poseStack);
        if (driveable instanceof Plane plane)
            WingStoreRenderer.render(plane, poseStack, buffer, packedLight);
        AttachmentStoreRenderer.render(driveable, type, poseStack, buffer, packedLight);
        LegacyTransformApplier.applyModelTransform(model, type, poseStack);

        // Legacy driveable renderers applied ModelScale to the complete model
        // hierarchy. Keep pivots, attachment points and procedural track paths
        // under the same transform instead of scaling every mesh independently.
        poseStack.pushPose();
        poseStack.scale(scale, scale, scale);
        if (!preview && !shadowPass)
            DetachedPieces.capture(driveable, model, state, driveable, texture, translucent, cull, red, green, blue, entryPose, poseStack.last().pose(), driveable.getPosition(partialTick));
        float minimumPartPixels = preview ? 0F : (float) ModClientConfig.get().minimumDriveablePartPixelSize;
        if (!preview && !locallyControlled && ModClientConfig.get().enableDriveableLod)
        {
            float distanceScale = DriveableLodPolicy.distanceScale(lodResult.modelRadius(), type instanceof VehicleType && !type.isFloatOnWater(),
                (float) ModClientConfig.get().groundVehicleLodDistanceFactor);
            minimumPartPixels = DriveableLodPolicy.partThreshold(minimumPartPixels, (float) ModClientConfig.get().maximumDriveableLodPartPixelSize,
                (float) ModClientConfig.get().driveableLodDetailMultiplier, cameraDistance, distanceScale);
        }
        int trackLinkGroup = 0;
        if (!preview && !locallyControlled && ModClientConfig.get().enableDriveableLod && model instanceof ModelVehicle vehicleModel)
        {
            if (!shadowPass)
                trackLinkGroup = vehicleModel.selectTrackLinkGroup(type, projectionPixels, modelOriginDistance(poseStack), modelScaleBound(poseStack),
                    (float) ModClientConfig.get().driveableTrackLinkLodPixelSize, (float) ModClientConfig.get().driveableTrackLinkGroupingPixelSize, history.trackLinkGroup);
            // The shadow view is measured from the sun, so reuse the main pass's choice without touching
            // its hysteresis. A shadow shows only each link's outline, which its envelope keeps.
            else if (ModClientConfig.get().driveableTrackLinkLodPixelSize > 0D && vehicleModel.hasTrackLinkEnvelopes(type))
                trackLinkGroup = Math.max(1, history.trackLinkGroup);
            else
                trackLinkGroup = history.trackLinkGroup;
        }
        else if (miniaturePixels > 0F && model instanceof ModelVehicle vehicleModel && vehicleModel.hasTrackLinkEnvelopes(type))
            trackLinkGroup = 1;
        // A preview must not disturb the hysteresis of the world view.
        if (!shadowPass && !preview)
            history.trackLinkGroup = trackLinkGroup;
        int previousTrackGroup = TrackLinkLod.activeGroup();
        TrackLinkLod.setGroup(trackLinkGroup);
        boolean useScreenSpaceCulling = minimumPartPixels > 0F && projectionPixels > 0F;
        if (useScreenSpaceCulling && shadowPass)
        {
            // Depths in the shadow view are measured from the sun. Size every part as the camera sees
            // the model's nearest point instead, so the shadow drops no part the view keeps.
            float radius = lodResult.modelRadius();
            double nearest = Math.max(0.5D, Float.isFinite(radius) ? cameraDistance - radius : cameraDistance);
            ModelRendererTurbo.beginFixedScaleCulling(minimumPartPixels, (float) (projectionPixels / nearest));
        }
        else if (useScreenSpaceCulling)
            ModelRendererTurbo.beginScreenSpaceCulling(minimumPartPixels, projectionPixels);
        else if (miniaturePixels > 0F)
            ModelRendererTurbo.beginFixedScaleCulling(MINIATURE_PART_PIXELS, miniaturePixels);
        try
        {
            var renderPasses = ModelCache.getRenderPasses(model);
            for (EnumRenderPass renderPass : renderPasses)
            {
                var consumer = GpuModelCache.begin(buffer, renderPass, texture, translucent, cull, !preview);
                try
                {
                    model.render(driveable, state, poseStack, consumer, packedLight, OverlayTexture.NO_OVERLAY, red, green, blue, 1F, 1F, renderPass);
                }
                finally
                {
                    GpuModelCache.end(consumer);
                }
            }
            LegacyMeshRenderer.renderMeshes(model, driveable, state, buffer, poseStack, packedLight, OverlayTexture.NO_OVERLAY, new float[] {red, green, blue});
            HandheldSeatGunRenderer.render(type, model, driveable, state, poseStack, buffer, packedLight, OverlayTexture.NO_OVERLAY);
            poseStack.popPose();
            if (driveable instanceof Mecha mecha && model instanceof ModelMecha mechaModel && type instanceof MechaType mechaType)
                renderMechaAddons(mecha, mechaType, mechaModel, state, history, poseStack, buffer, packedLight);
        }
        finally
        {
            TrackLinkLod.setGroup(previousTrackGroup);
            if (useScreenSpaceCulling || miniaturePixels > 0F)
                ModelRendererTurbo.endScreenSpaceCulling();
        }
        poseStack.popPose();
        if (!thermalMask && !preview)
            DriveableMuzzleFlashes.render(driveable, poseStack, buffer);
    }

    /**
     * Labjac {@code primaryRecoilStrength}: after a main gun shot the hull dips and tips back, away from the way the turret
     * points, and settles over a few seconds, as the fork drew it.
     */
    private static void applyHullRecoil(Driveable driveable, PoseStack poseStack, float partialTick)
    {
        float rock = driveable.getHullRecoilDegrees(partialTick);
        if (rock <= 0F)
            return;
        float turret = DriveableAnimationHistory.turretYaw(driveable, partialTick) * Mth.DEG_TO_RAD;
        poseStack.translate(0D, -0.03D * rock, 0D);
        poseStack.mulPose(Axis.of(new org.joml.Vector3f(-Mth.sin(turret), 0F, Mth.cos(turret))).rotationDegrees(rock));
    }

    /** Leans a walker over the leg it stands on, and lets it rise and sink with each step. */
    private static void applyWalkingSway(Driveable driveable, ModelDriveable.RenderState state, PoseStack poseStack)
    {
        float share = Mth.clamp((float) Math.hypot(driveable.getX() - driveable.xo, driveable.getZ() - driveable.zo) * 12F, 0F, 1F);
        if (share <= 0F)
            return;
        // The right foot lands at the start of its loop and carries the walker a quarter of a loop later
        float loop = state.rightTrackProgress() * Mth.TWO_PI;
        poseStack.translate(0D, -WALKING_BOB * share * Mth.cos(2F * loop), 0D);
        poseStack.mulPose(Axis.XP.rotationDegrees(-WALKING_SWAY * share * Mth.sin(loop)));
    }

    /**
     * How far down a wreck is drawn: settled onto what is left of its springs as it cools, and sinking away into the
     * ground over its last seconds, so a burnt-out hull is buried rather than blinking out of the world.
     */
    private static float wreckSettleOffset(Driveable driveable, float partialTick)
    {
        int age = driveable.getWreckAge();
        if (age < 0)
            return 0F;
        float aged = age + partialTick;
        float share = DamageVisualCurves.wreckSag(aged) + DamageVisualCurves.wreckSink(aged, driveable.getWreckLifetimeTicks());
        return share * driveable.getBbHeight();
    }

    private static double modelOriginDistance(PoseStack pose)
    {
        return com.flansmodultimate.client.render.preview.WorldModelPose.originDistance(pose);
    }

    /** Includes constructor-time legacy scaling. Gershgorin bounds the largest singular value even with shear. */
    static float modelScaleBound(PoseStack pose)
    {
        return com.flansmodultimate.client.render.preview.WorldModelPose.scaleBound(pose);
    }

    @Override
    @NotNull
    public ResourceLocation getTextureLocation(@NotNull T driveable)
    {
        DriveableType type = driveable.getConfigType();
        if (type == null)
            return FlansModTextures.FALLBACK_TEXTURE;
        return skin(type, driveable.getPaintjobId());
    }

    /** The texture a driveable of this type is drawn with in the given paintjob. */
    public static ResourceLocation skin(DriveableType type, int paintjobId)
    {
        Paintjob paintjob = type.getPaintjob(paintjobId);
        return paintjob != null && paintjob.getTexture() != null ? paintjob.getTexture() : Optional.ofNullable(type.getTexture()).orElse(FlansModTextures.FALLBACK_TEXTURE);
    }

    /** The yaw in degrees by which the model of a driveable facing {@code yaw} is turned about its origin. */
    public static float modelYaw(Driveable driveable, float yaw)
    {
        return driveable instanceof Plane || driveable instanceof Vehicle || driveable instanceof Mecha ? 180F - yaw : -yaw;
    }

    private static void renderShootPointMarkers(Driveable driveable, DriveableType type, boolean secondary, float[] authoredColour)
    {
        for (var point : type.shootPoints(secondary))
        {
            float[] colour = point.isDebugOverride() ? OVERRIDDEN_MARKER : authoredColour;
            Vec3 direction = driveable.getDebugShootDirection(point, secondary).scale(2D);
            // A twin or quad mount fires from each of its barrels in turn, so each gets a marker.
            for (int barrel = 0; barrel < point.getBarrelCount(); barrel++)
            {
                Vec3 muzzle = driveable.getDebugShootOrigin(point, barrel);
                DebugHelper.spawnDebugDot(muzzle, 2, colour[0], colour[1], colour[2]);
                DebugHelper.spawnDebugVector(muzzle, direction, 2, colour[0], colour[1], colour[2]);
            }
        }
    }

    /**
     * Draws where the loaded model puts each muzzle, next to where the type file
     * does. The gap between the two markers is the correction a definition needs,
     * and seeing it on the vehicle is quicker to judge than reading the delta out
     * of {@code /flansdebug shootpoint list}.
     */
    private static void renderMeasuredMuzzles(Driveable driveable, DriveableType type)
    {
        // Every tube of the main armament gets its own marker, so a quad mount shows four.
        var authored = type.shootPoints(false);
        EnumDriveablePart part = authored.isEmpty() ? EnumDriveablePart.TURRET : authored.get(0).getRootPos().getPart();
        for (DerivedMuzzle barrel : ClientHooks.RENDER.derivePrimaryBarrels(type))
        {
            // Follow whichever part the authored point is mounted on, so the
            // measured marker tracks the turret exactly as the real one does.
            Vec3 position = driveable.getDebugShootOrigin(new ShootPoint(new DriveablePosition(toBlocks(barrel), part), new Vector3f()));
            DebugHelper.spawnDebugDot(position, 2, MEASURED_MARKER[0], MEASURED_MARKER[1], MEASURED_MARKER[2]);
        }

        for (DerivedMuzzle muzzle : ClientHooks.RENDER.deriveMuzzles(type))
        {
            if (muzzle.isBarrel())
                continue;
            for (Vector3f barrel : aimedSeatMuzzles(driveable, type, muzzle, toBlocks(muzzle)))
            {
                Vec3 position = driveable.getGunOriginWorldPosition(barrel);
                DebugHelper.spawnDebugDot(position, 2, MEASURED_MARKER[0], MEASURED_MARKER[1], MEASURED_MARKER[2]);
            }
        }
    }

    private static Vector3f toBlocks(DerivedMuzzle muzzle)
    {
        return new Vector3f(muzzle.position().x / 16F, muzzle.position().y / 16F, muzzle.position().z / 16F);
    }

    /**
     * The derived seat muzzle is measured at rest, which is what a GunOrigin
     * suggestion needs. The markers instead follow the gun as it is drawn, so
     * this re-measures each of its barrels at the seat's live aim, in the same
     * GunOrigin terms.
     */
    private static List<Vector3f> aimedSeatMuzzles(Driveable driveable, DriveableType type, DerivedMuzzle muzzle, Vector3f restBlocks)
    {
        SeatInfo seat = type.getSeat(muzzle.seatIndex());
        if (seat == null || !(ModelCache.getLoadedTypeModel(type) instanceof ModelDriveable model))
            return List.of(restBlocks);
        List<Vec3> aimed = model.getAimedRegisteredGunMuzzles(driveable, seat, 1F);
        if (aimed.isEmpty())
            return List.of(restBlocks);
        return aimed.stream().map(barrel ->
        {
            Vector3f position = LegacyDriveableCoordinates.modelPixelsToTypeFile(barrel.scale(Math.max(1.0E-4D, type.getModelScale())), type instanceof PlaneType);
            return new Vector3f(position.x / 16F, position.y / 16F - (float) Driveable.PASSENGER_GUN_MOUNTED_OFFSET, position.z / 16F);
        }).toList();
    }

    private void renderDiagnosticMarkers(Driveable driveable, DriveableType type)
    {
        if (!ModClient.isDebug())
            return;

        Integer renderedTick = diagnosticMarkerTicks.get(driveable);
        if (renderedTick != null && renderedTick == driveable.tickCount)
            return;
        diagnosticMarkerTicks.put(driveable, driveable.tickCount);

        renderShootPointMarkers(driveable, type, false, PRIMARY_MARKER);
        renderShootPointMarkers(driveable, type, true, SECONDARY_MARKER);
        renderMeasuredMuzzles(driveable, type);

        for (int seat = 0; seat <= type.getNumPassengers(); seat++)
        {
            var seatInfo = type.getSeat(seat);
            if (seatInfo == null)
                continue;
            Vec3 seatPosition = driveable.getSeatWorldPosition(seat);
            if (seat == 0)
            {
                DebugHelper.spawnDebugDot(seatPosition, 2, 0F, 0.45F, 1F);
                DebugHelper.spawnDebugVector(seatPosition, new Vec3(0D, 2D, 0D), 2, 0F, 0.45F, 1F);
            }
            else
            {
                DebugHelper.spawnDebugDot(seatPosition, 2, 1F, 0F, 1F);
                DebugHelper.spawnDebugVector(seatPosition, new Vec3(0D, 2D, 0D), 2, 1F, 0F, 1F);
            }
            if (seat > 0 && seatInfo.getGunType() != null)
            {
                Vec3 direction = driveable.getPassengerShootDirection(seat);
                float[] colour = type.isGunOriginOverridden(seat) ? OVERRIDDEN_MARKER : GUN_ORIGIN_MARKER;
                for (int barrel = 0; barrel < seatInfo.getGunBarrelCount() && direction != null; barrel++)
                {
                    Vec3 muzzle = driveable.getPassengerShootOrigin(seat, barrel);
                    if (muzzle == null)
                        continue;
                    DebugHelper.spawnDebugDot(muzzle, 2, colour[0], colour[1], colour[2]);
                    DebugHelper.spawnDebugVector(muzzle, direction.scale(2D), 2, colour[0], colour[1], colour[2]);
                }
            }
        }
    }

    public static void renderMechaAddons(MechaVisual driveable, MechaType mechaType, ModelMecha mechaModel, ModelDriveable.RenderState state, DriveableAnimationHistory history, PoseStack poseStack,
        MultiBufferSource buffer, int packedLight)
    {
        DriveableData data = driveable.getDriveableData();
        if (data != null && driveable.isPartDrawn(EnumDriveablePart.HIPS))
        {
            poseStack.pushPose();
            poseStack.scale(mechaType.getModelScale(), mechaType.getModelScale(), mechaType.getModelScale());
            translateModelVector(poseStack, mechaModel.hipsAttachmentPoint);
            poseStack.scale(mechaType.getHeldItemScale(), mechaType.getHeldItemScale(), mechaType.getHeldItemScale());
            renderMechaAddon(data.getMechaAddon(EnumMechaSlotType.HIPS), 0F, poseStack, buffer, packedLight);
            poseStack.popPose();
        }

        float armPitch = Mth.clamp(state.turretPitch(), -mechaType.getUpperArmLimit(), mechaType.getLowerArmLimit());
        renderHandAddon(driveable.getMechaTool(true), true, driveable.isPartDrawn(EnumDriveablePart.LEFT_ARM), mechaType, armPitch,
            DriveableInput.isDown(state.inputMask(), DriveableInput.PRIMARY_FIRE), state.animationTime(), history.leftGunAnimations, poseStack, buffer, packedLight);
        renderHandAddon(driveable.getMechaTool(false), false, driveable.isPartDrawn(EnumDriveablePart.RIGHT_ARM), mechaType, armPitch,
            DriveableInput.isDown(state.inputMask(), DriveableInput.SECONDARY_FIRE), state.animationTime(), history.rightGunAnimations, poseStack, buffer, packedLight);
    }

    private static void renderHandAddon(ItemStack stack, boolean leftHand, boolean armIntact, MechaType mechaType, float armPitch, boolean active, float animationTime, GunAnimations gunAnimations,
        PoseStack poseStack, MultiBufferSource buffer, int packedLight)
    {
        if (!armIntact || stack.isEmpty())
            return;

        com.flansmod.common.vector.Vector3f armOrigin = leftHand ? mechaType.getLeftArmOrigin() : mechaType.getRightArmOrigin();
        com.flansmod.common.vector.Vector3f handModifier = leftHand ? mechaType.getLeftHandModifier() : mechaType.getRightHandModifier();

        poseStack.pushPose();
        translateModelVector(poseStack, armOrigin);
        poseStack.mulPose(Axis.ZP.rotationDegrees(90F - armPitch));
        // The arm has already been rotated around Z, so model-space X/Y map to pose-space Y/X here.
        double translatedX = handModifier.y;
        double translatedY = -mechaType.getArmLength() - handModifier.x;
        poseStack.translate(translatedX, translatedY, handModifier.z);
        poseStack.scale(mechaType.getModelScale() * mechaType.getHeldItemScale(), mechaType.getModelScale() * mechaType.getHeldItemScale(), mechaType.getModelScale() * mechaType.getHeldItemScale());
        poseStack.mulPose(Axis.ZP.rotationDegrees(-90F));
        if (stack.getItem() instanceof GunItem gunItem && ModelCache.getOrLoadTypeModel(gunItem.getConfigType()) instanceof ModelGun gunModel)
            GunItemRenderer.renderEmbedded(gunModel, stack, gunAnimations, poseStack, buffer, packedLight, OverlayTexture.NO_OVERLAY);
        else
            renderMechaAddon(stack, active ? animationTime * 25F : 0F, poseStack, buffer, packedLight);
        poseStack.popPose();
    }

    private static void renderMechaAddon(ItemStack stack, float spinDegrees, PoseStack poseStack, MultiBufferSource buffer, int packedLight)
    {
        if (!(stack.getItem() instanceof MechaAddonItem addon))
            return;
        MechaItemType type = addon.getConfigType();
        if (!(ModelCache.getOrLoadTypeModel(type) instanceof ModelMechaTool model))
            return;

        ResourceLocation texture = type.getTexture();
        int color = type.getColour();
        float red = (color >> 16 & 255) / 255F;
        float green = (color >> 8 & 255) / 255F;
        float blue = (color & 255) / 255F;
        boolean translucent = ModClientConfig.get().useTranslucentRendering(type);
        boolean cull = ModClientConfig.get().useCullingRendering(type);

        poseStack.pushPose();
        LegacyTransformApplier.applyModelTransform(model, type, poseStack);
        for (EnumRenderPass renderPass : ModelCache.getRenderPasses(model))
        {
            model.renderAll(poseStack, buffer.getBuffer(renderPass.getRenderType(texture, translucent, cull)), packedLight, OverlayTexture.NO_OVERLAY, red, green, blue, 1F, type.getModelScale(),
                spinDegrees, renderPass);
        }
        poseStack.popPose();
    }

    /** Mecha arm origins and hip attachment points are authored in the frame of the flipped meshes, so they take no lateral mirror. */
    private static void translateModelVector(PoseStack poseStack, com.flansmod.common.vector.Vector3f vector)
    {
        if (vector != null)
            poseStack.translate(vector.x, vector.y, vector.z);
    }
}
