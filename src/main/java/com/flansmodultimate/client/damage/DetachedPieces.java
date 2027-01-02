package com.flansmodultimate.client.damage;

import com.flansmod.client.model.ModelDriveable;
import com.flansmod.client.model.TrackLinkAnimation;
import com.flansmodultimate.client.model.ModelCache;
import com.flansmodultimate.client.outside.SceneLocal;
import com.flansmodultimate.client.render.EnumRenderPass;
import com.flansmodultimate.client.render.gpu.GpuModelCache;
import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.driveables.visual.DriveableVisual;
import com.flansmodultimate.config.ModClientConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Pieces shot off driveables, drawn tumbling to the ground through the driveable's own model.
 *
 * <p>
 * Each frame a driveable or an NPC drawn as one is rendered, where its model was drawn is remembered relative to the
 * entity. A piece thrown off later starts from that pose, so it leaves exactly where it was drawn, turret turned and
 * all, then flies, spins, bounces and comes to rest on the blocks below, smoking while it burns, and finally settles
 * into the ground. Pieces are cosmetic: the server knows nothing of them.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DetachedPieces
{
    private static final double GRAVITY = 0.045D;
    private static final double AIR_DRAG = 0.985D;
    private static final double BOUNCE = 0.3D;
    private static final double GROUND_FRICTION = 0.6D;
    /** Ticks a piece burns for once it has been thrown off a burning machine. */
    private static final int BURN_TICKS = 160;
    /** Ticks over which a piece sinks into the ground at the end of its life. */
    private static final int SETTLE_TICKS = 40;
    /** Ticks between the looks a piece lying still takes at the ground under it, which seldom goes. */
    private static final int RESTING_CHECK_INTERVAL = 5;
    private static final int MIN_LIFETIME = 300;
    private static final int LIFETIME_SPREAD = 120;
    /** How thin a piece has to be against its span, and how wide, to fall like a plate: a wing, a tailplane, a blade. */
    private static final double PLATE_THINNESS = 0.3D;
    private static final double PLATE_SPAN = 1.5D;
    /** Velocity a falling plate keeps each tick across and along the vertical: it sails, and falls slowly. */
    private static final double PLATE_HORIZONTAL_DRAG = 0.97D;
    private static final double PLATE_VERTICAL_DRAG = 0.9D;
    /** How hard and how fast a falling plate swings from side to side, as a falling leaf does. */
    private static final double FLUTTER_SWAY = 0.035D;
    private static final double FLUTTER_RATE = 0.22D;
    /** Least spin, in radians a tick, a falling plate autorotates about its span with. */
    private static final float PLATE_SPIN = 0.2F;

    /** How each entity's model was last drawn. */
    private static final SceneLocal<Map<Entity, Capture>> CAPTURES = new SceneLocal<>(WeakHashMap::new);
    private static final SceneLocal<List<Piece>> PIECES = new SceneLocal<>(ArrayList::new);

    /** Where a model was drawn, relative to the entity drawing it, and with what. */
    private static final class Capture
    {
        private final Matrix4f relative = new Matrix4f();
        private ModelDriveable model;
        private ModelDriveable.RenderState state;
        private DriveableVisual visual;
        private ResourceLocation texture;
        private boolean translucent;
        private boolean cull;
        private float red;
        private float green;
        private float blue;
        private Vec3 origin = Vec3.ZERO;
    }

    private static final class Piece
    {
        private final Capture capture = new Capture();
        private DriveableVisual visual;
        /** Drawn geometry, relative to the pivot, in world axes at the moment it left. */
        private Vector3f[] corners = new Vector3f[0];
        /** The point the piece spins around, relative to the capture's origin. */
        private Vector3f pivot;
        private Vec3 offset = Vec3.ZERO;
        private Vec3 prevOffset = Vec3.ZERO;
        private Vec3 velocity;
        private final Quaternionf rotation = new Quaternionf();
        private final Quaternionf prevRotation = new Quaternionf();
        private Vector3f spinAxis;
        private float spin;
        private int age;
        private int lifetime;
        private boolean burning;
        private boolean resting;
        /** Whether the piece is a thin plate that sails and flutters down rather than falling like a lump. */
        private boolean flutters;
        private Vec3 flutterDirection = Vec3.ZERO;
        private double flutterPhase;
    }

    /**
     * Remembers how the entity's model was just drawn. Render thread, once per frame per drawn entity.
     *
     * @param entry
     *            the pose the entity was handed to its renderer with
     * @param drawn
     *            the pose the model was drawn with, after every transform and its scale
     * @param origin
     *            the entity's interpolated world position the entry pose stands for
     */
    // Mirrors what the renderer holds at the moment it draws: model, state, colour and both poses.
    @SuppressWarnings("java:S107")
    public static void capture(Entity entity, ModelDriveable model, ModelDriveable.RenderState state, DriveableVisual visual, ResourceLocation texture, boolean translucent, boolean cull, float red,
        float green, float blue, Matrix4f entry, Matrix4f drawn, Vec3 origin)
    {
        Capture capture = CAPTURES.get().computeIfAbsent(entity, ignored -> new Capture());
        capture.relative.set(entry).invert().mul(drawn);
        capture.model = model;
        capture.state = state;
        capture.visual = visual;
        capture.texture = texture;
        capture.translucent = translucent;
        capture.cull = cull;
        capture.red = red;
        capture.green = green;
        capture.blue = blue;
        capture.origin = origin;
    }

    /**
     * Throws the parts off the entity as one piece.
     *
     * @param pivot
     *            world point the piece spins around, usually the centre of its main part
     * @param corners
     *            world points the piece's geometry reaches, so it comes to rest on its own lowest
     *            corner rather than on the pivot inside it; empty falls back to the pivot
     * @param velocity
     *            initial world velocity in blocks per tick
     * @param burning
     *            whether it leaves on fire and is drawn scorched
     * @return false when the entity was never drawn or pieces are turned off
     */
    // One call site hands over everything a piece needs to leave the machine it was part of.
    @SuppressWarnings("java:S107")
    public static boolean spawn(Entity entity, Set<EnumDriveablePart> parts, Vec3 pivot, List<Vec3> corners, Vec3 velocity, float spin, boolean burning)
    {
        Capture capture = CAPTURES.get().get(entity);
        int limit = maxPieces();
        if (capture == null || capture.model == null || limit <= 0 || parts.isEmpty())
            return false;
        while (PIECES.get().size() >= limit)
            PIECES.get().remove(0);
        RandomSource random = entity.level().random;
        Piece piece = new Piece();
        copy(capture, piece.capture);
        // The host keeps advancing its live track links; a torn-off track must keep the pose it left with.
        ModelDriveable.RenderState state = piece.capture.state;
        if (state != null && state.trackLinks() != null)
            piece.capture.state = withTrackLinks(state, state.trackLinks().snapshot());
        piece.visual = PieceVisuals.of(capture.visual, parts, burning);
        Vec3 relativePivot = pivot.subtract(capture.origin);
        piece.pivot = new Vector3f((float) relativePivot.x, (float) relativePivot.y, (float) relativePivot.z);
        piece.corners = new Vector3f[corners.size()];
        for (int index = 0; index < corners.size(); index++)
        {
            Vec3 corner = corners.get(index).subtract(pivot);
            piece.corners[index] = new Vector3f((float) corner.x, (float) corner.y, (float) corner.z);
        }
        PieceGeometry geometry = new PieceGeometry();
        PoseStack pose = new PoseStack();
        pose.last().pose().set(capture.relative);
        pose.last().normal().set(new Matrix3f(capture.relative).invert().transpose());
        for (EnumRenderPass pass : ModelCache.getRenderPasses(capture.model))
            capture.model.render(piece.visual, capture.state, pose, geometry, 0, OverlayTexture.NO_OVERLAY, 1F, 1F, 1F, 1F, 1F, pass);
        Vector3f[] drawn = geometry.relativeTo(piece.pivot);
        if (drawn.length > 0)
            piece.corners = drawn;
        piece.velocity = velocity;
        piece.spinAxis = new Vector3f(random.nextFloat() - 0.5F, random.nextFloat() - 0.5F, random.nextFloat() - 0.5F);
        if (piece.spinAxis.lengthSquared() < 1.0E-4F)
            piece.spinAxis.set(0F, 1F, 0F);
        piece.spinAxis.normalize();
        piece.spin = spin;
        List<Vec3> drawnCorners = new ArrayList<>();
        for (Vector3f corner : piece.corners)
            drawnCorners.add(pivot.add(corner.x, corner.y, corner.z));
        shapeAsPlate(piece, drawnCorners, pivot, random);
        piece.lifetime = MIN_LIFETIME + random.nextInt(LIFETIME_SPREAD);
        piece.burning = burning;
        if (entity.level() instanceof ClientLevel level)
            liftFromGround(level, piece);
        PIECES.get().add(piece);
        return true;
    }

    /**
     * A piece much thinner than it is wide, such as a wing, a tailplane or a rotor blade, is a plate: it autorotates
     * about its span and sails down swinging from side to side, as a falling leaf does, instead of dropping like a lump.
     */
    private static void shapeAsPlate(Piece piece, List<Vec3> corners, Vec3 pivot, RandomSource random)
    {
        if (corners.size() < 2)
            return;
        AABB bounds = new AABB(pivot, pivot);
        for (Vec3 corner : corners)
            bounds = bounds.minmax(new AABB(corner, corner));
        double thinnest = Math.min(bounds.getXsize(), Math.min(bounds.getYsize(), bounds.getZsize()));
        double widest = Math.max(bounds.getXsize(), Math.max(bounds.getYsize(), bounds.getZsize()));
        if (widest < PLATE_SPAN || thinnest > widest * PLATE_THINNESS)
            return;
        piece.flutters = true;
        // It turns about its span, the longer of its horizontal extents, and swings across it.
        boolean alongX = bounds.getXsize() >= bounds.getZsize();
        piece.spinAxis = alongX ? new Vector3f(1F, 0F, 0F) : new Vector3f(0F, 0F, 1F);
        piece.flutterDirection = alongX ? new Vec3(0D, 0D, 1D) : new Vec3(1D, 0D, 0D);
        piece.spin = Math.copySign(Math.max(Math.abs(piece.spin), PLATE_SPIN), random.nextBoolean() ? 1F : -1F);
        piece.flutterPhase = random.nextDouble() * Math.PI * 2D;
    }

    /** A plate falling: slowly, sailing on the air and swinging from side to side. */
    private static Vec3 flutter(Piece piece)
    {
        double sway = Math.sin(piece.age * FLUTTER_RATE + piece.flutterPhase) * FLUTTER_SWAY;
        Vec3 velocity = piece.velocity;
        return new Vec3((velocity.x + piece.flutterDirection.x * sway) * PLATE_HORIZONTAL_DRAG, (velocity.y - GRAVITY) * PLATE_VERTICAL_DRAG,
            (velocity.z + piece.flutterDirection.z * sway) * PLATE_HORIZONTAL_DRAG);
    }

    /** Recover a part box that already intersected the floor while it was attached to the vehicle. */
    private static void liftFromGround(ClientLevel level, Piece piece)
    {
        Vec3 pivot = worldPivot(piece, piece.offset);
        double support = PieceGrounding.supportHeight(piece.corners, piece.rotation, pivot, piece.rotation, pivot, (point, ceiling) -> groundBelow(level, point));
        if (Double.isFinite(support) && pivot.y < support)
        {
            piece.offset = piece.offset.add(0D, support - pivot.y, 0D);
            piece.prevOffset = piece.offset;
        }
    }

    private static ModelDriveable.RenderState withTrackLinks(ModelDriveable.RenderState s, TrackLinkAnimation links)
    {
        return new ModelDriveable.RenderState(s.partialTick(), s.yaw(), s.pitch(), s.roll(), s.throttle(), s.turretYaw(), s.turretPitch(), s.wheelAngle(), s.steeringAngle(), s.animationTime(),
            s.gearProgress(), s.doorProgress(), s.modeProgress(), s.leftTrackProgress(), s.rightTrackProgress(), s.legSwing(), s.legYaw(), s.wingTransform(), s.wingWheelTransform(),
            s.bodyWheelTransform(), s.tailWheelTransform(), s.doorTransform(), s.door2Transform(), s.wheelCoverTransform(), s.wingFlapTransform(), s.legAnimation(), s.inputMask(), s.mode(),
            s.flareActive(), s.oilHeat(), s.waterHeat(), links);
    }

    private static void copy(Capture from, Capture to)
    {
        to.relative.set(from.relative);
        to.model = from.model;
        to.state = from.state;
        to.visual = from.visual;
        to.texture = from.texture;
        to.translucent = from.translucent;
        to.cull = from.cull;
        to.red = from.red;
        to.green = from.green;
        to.blue = from.blue;
        to.origin = from.origin;
    }

    private static int maxPieces()
    {
        ModClientConfig config = ModClientConfig.get();
        return config == null ? 24 : config.maxDetachedDriveablePieces;
    }

    /** Moves every piece on by a tick. Client tick. */
    public static void tick()
    {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null)
        {
            PIECES.get().clear();
            CAPTURES.get().clear();
            return;
        }
        Iterator<Piece> pieces = PIECES.get().iterator();
        while (pieces.hasNext())
        {
            Piece piece = pieces.next();
            if (++piece.age >= piece.lifetime)
                pieces.remove();
            else
                step(level, piece);
        }
    }

    private static void step(ClientLevel level, Piece piece)
    {
        piece.prevOffset = piece.offset;
        piece.prevRotation.set(piece.rotation);
        Vec3 centre = worldPivot(piece, piece.offset);
        if (piece.age > piece.lifetime - SETTLE_TICKS)
        {
            // Settles into the ground rather than vanishing.
            piece.offset = piece.offset.add(0D, -0.03D, 0D);
            return;
        }
        if (piece.burning && piece.age < BURN_TICKS)
            smoke(level, piece, centre);
        PieceGrounding.Surface surface = (point, ceiling) -> groundBelow(level, point, ceiling);
        // Pieces differ in age, so a field of wreckage spreads its looks over the ticks between them.
        if (piece.resting && (piece.age % RESTING_CHECK_INTERVAL != 0 || isSupported(piece, centre, surface)))
            return;
        piece.resting = false;
        boolean water = level.getFluidState(BlockPos.containing(centre)).is(FluidTags.WATER);
        Vec3 velocity = fallVelocity(piece, water);
        Vec3 next = piece.offset.add(velocity);
        // A wall turns the piece back rather than letting it through.
        if (insideSolid(level, worldPivot(piece, new Vec3(next.x, piece.offset.y, next.z))) && !insideSolid(level, worldPivot(piece, piece.offset)))
        {
            next = new Vec3(piece.offset.x, next.y, piece.offset.z);
            velocity = new Vec3(-velocity.x * BOUNCE, velocity.y, -velocity.z * BOUNCE);
            piece.spin *= 0.7F;
        }
        // Resolve ground contact after rotating: spinning must not move a corner through the floor.
        piece.rotation.premul(new Quaternionf().rotateAxis(piece.spin, piece.spinAxis)).normalize();
        Vec3 nextPivot = worldPivot(piece, next);
        double support = PieceGrounding.supportHeight(piece.corners, piece.rotation, nextPivot, piece.prevRotation, centre, surface);
        if (Double.isFinite(support) && nextPivot.y <= support + 0.001D)
        {
            next = next.add(0D, support - nextPivot.y, 0D);
            velocity = new Vec3(velocity.x * GROUND_FRICTION, Math.max(0D, -velocity.y) * BOUNCE, velocity.z * GROUND_FRICTION);
            piece.spin *= 0.55F;
            if (velocity.y < 0.06D && velocity.horizontalDistanceSqr() < 0.004D && Math.abs(piece.spin) < 0.035F)
            {
                velocity = Vec3.ZERO;
                next = settle(piece, next, support, surface);
            }
        }
        piece.offset = next;
        piece.velocity = velocity;
    }

    private static Vec3 fallVelocity(Piece piece, boolean water)
    {
        if (water)
            return piece.velocity.add(0D, -GRAVITY * 0.2D, 0D).scale(0.8D);
        if (piece.flutters)
            return flutter(piece);
        return piece.velocity.add(0D, -GRAVITY, 0D).scale(AIR_DRAG);
    }

    private static boolean isSupported(Piece piece, Vec3 pivot, PieceGrounding.Surface surface)
    {
        double support = PieceGrounding.supportHeight(piece.corners, piece.rotation, pivot, piece.rotation, pivot, surface);
        return Double.isFinite(support) && Math.abs(pivot.y - support) < 0.01D;
    }

    private static Vec3 settle(Piece piece, Vec3 next, double support, PieceGrounding.Surface surface)
    {
        piece.spin = 0F;
        PieceGrounding.Settlement settled = PieceGrounding.settle(piece.corners, piece.rotation, worldPivot(piece, next), surface);
        piece.rotation.set(settled.rotation());
        Vec3 offset = next.add(0D, settled.height() - support, 0D);
        piece.resting = !settled.moved();
        if (piece.resting)
            DamageParticles.puff(DamageParticles.DUST, worldPivot(piece, offset), 0D, 0.01D, 0D, 0.8F, 30, false);
        return offset;
    }

    private static void smoke(ClientLevel level, Piece piece, Vec3 centre)
    {
        RandomSource random = level.random;
        float fade = 1F - piece.age / (float) BURN_TICKS;
        if (random.nextFloat() < 0.6F * fade * DamageParticles.density())
            DamageParticles.puff(DamageParticles.BLACK_SMOKE, centre, 0D, 0.03D, 0D, 0.5F + 0.4F * fade, 50 + random.nextInt(30), false);
        if (random.nextFloat() < 0.4F * fade * DamageParticles.density())
            DamageParticles.puff(DamageParticles.FIRE, centre, 0D, 0.04D, 0D, 0.35F + 0.3F * fade, 12, false);
    }

    private static Vec3 worldPivot(Piece piece, Vec3 offset)
    {
        return piece.capture.origin.add(offset).add(piece.pivot.x, piece.pivot.y, piece.pivot.z);
    }

    /** @return whether the point lies inside a block's collision shape */
    private static boolean insideSolid(ClientLevel level, Vec3 point)
    {
        BlockPos pos = BlockPos.containing(point);
        VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
        for (AABB box : shape.toAabbs())
        {
            if (box.move(pos).contains(point))
                return true;
        }
        return false;
    }

    /** @return the top of the blocks under the point, within two blocks, or NaN when it is falling clear */
    static double groundBelow(ClientLevel level, Vec3 point)
    {
        return groundBelow(level, point, Math.floor(point.y) + 1D);
    }

    private static double groundBelow(ClientLevel level, Vec3 point, double ceiling)
    {
        BlockPos.MutableBlockPos cursor = BlockPos.containing(point.x, ceiling, point.z).mutable();
        int bottom = Math.max(level.getMinBuildHeight(), (int) Math.floor(point.y) - 2);
        double highest = Double.NaN;
        for (; cursor.getY() >= bottom; cursor.move(0, -1, 0))
        {
            BlockState state = level.getBlockState(cursor);
            VoxelShape shape = state.getCollisionShape(level, cursor);
            double height = surfaceHeight(shape, point.x - cursor.getX(), point.z - cursor.getZ(), ceiling - cursor.getY());
            if (Double.isFinite(height))
            {
                highest = Double.isFinite(highest) ? Math.max(highest, cursor.getY() + height) : cursor.getY() + height;
                if (highest >= cursor.getY())
                    break;
            }
        }
        return highest;
    }

    /** Uses the actual column through a stair, slab or other shape, rather than the shape's overall height. */
    static double surfaceHeight(VoxelShape shape, double x, double z, double ceiling)
    {
        double highest = Double.NaN;
        for (AABB box : shape.toAabbs())
        {
            if (x >= box.minX && x <= box.maxX && z >= box.minZ && z <= box.maxZ && box.maxY <= ceiling)
                highest = Double.isFinite(highest) ? Math.max(highest, box.maxY) : box.maxY;
        }
        return highest;
    }

    /** Draws every piece. Render thread, after the entities. */
    public static void render(PoseStack poseStack, Camera camera, float partialTick)
    {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (PIECES.get().isEmpty() || level == null)
            return;
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        Vec3 cameraPosition = camera.getPosition();
        Quaternionf rotation = new Quaternionf();
        for (Piece piece : PIECES.get())
        {
            Capture capture = piece.capture;
            Vec3 offset = piece.prevOffset.lerp(piece.offset, partialTick);
            piece.prevRotation.slerp(piece.rotation, partialTick, rotation);
            Vec3 at = capture.origin.add(offset);
            poseStack.pushPose();
            poseStack.translate(at.x - cameraPosition.x, at.y - cameraPosition.y, at.z - cameraPosition.z);
            poseStack.translate(piece.pivot.x, piece.pivot.y, piece.pivot.z);
            poseStack.mulPose(rotation);
            poseStack.translate(-piece.pivot.x, -piece.pivot.y, -piece.pivot.z);
            poseStack.last().pose().mul(capture.relative);
            poseStack.last().normal().mul(new Matrix3f(capture.relative).invert().transpose());
            int light = LevelRenderer.getLightColor(level, BlockPos.containing(worldPivot(piece, offset)));
            draw(capture, piece.visual, poseStack, buffers, light);
            poseStack.popPose();
        }
        buffers.endBatch();
    }

    private static void draw(Capture capture, DriveableVisual visual, PoseStack poseStack, MultiBufferSource.BufferSource buffers, int light)
    {
        for (EnumRenderPass pass : ModelCache.getRenderPasses(capture.model))
        {
            VertexConsumer consumer = GpuModelCache.begin(buffers, pass, capture.texture, capture.translucent, capture.cull, true);
            try
            {
                capture.model.render(visual, capture.state, poseStack, consumer, light, OverlayTexture.NO_OVERLAY, capture.red, capture.green, capture.blue, 1F, 1F, pass);
            }
            finally
            {
                GpuModelCache.end(consumer);
            }
        }
    }

    /** Forgets every piece, as when leaving a world. */
    public static void clear()
    {
        PIECES.get().clear();
        CAPTURES.get().clear();
    }

    /** @return a velocity throwing a piece up and away from the centre it was part of */
    static Vec3 throwVelocity(Vec3 from, Vec3 centre, Vec3 carried, double up, double out, RandomSource random)
    {
        Vec3 away = from.subtract(centre).multiply(1D, 0D, 1D);
        away = away.lengthSqr() > 1.0E-4D ? away.normalize() : new Vec3(random.nextDouble() - 0.5D, 0D, random.nextDouble() - 0.5D).normalize();
        double spread = 0.6D + random.nextDouble() * 0.8D;
        return carried.add(away.scale(out * spread)).add((random.nextDouble() - 0.5D) * out * 0.5D, up * (0.7D + random.nextDouble() * 0.6D), (random.nextDouble() - 0.5D) * out * 0.5D);
    }

    /** @return a random spin rate, in radians per tick */
    static float randomSpin(RandomSource random, float scale)
    {
        return (0.08F + random.nextFloat() * 0.25F) * scale * (random.nextBoolean() ? 1F : -1F);
    }

    /** Clamps a world-space point the piece is thrown from, so a piece never leaves from inside the ground. */
    static Vec3 aboveGround(ClientLevel level, Vec3 point)
    {
        double ground = groundBelow(level, point);
        return Double.isFinite(ground) && point.y < ground + 0.1D ? new Vec3(point.x, ground + 0.1D, point.z) : point;
    }
}
