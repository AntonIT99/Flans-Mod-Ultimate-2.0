package com.flansmodultimate.client.distant;

import com.flansmod.client.model.ModelDriveable;
import com.flansmodultimate.api.driveables.MountAim;
import com.flansmodultimate.api.parts.PartBodyPose;
import com.flansmodultimate.client.model.ModelCache;
import com.flansmodultimate.client.model.ModelPreloader;
import com.flansmodultimate.client.render.entity.DriveableAnimationHistory;
import com.flansmodultimate.client.render.entity.DriveableImpostorCache;
import com.flansmodultimate.client.render.entity.DriveableRenderer;
import com.flansmodultimate.client.render.texture.PackTextures;
import com.flansmodultimate.client.render.thermal.ThermalVision;
import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.driveables.damage.DamageVisualCurves;
import com.flansmodultimate.common.driveables.parts.PartBodies;
import com.flansmodultimate.common.driveables.parts.PartBody;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.EntityDistancePolicy;
import com.flansmodultimate.common.entity.Plane;
import com.flansmodultimate.common.entity.Vehicle;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.PlaneType;
import com.flansmodultimate.common.types.VehicleType;
import com.flansmodultimate.network.client.driveable.PacketDistantContacts;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import java.util.function.Consumer;

/**
 * Driveables shown as simplified shapes because they are too far away to be drawn as entities: those the
 * client tracks but no longer draws, and those only the server reports, beyond the tracking range. An entity
 * that wears the part boxes of a driveable type, as an NPC drawn as one does, is shown the same way. Each is
 * drawn by the far-terrain renderer beyond the vanilla chunks and by {@link DistantBoxRenderer} within them.
 * Without a far-terrain renderer, {@link DistantBoxRenderer} also draws the aircraft in flight beyond the vanilla
 * chunks, which have the sky behind them rather than terrain nobody draws. Where far terrain is drawn, it replaces
 * whatever the vanilla pipeline draws beyond the vanilla chunks with its own picture, so everything out there is left
 * to it.
 *
 * <p>
 * Planes and vehicles are drawn as impostors of their models once the atlas of {@link DriveableImpostorCache}
 * holds a view of them: by {@link DistantImpostorPass} into the far terrain, and by {@link DistantBoxRenderer}
 * wherever it draws them. Until then, and for mechas and the entities standing in for driveables, which the
 * atlas cannot picture in their pose, they are drawn as boxes. Render thread.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DistantContactsClient
{
    /** How driveables look in a thermal sight: their engines and hulls are the hottest things around. */
    static final int THERMAL_COLOR = 0xFFF2F2F2;
    /** Ticks a reported contact outlives the update that should have replaced it. */
    private static final int STALE_MARGIN_TICKS = 20;
    /** Blocks a shape on the vanilla terrain may move past its edge before the far terrain takes it over, so that one at the edge does not flicker between the two. */
    private static final double HANDOFF_HYSTERESIS = 8D;
    /** Share of the aircraft range by which one drawn against the sky may leave it before it is dropped. */
    private static final double SKY_RANGE_HYSTERESIS = 1.05D;
    /** Pixels the smallest cube of a voxel shape should span. */
    private static final double VOXEL_MIN_PIXELS = 1.5D;

    /** A distant driveable that {@link DistantBoxRenderer} draws this tick. */
    interface Shape extends IDistantBoxGroup.Origin, IDistantImpostor
    {
        List<DistantBox> boxes();

        /** Whether {@link #atlas()} holds a picture to draw the shape from, rather than its boxes. */
        boolean hasImpostor();

        /** What the shape is drawn from in place of a picture or boxes, or null: its own model, while it looks too large for a picture. */
        @Nullable
        DistantModel model();

        /** How far the shape reaches from its origin, in blocks. */
        double reach();

        /** The least of the three extents of the shape, in blocks. */
        double thickness();

        /** The colour the shape has from too far away to make out, as ARGB. */
        int color();

        /** Whether the shape is an aircraft beyond the vanilla chunks, drawn against the sky. */
        boolean sky();
    }

    private static final Map<Integer, DistantContactTrack> reported = new HashMap<>();
    private static final Map<Integer, Proxy> proxies = new HashMap<>();
    private static int updateInterval = 5;
    private static long ticks;

    /** Replaces the reported contacts with a new update from the server. */
    public static void accept(PacketDistantContacts packet)
    {
        Map<Integer, DistantContactTrack> previous = new HashMap<>(reported);
        int previousInterval = updateInterval;
        long staleAfter = previousInterval * 2L + STALE_MARGIN_TICKS;
        updateInterval = Math.max(1, packet.getUpdateInterval());
        reported.clear();
        if (!DistantHorizonsClient.contactsEnabled())
            return;
        for (PacketDistantContacts.Contact contact : packet.getContacts())
        {
            // A contact shown until now carries on from where it is shown, rather than jumping to where it is reported
            DistantContactTrack shown = previous.get(contact.entityId());
            boolean followed = shown != null && ticks - shown.receivedTick() <= staleAfter;
            reported.put(contact.entityId(), followed ? shown.next(contact, ticks, previousInterval) : DistantContactTrack.first(contact, ticks));
        }
    }

    /**
     * @param skyRange
     *            how far away aircraft in flight are drawn beyond the vanilla chunks without a far-terrain renderer, in
     *            blocks; 0 for none
     */
    static void tick(ClientLevel level, Vec3 camera, IDistantTerrain terrain, boolean enabled, DistantHandoff handoff, double skyRange)
    {
        ticks++;
        DistantVoxelCache.tick();
        if (!enabled)
        {
            reset();
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        Entity ownVehicle = minecraft.player == null ? null : minecraft.player.getRootVehicle();
        Set<Integer> live = new HashSet<>();

        // Tracked, but too far away to be drawn as entities
        for (Entity entity : level.entitiesForRendering())
        {
            if (entity == ownVehicle || !entity.isAlive() || drawnAsEntity(minecraft, level, entity, camera))
                continue;
            if (entity instanceof Driveable driveable)
            {
                if (driveable.getConfigType() == null)
                    continue;
                proxies.computeIfAbsent(driveable.getId(), Proxy::new).follow(driveable);
                live.add(driveable.getId());
                continue;
            }
            // An entity standing in for a driveable, as an NPC drawn as one, is shown by the part boxes it wears
            PartBody body = PartBodies.of(entity);
            if (body != null && body.getType() instanceof DriveableType wornType)
            {
                proxies.computeIfAbsent(entity.getId(), Proxy::new).follow(entity, body, wornType);
                live.add(entity.getId());
            }
        }

        // Only reported by the server; one the client tracks is drawn by the loop above or as itself
        long staleAfter = updateInterval * 2L + STALE_MARGIN_TICKS;
        for (DistantContactTrack entry : reported.values())
        {
            int id = entry.contact().entityId();
            if (ticks - entry.receivedTick() > staleAfter || live.contains(id) || level.getEntity(id) != null)
                continue;
            if (!(InfoType.getInfoType(entry.contact().shortName()) instanceof DriveableType type))
                continue;
            proxies.computeIfAbsent(id, Proxy::new).follow(entry, type);
            live.add(id);
        }

        proxies.values().removeIf(proxy ->
        {
            if (live.contains(proxy.id))
                return false;
            proxy.close();
            return true;
        });

        boolean thermal = ThermalVision.active();
        boolean impostors = DistantHorizonsClient.impostorsEnabled();
        for (Proxy proxy : proxies.values())
            proxy.update(terrain, camera, handoff, thermal, impostors, skyRange);
    }

    /**
     * Whether the world renderer draws a tracked entity itself: within its render distance, and in a chunk it has built,
     * as it skips entities elsewhere unless they are drawn beyond the chunks. A driveable large enough to be drawn
     * farther than the built chunks reach is otherwise drawn by nobody there.
     */
    private static boolean drawnAsEntity(Minecraft minecraft, ClientLevel level, Entity entity, Vec3 camera)
    {
        if (!entity.shouldRender(camera.x, camera.y, camera.z))
            return false;
        BlockPos position = entity.blockPosition();
        if (level.isOutsideBuildHeight(position.getY()) || EntityDistancePolicy.rendersBeyondChunks(entity))
            return true;
        // The renderer's sections wrap around, so one far beyond them would answer for a built one nearer
        if (!DistantHandoff.withinSections(entity.position(), camera, minecraft.options.getEffectiveRenderDistance(), level.getMinBuildHeight(), level.getMaxBuildHeight()))
            return false;
        try
        {
            return minecraft.levelRenderer.isSectionCompiled(position);
        }
        catch (RuntimeException exception)
        {
            // A renderer another mod replaced may keep no sections of its own here; its terrain is taken to be drawn
            return true;
        }
    }

    /** Visits every shape that {@link DistantBoxRenderer} draws this tick: those on the vanilla terrain and those against the sky. */
    static void forEachDrawn(Consumer<Shape> action)
    {
        for (Proxy proxy : proxies.values())
        {
            if (proxy.near || proxy.sky)
                action.accept(proxy);
        }
    }

    /** How far away the farthest point of a shape drawn from its model is, in blocks; 0 without any. */
    public static float farthestModel(Vec3 camera)
    {
        double farthest = 0D;
        for (Proxy proxy : proxies.values())
        {
            if (proxy.model != null && (proxy.near || proxy.sky))
                farthest = Math.max(farthest, proxy.at(1F).distanceTo(camera) + proxy.model.reach());
        }
        return (float) farthest;
    }

    /** Visits the boxes of every shape that lies on the vanilla terrain this tick. */
    static void forEachNear(DistantBoxRenderer.ShapeConsumer boxes)
    {
        for (Proxy proxy : proxies.values())
        {
            if (proxy.near)
                boxes.accept(proxy, proxy.boxes, DistantBoxStyle.SOLID);
        }
    }

    /** Visits every impostor and model drawn into the far terrain this tick, in place of its boxes there. */
    static void forEachFarImpostor(Consumer<Shape> action)
    {
        for (Proxy proxy : proxies.values())
        {
            if (proxy.farImpostor && (proxy.atlas != null || proxy.model != null))
                action.accept(proxy);
        }
    }

    public static void reset()
    {
        for (Proxy proxy : proxies.values())
            proxy.close();
        proxies.clear();
        reported.clear();
    }

    private static final class Proxy implements Shape
    {
        private final int id;
        private final Quaternionf rotationScratch = new Quaternionf();
        private final float[] anglesScratch = new float[3];
        /** The tracked entity: a driveable, or the wearer of {@link #worn}. */
        @Nullable
        private Entity entity;
        /** The part body of a tracked entity that stands in for a driveable. */
        @Nullable
        private PartBody worn;
        /** The skin a stand-in was last seen with, kept for when only the server reports it. */
        @Nullable
        private ResourceLocation skin;
        /** The proxy's own body, posed from the reports of a stand-in the client does not track. */
        @Nullable
        private PartBody reportedBody;
        @Nullable
        private DistantContactTrack report;
        @Nullable
        private DriveableType type;
        private List<DistantBox> boxes = List.of();
        @Nullable
        private IDistantBoxGroup group;
        /** Whether the mod draws this shape itself this tick, rather than the far-terrain renderer. */
        private boolean near;
        /** Whether the mod draws this shape against the sky this tick, beyond the vanilla chunks. */
        private boolean sky;
        /** The colour of the boxes. */
        private int color;
        /** The atlas the shape is drawn from as an impostor, or null for boxes; asked for again every tick. */
        @Nullable
        private DriveableImpostorCache.DistantAtlas atlas;
        /** The model the shape is drawn from while it looks too large for a picture. */
        @Nullable
        private DistantModel model;
        /** Blocks the impostor is pulled towards the camera; none for what floats, whose hull the water should hide. */
        private float pull;
        /** Whether the shape is drawn as an impostor or from its model into the far terrain this tick, rather than as boxes. */
        private boolean farImpostor;

        private Proxy(int id)
        {
            this.id = id;
        }

        private void follow(Driveable driveable)
        {
            entity = driveable;
            worn = null;
            skin = null;
            report = null;
            type = driveable.getConfigType();
        }

        private void follow(Entity wearer, PartBody body, DriveableType wornType)
        {
            entity = wearer;
            worn = body;
            skin = skinOf(wearer);
            report = null;
            type = wornType;
        }

        private void follow(DistantContactTrack reported, DriveableType reportedType)
        {
            entity = null;
            worn = null;
            report = reported;
            type = reportedType;
        }

        /** The texture the entity's renderer draws it with, which for a stand-in is the skin of its driveable model. */
        @Nullable
        @SuppressWarnings({"unchecked", "rawtypes"}) // The dispatcher hands out the renderer registered for the entity's own type.
        private static ResourceLocation skinOf(Entity wearer)
        {
            EntityRenderer renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(wearer);
            return renderer.getTextureLocation(wearer);
        }

        @Override
        public Vec3 at(float partialTick)
        {
            if (entity != null)
                return entity.getPosition(partialTick);
            if (report == null)
                return Vec3.ZERO;

            return report.position(age(report, partialTick), updateInterval);
        }

        /** Never null while visited as an impostor without a model, which only happens while it holds an atlas. */
        @Override
        public DriveableImpostorCache.DistantAtlas atlas()
        {
            return atlas;
        }

        @Override
        public Quaternionf rotation(float partialTick, Quaternionf out)
        {
            if (!modelAngles(partialTick, anglesScratch))
                return out.identity();
            // As the driveable renderer turns the model it pictures
            return out.identity().rotateY(anglesScratch[0] * Mth.DEG_TO_RAD).rotateZ(anglesScratch[1] * Mth.DEG_TO_RAD).rotateX(anglesScratch[2] * Mth.DEG_TO_RAD);
        }

        /** Writes the yaw, pitch and roll in degrees the model is turned by at this point of the current tick; false when they are not known. */
        private boolean modelAngles(float partialTick, float[] out)
        {
            if (entity instanceof Driveable driveable)
            {
                out[0] = DriveableRenderer.modelYaw(driveable, Mth.rotLerp(partialTick, driveable.getPrevYaw(), driveable.getYaw()));
                out[1] = Mth.rotLerp(partialTick, driveable.getPrevPitch(), driveable.getPitch());
                out[2] = Mth.rotLerp(partialTick, driveable.getPrevRoll(), driveable.getRoll());
                return true;
            }
            if (report == null)
                return false;
            // Only planes and vehicles are drawn from their models, and both turn them this way
            double age = age(report, partialTick);
            out[0] = 180F - report.yaw(age, updateInterval);
            out[1] = report.pitch(age, updateInterval);
            out[2] = report.roll(age, updateInterval);
            return true;
        }

        @Override
        public float turretYaw(float partialTick)
        {
            if (entity instanceof Vehicle vehicle)
                return DriveableAnimationHistory.turretYaw(vehicle, partialTick);
            // Only a vehicle's turret turns apart from its hull in an impostor
            return entity == null && report != null ? report.turretYaw(age(report, partialTick), updateInterval) : 0F;
        }

        /** Ticks since an update arrived, at this point of the current tick. */
        private static double age(DistantContactTrack track, float partialTick)
        {
            return ticks - track.receivedTick() + (double) partialTick;
        }

        /** Whether the driveable is a wreck, which is drawn charred. */
        private boolean wreck()
        {
            if (entity instanceof Driveable driveable)
                return driveable.isWreck();
            return entity == null && report != null && report.contact().wreck();
        }

        @Override
        public float tint()
        {
            return wreck() ? DamageVisualCurves.WRECK_TINT : 1F;
        }

        @Override
        public float pull()
        {
            return pull;
        }

        @Override
        public List<DistantBox> boxes()
        {
            return boxes;
        }

        @Override
        public boolean hasImpostor()
        {
            return atlas != null;
        }

        @Override
        @Nullable
        public DistantModel model()
        {
            return model;
        }

        @Override
        public double reach()
        {
            return DistantProxyShapes.reach(boxes);
        }

        @Override
        public double thickness()
        {
            return DistantProxyShapes.thickness(boxes);
        }

        @Override
        public int color()
        {
            return color;
        }

        @Override
        public boolean sky()
        {
            return sky;
        }

        /** Whether this is an aircraft off the ground and out of the water, which has the sky behind it from afar. */
        private boolean airborne()
        {
            if (entity instanceof Plane plane)
                return !plane.isSupportedByGround() && !plane.isInWater();
            return entity == null && report != null && report.contact().airborne();
        }

        /**
         * The paintjob of a plane or vehicle that its model at rest stands for, or -1: for mechas, and for the entities
         * standing in for driveables, whose pose that model does not show.
         */
        private int modelPaintjob()
        {
            if (type == null || worn != null)
                return -1;
            if (entity instanceof Driveable driveable && (driveable instanceof Plane || driveable instanceof Vehicle))
                return driveable.getPaintjobId();
            if (entity == null && report != null && !report.contact().standIn() && (type instanceof PlaneType || type instanceof VehicleType))
                return report.contact().paintjobId();
            return -1;
        }

        /** The model at rest that stands for the driveable from afar, or null: when none does, or while it still loads. */
        @Nullable
        private ModelDriveable neutralModel()
        {
            if (type == null || modelPaintjob() < 0)
                return null;
            // A first sighting waits for its model's background load rather than stalling the tick
            if (ModelPreloader.isLoadPending(type) || !(ModelCache.getOrLoadShownModel(type, modelPaintjob()) instanceof ModelDriveable model))
                return null;
            return model;
        }

        /**
         * The boxes of the driveable's own model, which show far more of it than those of its parts, or null where
         * that model does not stand for it or its shape is not ready.
         */
        @Nullable
        private List<DistantBox> voxelBoxes(boolean thermal, double distance)
        {
            ModelDriveable model = neutralModel();
            if (model == null || type == null || !modelAngles(1F, anglesScratch))
                return null;
            DistantVoxelCache.Look look;
            if (thermal)
                look = DistantVoxelCache.Look.THERMAL;
            else
                look = wreck() ? DistantVoxelCache.Look.WRECK : DistantVoxelCache.Look.SKIN;
            // A cube smaller than a pixel and a half shows nothing a larger one would not
            float pixelsPerBlock = DistantBoxRenderer.pixelsPerBlock();
            float smallest = pixelsPerBlock > 0F ? (float) (VOXEL_MIN_PIXELS * distance / pixelsPerBlock) : 0F;
            return DistantVoxelCache.boxes(model, type, modelPaintjob(), anglesScratch[0], anglesScratch[1], anglesScratch[2], turretYaw(1F), smallest, look);
        }

        /**
         * The atlas a plane or vehicle is drawn from as an impostor, asking for the view the camera now has of it, or
         * null for boxes: until a view is captured, for mechas, and for the entities standing in for driveables, whose
         * pose the neutral model in the atlas does not show.
         */
        @Nullable
        private DriveableImpostorCache.DistantAtlas requestAtlas(Vec3 camera)
        {
            ModelDriveable model = neutralModel();
            if (model == null || type == null)
                return null;
            DriveableImpostorCache.DistantAtlas requested = DriveableImpostorCache.requestDistant(model, type, DriveableRenderer.skin(type, modelPaintjob()), camera.subtract(at(1F)),
                rotation(1F, rotationScratch), turretYaw(1F));
            if (requested != null)
                pull = type.isFloatOnWater() ? 0F : DriveableImpostorCache.distantRadius(requested);
            return requested;
        }

        /** The model to draw the shape from, or null while it looks small enough for a picture of it, or its model or skin is not ready. */
        @Nullable
        private DistantModel largeModel(double distance)
        {
            ModelDriveable neutral = neutralModel();
            if (neutral == null || type == null || !DriveableImpostorCache.needsModel(neutral, type, DistantBoxRenderer.pixelsPerBlock(), distance, atlas != null && model == null))
                return null;
            ResourceLocation texture = DriveableRenderer.skin(type, modelPaintjob());
            return PackTextures.isReady(texture) ? new DistantModel(neutral, type, texture, DriveableImpostorCache.modelRadius(neutral, type)) : null;
        }

        private void update(IDistantTerrain terrain, Vec3 camera, DistantHandoff handoff, boolean thermal, boolean impostors, double skyRange)
        {
            DistantModel large = thermal || type == null ? null : largeModel(at(1F).distanceTo(camera));
            model = large;
            atlas = null;
            farImpostor = false;
            boolean wasSky = sky;
            sky = false;
            if (type == null)
                return;

            refreshBoxes(type, thermal);
            Vec3 position = at(1F);
            // A shape the mod already draws stays its own a little past either edge, so that one at the edge does not flicker
            near = handoff.near(position, DistantProxyShapes.reach(boxes) + (near ? HANDOFF_HYSTERESIS : 0D));
            double range = wasSky ? skyRange * SKY_RANGE_HYSTERESIS : skyRange;
            boolean farTerrain = terrain.drawsBoxes();
            boolean farImpostors = terrain.drawsImpostors();
            // Where far terrain is drawn, it hides and fogs what lies on it; without it only the sky is a fitting background
            sky = !near && !farTerrain && airborne() && position.distanceToSqr(camera) <= range * range;
            // Views are only worth capturing where an impostor can be drawn
            if (impostors && (near || sky || farImpostors))
                atlas = requestAtlas(camera);
            farImpostor = !near && farImpostors && (atlas != null || model != null);
            // Without a picture the shape is its boxes, drawn by the mod on the vanilla terrain and by the far terrain beyond
            if (atlas == null && model == null && (near || farTerrain))
                boxes = Objects.requireNonNullElse(voxelBoxes(thermal, position.distanceTo(camera)), boxes);
            if (near || sky || farImpostor || !farTerrain)
            {
                if (group != null)
                    group.setActive(false);
                return;
            }
            showGroup(terrain, thermal, withDot(position.distanceTo(camera)));
        }

        /**
         * The boxes the far terrain draws: those of the shape, with the dot of a shape too thin on screen to be sure
         * of a pixel, as {@link DistantBoxRenderer} gives the shapes it draws itself.
         */
        private List<DistantBox> withDot(double distance)
        {
            float pixelsPerBlock = DistantBoxRenderer.pixelsPerBlock();
            float minPixels = DistantBoxRenderer.minPixels();
            if (!DistantContactOptics.needsDot(thickness(), distance, pixelsPerBlock, minPixels))
                return boxes;
            float half = DistantContactOptics.dotHalfSize(minPixels, distance, pixelsPerBlock);
            DistantBox dot = new DistantBox(-half, -half, -half, half, half, half, color);
            if (DistantContactOptics.fitsInDot(reach(), distance, pixelsPerBlock, minPixels))
                return List.of(dot);
            List<DistantBox> shown = new ArrayList<>(boxes.size() + 1);
            shown.addAll(boxes);
            shown.add(dot);
            return shown;
        }

        /** Rebuilds the boxes from what is known of the driveable this tick. */
        private void refreshBoxes(DriveableType shown, boolean thermal)
        {
            if (entity instanceof Driveable driveable)
            {
                color = shade(thermal, DistantTextureColors.of(shown, driveable.getPaintjobId()));
                boxes = DistantProxyShapes.forEntity(driveable, color);
            }
            else if (entity != null && worn != null)
            {
                color = shade(thermal, DistantTextureColors.of(shown, skin));
                boxes = DistantProxyShapes.forBody(worn, worn.originOffset(), Set.of(), color);
            }
            else if (report != null && report.contact().standIn())
            {
                PacketDistantContacts.Contact contact = report.contact();
                color = shade(thermal, DistantTextureColors.of(shown, skin));
                if (reportedBody == null || reportedBody.getType() != shown)
                    reportedBody = PartBody.of(shown);
                reportedBody.setPose(new PartBodyPose(Vec3.ZERO, contact.yaw(), contact.pitch(), contact.roll(), contact.scale(), MountAim.REST));
                boxes = DistantProxyShapes.forBody(reportedBody, Vec3.ZERO, destroyedParts(contact), color);
            }
            else if (report != null)
            {
                PacketDistantContacts.Contact contact = report.contact();
                color = shade(thermal, DistantTextureColors.of(shown, contact.paintjobId()));
                boxes = DistantProxyShapes.forType(shown, contact.yaw(), contact.pitch(), contact.roll(), destroyedParts(contact), color);
            }
        }

        /** The colour of the boxes: the skin's, or a thermal sight's heat. */
        private int shade(boolean thermal, int skinColor)
        {
            if (thermal)
                return THERMAL_COLOR;
            return wreck() ? darkened(skinColor, DamageVisualCurves.WRECK_TINT) : skinColor;
        }

        /** An ARGB colour with its red, green and blue scaled. */
        static int darkened(int argb, float share)
        {
            int red = Math.round((argb >> 16 & 0xFF) * share);
            int green = Math.round((argb >> 8 & 0xFF) * share);
            int blue = Math.round((argb & 0xFF) * share);
            return argb & 0xFF000000 | red << 16 | green << 8 | blue;
        }

        /** Has the far terrain draw the boxes, making their group again after the terrain dropped it. */
        private void showGroup(IDistantTerrain terrain, boolean thermal, List<DistantBox> shown)
        {
            if (group != null && !group.isValid())
            {
                group.close();
                group = null;
            }
            if (group == null)
            {
                group = terrain.createGroup("driveable", DistantBoxStyle.SOLID);
                if (group == null)
                    return;
                group.setOrigin(this);
            }
            group.setBoxes(shown);
            group.setGlowing(thermal);
            group.setActive(true);
        }

        private static Set<EnumDriveablePart> destroyedParts(PacketDistantContacts.Contact contact)
        {
            if (contact.destroyedParts().length == 0)
                return Set.of();
            EnumDriveablePart[] parts = EnumDriveablePart.values();
            Set<EnumDriveablePart> destroyed = EnumSet.noneOf(EnumDriveablePart.class);
            for (int ordinal : contact.destroyedParts())
            {
                if (ordinal >= 0 && ordinal < parts.length)
                    destroyed.add(parts[ordinal]);
            }
            return destroyed;
        }

        private void close()
        {
            if (group != null)
                group.close();
            group = null;
            atlas = null;
            farImpostor = false;
            sky = false;
        }
    }
}
