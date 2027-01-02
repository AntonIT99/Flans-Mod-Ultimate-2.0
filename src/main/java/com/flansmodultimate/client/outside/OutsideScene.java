package com.flansmodultimate.client.outside;

import com.flansmodultimate.api.client.outside.OutsideHaze;
import com.flansmodultimate.api.client.outside.OutsideOutlook;
import com.flansmodultimate.client.abilities.AbilityEffects;
import com.flansmodultimate.client.damage.DriveableDamageEffects;
import com.flansmodultimate.client.particle.ParticleHelper;
import com.flansmodultimate.client.particle.ParticleWind;
import com.flansmodultimate.client.render.LightmapPixels;
import com.flansmodultimate.client.render.effects.DeflectorEffects;
import com.flansmodultimate.client.render.effects.GuidanceWireRenderer;
import com.flansmodultimate.client.render.effects.InstantBulletRenderer;
import com.flansmodultimate.client.render.layer.LateArmorGlow;
import com.flansmodultimate.common.outside.EntityPlace;
import com.flansmodultimate.mixin.ClientPacketListenerAccessor;
import com.flansmodultimate.network.client.driveable.PacketDriveableDamage;
import com.flansmodultimate.platform.PlatformEvents;
import com.flansmodultimate.platform.client.ClientPlatform;
import com.flansmodultimate.platform.client.ParticlePlatform;
import com.flansmodultimate.platform.network.PacketRelay;
import com.flansmodultimate.util.FlansLog;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * The world around the ship whose rooms the player is in, which is another dimension than the one they stand in. The server passes on what
 * it sends the players out there, and the same code of the game and its mods takes it in, moves it and draws it: for as long as that runs,
 * the client is made to believe that the player stands outside, at the place in the hull that belongs to theirs in the rooms.
 *
 * <p>
 * Render thread only.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class OutsideScene
{
    /** Everything is drawn smaller and nearer by this, which looks the same and stays within the shortest view distance. */
    public static final float SCALE = 0.25F;
    /** Packets that may wait for the client to learn where the ship is. */
    private static final int MAX_WAITING = 20_000;

    /** The directions the light of the game comes from. */
    private static final Vector3f LIGHT = new Vector3f(0.2F, 1F, -0.7F).normalize();
    private static final Vector3f COUNTER_LIGHT = new Vector3f(-0.2F, 1F, 0.7F).normalize();
    private static final Vector3f NETHER_COUNTER_LIGHT = new Vector3f(-0.2F, -1F, 0.7F).normalize();

    private static final Queue<byte[]> WAITING = new ArrayDeque<>();

    /** Tells where the ship is, or null while there is nothing outside. */
    @Setter
    private static Supplier<OutsideOutlook> outlook = () -> null;
    /** What that said last. */
    @Nullable
    private static OutsideOutlook lastOutlook;
    @Nullable
    private static OutsideLevel level;
    @Nullable
    private static ParticleStock particles;
    @Nullable
    private static ClientPacketListener connection;
    /** Where the player looks from in the rooms while they are taken to be outside. */
    @Nullable
    private static CameraPose insidePose;
    /** Whether the client takes the world outside for the one the player is in. */
    @Getter
    private static boolean active;
    private static boolean failed;

    // What the server says

    public static void begin(ResourceLocation dimension, ResourceLocation dimensionType)
    {
        end();
        Minecraft minecraft = Minecraft.getInstance();
        connection = minecraft.getConnection();
        if (connection == null)
            return;
        Holder<DimensionType> type = connection.registryAccess().registryOrThrow(Registries.DIMENSION_TYPE).getHolder(ResourceKey.create(Registries.DIMENSION_TYPE, dimensionType)).orElse(null);
        if (type == null)
            return;
        level = new OutsideLevel(minecraft, connection, ResourceKey.create(Registries.DIMENSION, dimension), type);
        particles = ((ParticleStock.Holder) minecraft.particleEngine).flansmodultimateStock().emptyFor(level);
    }

    public static void receive(List<byte[]> packets)
    {
        if (level == null)
            return;
        WAITING.addAll(packets);
        if (WAITING.size() > MAX_WAITING)
            end();
    }

    public static void end()
    {
        OutsideLevel former = level;
        level = null;
        particles = null;
        lastOutlook = null;
        WAITING.clear();
        SceneLocal.forgetOutside();
        if (former == null)
            return;
        // What follows them, such as a sound, ends with them.
        List<Entity> entities = new ArrayList<>();
        former.entitiesForRendering().forEach(entities::add);
        entities.forEach(entity -> entity.setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK));
        PlatformEvents.unloadLevel(former);
    }

    // Standing outside

    /** Runs something as if the player were outside. Everything is as before afterwards. */
    public static void run(Runnable action)
    {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        ClientLevel rooms = minecraft.level;
        if (active)
        {
            action.run();
            return;
        }
        if (level == null || particles == null || lastOutlook == null || player == null || rooms == null || connection == null)
            return;

        Camera camera = minecraft.gameRenderer.getMainCamera();
        CameraPose inside = ((CameraMover) camera).flansmodultimatePose();
        Vec3 feet = player.position();
        ParticleStock own = ((ParticleStock.Holder) minecraft.particleEngine).flansmodultimateStock();
        insidePose = inside;
        active = true;
        try
        {
            minecraft.level = level;
            ((ClientPacketListenerAccessor) connection).flansmodultimateSetLevel(level);
            ((LevelSwitch) minecraft.levelRenderer).flansmodultimateSwitchLevel(level);
            ((ParticleStock.Holder) minecraft.particleEngine).flansmodultimateUse(particles);
            ((CameraMover) camera).flansmodultimateMoveTo(outside(inside, lastOutlook));
            // The ears and eyes of the player are what most effects ask for.
            ((EntityPlace) player).flansmodultimateStandIn(level, lastOutlook.toOutside(feet.add(0D, player.getEyeHeight(), 0D)).subtract(0D, player.getEyeHeight(), 0D));
            action.run();
        }
        finally
        {
            minecraft.level = rooms;
            ((ClientPacketListenerAccessor) connection).flansmodultimateSetLevel(rooms);
            ((LevelSwitch) minecraft.levelRenderer).flansmodultimateSwitchLevel(rooms);
            ((ParticleStock.Holder) minecraft.particleEngine).flansmodultimateUse(own);
            ((CameraMover) camera).flansmodultimateMoveTo(inside);
            ((EntityPlace) player).flansmodultimateStandIn(rooms, feet);
            active = false;
            insidePose = null;
        }
    }

    private static CameraPose outside(CameraPose inside, OutsideOutlook ship)
    {
        Quaternionf back = new Quaternionf(ship.attitude()).conjugate();
        Vector3f look = back.transform(Vec3.directionFromRotation(inside.pitch(), inside.yaw()).toVector3f());
        float pitch = (float) -Math.toDegrees(Math.asin(Mth.clamp(look.y, -1F, 1F)));
        float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
        return new CameraPose(ship.toOutside(inside.position()), new Quaternionf(back).mul(inside.rotation()), pitch, yaw);
    }

    /** At the end of every client tick. */
    public static void tick()
    {
        Minecraft minecraft = Minecraft.getInstance();
        if (level == null || minecraft.isPaused())
            return;
        if (minecraft.level == null || minecraft.player == null || connection != minecraft.getConnection())
        {
            end();
            return;
        }
        OutsideOutlook now = outlook.get();
        if (now != null)
            lastOutlook = now;
        if (lastOutlook == null)
            return;
        long gameTime = minecraft.level.getGameTime();
        run(() -> tickOutside(level, lastOutlook, gameTime));
        ParticleWind.tick();
    }

    private static void tickOutside(OutsideLevel world, OutsideOutlook ship, long gameTime)
    {
        world.setGameTime(gameTime);
        world.setDayTime(ship.dayTime());
        world.setRainLevel(ship.rain());
        world.setThunderLevel(ship.thunder());
        if (world.getSkyFlashTime() > 0)
            world.setSkyFlashTime(world.getSkyFlashTime() - 1);
        for (byte[] packet = WAITING.poll(); packet != null && level == world; packet = WAITING.poll())
            take(packet);
        PacketDriveableDamage.applyPending(world);
        List<Entity> entities = new ArrayList<>();
        world.entitiesForRendering().forEach(entities::add);
        for (Entity entity : entities)
        {
            if (!entity.isRemoved() && !entity.isPassenger())
                tick(world, entity);
        }
        ParticleHelper.tick();
        Minecraft.getInstance().particleEngine.tick();
        DriveableDamageEffects.tickClient();
        InstantBulletRenderer.updateAllTrails();
        GuidanceWireRenderer.tick(world);
        DeflectorEffects.tick();
        AbilityEffects.tick();
    }

    /** One broken thing out there is no reason to end the game. */
    private static void tick(OutsideLevel world, Entity entity)
    {
        try
        {
            world.tickNonPassenger(entity);
        }
        catch (RuntimeException exception)
        {
            warn("An entity outside the ship could not be moved", exception);
            world.removeEntity(entity.getId(), Entity.RemovalReason.DISCARDED);
        }
    }

    private static void take(byte[] packet)
    {
        try
        {
            if (connection != null)
                PacketRelay.handle(packet, connection, connection.registryAccess());
        }
        catch (RuntimeException exception)
        {
            warn("A packet about the world outside the ship could not be used", exception);
        }
    }

    private static void warn(String message, RuntimeException exception)
    {
        if (!failed)
            FlansLog.log.warn(message, exception);
        failed = true;
    }

    // Light and sound

    /** Lights the sky outside up, as lightning does. */
    public static void flash(int ticks)
    {
        if (level != null)
            level.setSkyFlashTime(Math.max(level.getSkyFlashTime(), ticks));
    }

    /** @return the ticks for which lightning still lights the sky outside up, or none for players who do not want to see that */
    public static float skyFlash()
    {
        return level == null || Boolean.TRUE.equals(Minecraft.getInstance().options.hideLightningFlash().get()) ? 0F : Math.max(0F, level.getSkyFlashTime() - ClientPlatform.partialTick());
    }

    /** @return whether there is a world outside right now */
    static boolean isOpen()
    {
        return level != null;
    }

    /**
     * @param distance
     *            multiplies how far away it is
     * @return where somebody in the rooms hears something outside
     */
    static Vec3 heardAt(Vec3 place, double distance)
    {
        CameraPose inside = insidePose;
        Vec3 ears = inside == null ? Minecraft.getInstance().gameRenderer.getMainCamera().getPosition() : inside.position();
        return lastOutlook == null ? ears : ears.add(lastOutlook.toRooms(place.subtract(lastOutlook.toOutside(ears))).scale(distance));
    }

    // Drawing

    /** @return whether there is anything of that kind to draw */
    public static boolean shows(Predicate<Entity> which)
    {
        if (level == null)
            return false;
        for (Entity entity : level.entitiesForRendering())
        {
            if (which.test(entity))
                return true;
        }
        return false;
    }

    /**
     * Draws the entities outside behind everything in the rooms, by the depth of what is already there. Uses the state of the render system
     * freely.
     *
     * @param view
     *            turns directions of the rooms into those of the screen
     * @param which
     *            leaves out entities
     * @param effects
     *            whether to draw particles and the like too
     */
    public static void draw(Matrix4f view, OutsideHaze haze, Predicate<Entity> which, boolean effects)
    {
        OutsideOutlook now = outlook.get();
        if (level == null || now == null)
            return;
        lastOutlook = now;
        Minecraft minecraft = Minecraft.getInstance();
        float partialTick = ClientPlatform.partialTick();
        LightTexture lightmap = minecraft.gameRenderer.lightTexture();
        float fogStart = RenderSystem.getShaderFogStart();
        float fogEnd = RenderSystem.getShaderFogEnd();
        float[] fogColor = RenderSystem.getShaderFogColor().clone();
        boolean panorama = minecraft.gameRenderer.isPanoramicMode();
        try
        {
            // Without this, fabulous graphics would put lightning and the like on a layer that is cleared before the world is drawn.
            minecraft.gameRenderer.setPanoramicMode(true);
            run(() -> drawOutside(level, now, view, haze, which, effects, partialTick));
        }
        finally
        {
            minecraft.gameRenderer.setPanoramicMode(panorama);
            RenderSystem.setShaderFogStart(fogStart);
            RenderSystem.setShaderFogEnd(fogEnd);
            RenderSystem.setShaderFogColor(fogColor[0], fogColor[1], fogColor[2], fogColor[3]);
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            light(lightmap, partialTick);
            EntityRenderDispatcher dispatcher = minecraft.getEntityRenderDispatcher();
            dispatcher.setRenderShadow(true);
            if (minecraft.level != null)
                dispatcher.prepare(minecraft.level, minecraft.gameRenderer.getMainCamera(), minecraft.crosshairPickEntity);
        }
    }

    // The game itself has no entity under the crosshair most of the time.
    @SuppressWarnings("java:S4449")
    private static void drawOutside(OutsideLevel world, OutsideOutlook ship, Matrix4f view, OutsideHaze haze, Predicate<Entity> which, boolean effects, float partialTick)
    {
        Minecraft minecraft = Minecraft.getInstance();
        Camera camera = minecraft.gameRenderer.getMainCamera();
        Vec3 eye = camera.getPosition();
        PoseStack pose = new PoseStack();
        pose.last().pose().set(view).scale(SCALE).rotate(ship.attitude());
        pose.last().normal().set(new Matrix3f(view).rotate(ship.attitude()));
        Frustum frustum = new Frustum(pose.last().pose(), RenderSystem.getProjectionMatrix());
        frustum.prepare(eye.x, eye.y, eye.z);

        light(minecraft.gameRenderer.lightTexture(), partialTick);
        setLights(world, pose.last().normal());
        RenderSystem.setShaderFogStart(haze.start() * SCALE);
        RenderSystem.setShaderFogEnd(haze.end() * SCALE);
        RenderSystem.setShaderFogColor((float) haze.color().x, (float) haze.color().y, (float) haze.color().z);
        useWorldState();

        EntityRenderDispatcher dispatcher = minecraft.getEntityRenderDispatcher();
        dispatcher.prepare(world, camera, null);
        // There is no ground to throw one on.
        dispatcher.setRenderShadow(false);
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        for (Entity entity : world.entitiesForRendering())
        {
            if (which.test(entity) && isInView(dispatcher, entity, frustum, eye))
                draw(dispatcher, entity, eye, partialTick, pose, buffers);
        }
        buffers.endBatch();
        if (effects)
            DriveableDamageEffects.render(pose, camera, partialTick);
        LateArmorGlow.drawAfterEntities();
        LateArmorGlow.drawAfterWater();
        if (effects)
        {
            useWorldState();
            ParticlePlatform.render(pose, minecraft.gameRenderer.lightTexture(), camera, partialTick, frustum);
            useWorldState();
            InstantBulletRenderer.renderAllTrails(pose, buffers, partialTick, camera);
            DeflectorEffects.render(pose, buffers, camera, partialTick);
            GuidanceWireRenderer.render(pose, buffers, camera, partialTick);
            buffers.endBatch();
            AbilityEffects.render(pose, buffers, camera, partialTick);
            buffers.endBatch();
        }
    }

    /**
     * Sodium and its relatives also leave out entities in parts of the world that the camera cannot see, but they know only the world of the
     * rooms. So what the game itself would draw is drawn in any case.
     */
    private static boolean isInView(EntityRenderDispatcher dispatcher, Entity entity, Frustum frustum, Vec3 eye)
    {
        return dispatcher.shouldRender(entity, frustum, eye.x, eye.y, eye.z)
            || entity.shouldRender(eye.x, eye.y, eye.z) && (entity.noCulling || frustum.isVisible(entity.getBoundingBoxForCulling().inflate(0.5D)));
    }

    private static void draw(EntityRenderDispatcher dispatcher, Entity entity, Vec3 eye, float partialTick, PoseStack pose, MultiBufferSource buffers)
    {
        if (entity.tickCount == 0)
        {
            entity.xOld = entity.getX();
            entity.yOld = entity.getY();
            entity.zOld = entity.getZ();
        }
        double x = Mth.lerp(partialTick, entity.xOld, entity.getX()) - eye.x;
        double y = Mth.lerp(partialTick, entity.yOld, entity.getY()) - eye.y;
        double z = Mth.lerp(partialTick, entity.zOld, entity.getZ()) - eye.z;
        dispatcher.render(entity, x, y, z, Mth.lerp(partialTick, entity.yRotO, entity.getYRot()), partialTick, pose, buffers, dispatcher.getPackedLightCoords(entity, partialTick));
    }

    /** What the game draws a world with. */
    private static void useWorldState()
    {
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
    }

    /** Works out the light of the world the client is in right now. */
    private static void light(LightTexture lightmap, float partialTick)
    {
        ((LightmapPixels) lightmap).flansmodultimateOutdate();
        lightmap.updateLightTexture(partialTick);
    }

    private static void setLights(ClientLevel world, Matrix3f turn)
    {
        boolean nether = world.effects().constantAmbientLight();
        RenderSystem.setShaderLights(turn.transform(new Vector3f(LIGHT)).normalize(), turn.transform(new Vector3f(nether ? NETHER_COUNTER_LIGHT : COUNTER_LIGHT)).normalize());
    }
}
