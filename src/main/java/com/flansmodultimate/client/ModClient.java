package com.flansmodultimate.client;

import com.flansmod.client.model.*;
import com.flansmodultimate.api.equipment.IMechaEquipment;
import com.flansmodultimate.client.abilities.AbilityEffects;
import com.flansmodultimate.client.debug.DebugColor;
import com.flansmodultimate.client.debug.DebugHelper;
import com.flansmodultimate.client.input.KeyInputHandler;
import com.flansmodultimate.client.input.MouseInputHandler;
import com.flansmodultimate.client.jetpack.JetpackClient;
import com.flansmodultimate.client.model.ModelCache;
import com.flansmodultimate.client.render.effects.FirstPersonGunEffects;
import com.flansmodultimate.client.render.effects.InstantBulletRenderer;
import com.flansmodultimate.client.render.hud.*;
import com.flansmodultimate.client.render.item.GunItemRenderer;
import com.flansmodultimate.client.render.light.ColouredLights;
import com.flansmodultimate.client.render.texture.PackTextures;
import com.flansmodultimate.client.sound.SoundHelper;
import com.flansmodultimate.client.teams.ArenaGuideState;
import com.flansmodultimate.client.tutorial.TutorialClient;
import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.driveables.EnumWeaponType;
import com.flansmodultimate.common.entity.*;
import com.flansmodultimate.common.guns.BowDraw;
import com.flansmodultimate.common.guns.GuardPose;
import com.flansmodultimate.common.guns.GunRecoil;
import com.flansmodultimate.common.guns.GunSoundPermissions.Kind;
import com.flansmodultimate.common.guns.ViewRecoil;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.types.*;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.server.gun.PacketGunScopedState;
import com.flansmodultimate.platform.client.ArmPosePlatform;
import com.flansmodultimate.platform.client.ClientPlatform;
import lombok.*;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.client.*;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

import it.unimi.dsi.fastutil.longs.*;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class ModClient
{
    public static final ThreadLocal<LivingEntity> entityRenderContext = new ThreadLocal<>();

    public static final HumanoidModel.ArmPose bothArmsAim = ArmPosePlatform.bothArmsAim();
    public static final HumanoidModel.ArmPose oneArmAim = ArmPosePlatform.oneArmAim();
    public static final HumanoidModel.ArmPose oneArmThrow = ArmPosePlatform.oneArmThrow();
    public static final HumanoidModel.ArmPose bowSupport = ArmPosePlatform.bowSupport();
    public static final HumanoidModel.ArmPose guard = ArmPosePlatform.guard();
    public static final HumanoidModel.ArmPose guardSupport = ArmPosePlatform.guardSupport();

    /**
     * Arm transform of {@link #bothArmsAim}: both arms straight forward, independent of head pitch.
     * The server-side hitbox pose {@code PlayerSnapshot.ArmPose.BOTH_AIM} mirrors it.
     */
    // Signature of IArmPoseTransformer, which the pose is registered as.
    @SuppressWarnings("java:S1172")
    public static void poseBothArmsAim(HumanoidModel<?> model, LivingEntity entity, HumanoidArm arm)
    {
        model.rightArm.xRot = -Mth.PI / 2F;
        model.rightArm.yRot = -0.05F;
        model.rightArm.zRot = 0F;
        model.leftArm.xRot = -Mth.PI / 2F;
        model.leftArm.yRot = 0.05F;
        model.leftArm.zRot = 0F;
    }

    /**
     * Arm transform of {@link #oneArmAim}: the holding arm of the vanilla bow pose, following the head, without
     * the other arm reaching across. The server-side hitbox pose {@code PlayerSnapshot.ArmPose.ONE_AIM} mirrors it.
     */
    // Signature of IArmPoseTransformer, which the pose is registered as.
    @SuppressWarnings("java:S1172")
    public static void poseOneArmAim(HumanoidModel<?> model, LivingEntity entity, HumanoidArm arm)
    {
        ModelPart part = arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        float side = arm == HumanoidArm.RIGHT ? 1F : -1F;
        part.yRot = -side * 0.1F + model.head.yRot;
        part.xRot = -Mth.PI / 2F + model.head.xRot;
    }

    /**
     * Arm transform of {@link #oneArmThrow}: the vanilla spear charge of the throwing arm. Vanilla poses only
     * the arm of an item in use, so this also applies the gun pose of the other arm, which would otherwise
     * drop. The server-side hitbox pose {@code PlayerSnapshot.ArmPose.THROW} mirrors it.
     */
    public static void poseOneArmThrow(HumanoidModel<?> model, LivingEntity entity, HumanoidArm arm)
    {
        ModelPart part = arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        float swing = part.xRot;
        HumanoidArm otherArm = arm.getOpposite();
        HumanoidModel.ArmPose otherPose = otherArm == HumanoidArm.RIGHT ? model.rightArmPose : model.leftArmPose;
        if (otherPose == oneArmAim)
            poseOneArmAim(model, entity, otherArm);
        else if (otherPose == bothArmsAim)
            poseBothArmsAim(model, entity, otherArm);
        else if (otherPose == bowSupport)
            poseBowSupport(model, entity, otherArm);
        part.xRot = swing * 0.5F - Mth.PI;
        part.yRot = 0F;
    }

    /**
     * Arm transform of {@link #guard}: the arm holds a blocking weapon across the chest. The server-side hitbox pose
     * {@code PlayerSnapshot.ArmPose.GUARD} mirrors it.
     */
    // Signature of IArmPoseTransformer, which the pose is registered as.
    @SuppressWarnings("java:S1172")
    public static void poseGuard(HumanoidModel<?> model, LivingEntity entity, HumanoidArm arm)
    {
        poseGuardArm(model, arm, false);
    }

    /**
     * Arm transform of {@link #guardSupport}: the free arm reaches for the grip of the blocking weapon. The server-side
     * hitbox pose {@code PlayerSnapshot.ArmPose.GUARD_SUPPORT} mirrors it.
     */
    // Signature of IArmPoseTransformer, which the pose is registered as.
    @SuppressWarnings("java:S1172")
    public static void poseGuardSupport(HumanoidModel<?> model, LivingEntity entity, HumanoidArm arm)
    {
        poseGuardArm(model, arm, true);
    }

    private static void poseGuardArm(HumanoidModel<?> model, HumanoidArm arm, boolean supporting)
    {
        ModelPart part = arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        part.xRot = GuardPose.armPitch(model.head.xRot, supporting);
        part.yRot = GuardPose.armYaw(model.head.yRot, arm == HumanoidArm.RIGHT ? 1F : -1F, supporting);
    }

    /**
     * Arm transform of {@link #bowSupport}: the free arm of the vanilla bow pose, reaching across towards
     * where the head looks. The server-side hitbox pose {@code PlayerSnapshot.ArmPose.SUPPORT} mirrors it.
     */
    // Signature of IArmPoseTransformer, which the pose is registered as.
    @SuppressWarnings("java:S1172")
    public static void poseBowSupport(HumanoidModel<?> model, LivingEntity entity, HumanoidArm arm)
    {
        ModelPart part = arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        float side = arm == HumanoidArm.RIGHT ? 1F : -1F;
        part.yRot = -side * 0.5F + model.head.yRot;
        part.xRot = -Mth.PI / 2F + model.head.xRot;
    }

    @Getter
    private static boolean isDebug;

    // Plane / Vehicle control handling
    /** Whether the player is in mouse control mode */
    private static boolean controlModeMouse = true;
    /** A delayer on the mouse control switch */
    private static int controlModeSwitchTimer = 20;

    /** The delay between switching slots */
    @Getter @Setter
    private static float switchTime;
    private static boolean isShooting;

    // Recoil variables
    /** Fancy Recoil System */
    @Getter
    private static final GunRecoil playerRecoil = new GunRecoil();
    /** The recoil applied to the player view by shooting */
    private static final ViewRecoil viewRecoil = new ViewRecoil();

    // tick impulses computed by recoil logic (degrees)
    private static float impulsePitch;
    private static float impulseYaw;
    // accumulator that will be drained across render frames (degrees)
    private static float pendingPitch;
    private static float pendingYaw;
    // tuning: higher = snappier (less “floaty”), lower = smoother
    private static final float RECOIL_SMOOTH_PER_SECOND = 35.0F;
    // deadzone to kill micro jitter
    private static final float DEADZONE = 0.0015f;
    /** Share by which a fully drawn bow narrows the view */
    private static final double BOW_DRAW_ZOOM = 0.12D;

    @Getter @Setter
    private static int lastBulletReload;
    @Getter @Setter
    private static int shotState = -1;

    // Scope variables
    /** A delayer on the scope button to avoid repeat presses */
    private static int scopeTime;
    /** The scope that is currently being looked down */
    @Getter
    private static IScope currentScope;
    /** The hand of the gun being looked down, kept after unscoping so that gun also plays the transition out */
    private static InteractionHand scopeHand = InteractionHand.MAIN_HAND;
    /** The transition variable for zooming in / out with a smoother. 0 = unscoped, 1 = scoped */
    @Getter
    private static float zoomProgress;
    @Getter
    private static float lastZoomProgress;
    /** The zoom level of the last scope used for transitioning out of being scoped, even after the scope is forgotten */
    private static float lastZoomLevel = 1F;
    private static float lastFOVZoomLevel = 1F;
    /** The player's mouse sensitivity setting, as it was before being hacked by my mod */
    private static double originalMouseSensitivity = 0.5;
    /** The original CameraType */
    private static CameraType originalCameraType = CameraType.FIRST_PERSON;
    private static boolean changedCameraEntity;
    /** Whether the driver wants the camera to follow the shells their driveable fires, from the Labjac fork's magic artillery view. */
    private static boolean shellCameraEnabled;
    /** The camera type to go back to once a followed shell is gone, or null when the shell camera did not change it. */
    @Nullable
    private static CameraType shellCameraRestoreType;

    /** Hit marker state, set from the server via PacketHitMarker */
    @Getter @Setter
    private static int hitMarkerTime;
    @Getter @Setter
    private static boolean hitMarkerHeadshot;
    @Getter @Setter
    private static float hitMarkerPenAmount = 1F;
    @Getter @Setter
    private static boolean hitMarkerExplosion;

    /** Remaining ticks of the wounded blood flash overlay */
    @Getter
    private static int woundedTime;
    /** Ticks the blood flash overlay lasts after the player stops being hurt */
    public static final int WOUNDED_FLASH_TICKS = 40;

    /** Flashbang state, set from the server via PacketFlashBang */
    @Getter
    private static boolean isInFlash;
    /** Remaining ticks of the flashbang overlay */
    @Getter
    private static int flashTime;
    /** Length of the flash currently running, used to fade it back out */
    @Getter
    private static int flashDuration;

    /** Blinds the player for the given number of ticks, restarting a flash that is already running. */
    public static void startFlash(int ticks)
    {
        if (ticks <= 0)
            return;
        isInFlash = true;
        flashTime = ticks;
        flashDuration = ticks;
    }

    /** Lighting */
    private static final DynamicLightUpdates dynamicLights = new DynamicLightUpdates();
    /** Whether a weapon with {@code HeldLight} was near at the last light refresh */
    private static boolean heldLights;
    private static ClientLevel lightingLevel;
    /** Immutable-after-publication lookup read by the render/light threads. */
    private static final AtomicReference<Long2ByteMap> forceDarkSkyLight = new AtomicReference<>(Long2ByteMaps.EMPTY_MAP);

    // Gun animations
    /** Gun animation variables for each entity holding a gun. Currently only applicable to the player */
    private static final HashMap<LivingEntity, GunAnimations> gunAnimationsRight = new HashMap<>();
    private static final HashMap<LivingEntity, GunAnimations> gunAnimationsLeft = new HashMap<>();

    public static void setDebug(boolean value)
    {
        isDebug = value;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null)
            mc.gui.getChat().addMessage(Component.literal("[Flan's Mod Ultimate] Debug Mode " + (isDebug ? "On" : "Off")).withStyle(ChatFormatting.RED));
    }

    /** @return the driveable the player rides whose type has the shell camera, or null */
    @Nullable
    private static Driveable shellCameraDriveable(LocalPlayer player)
    {
        Driveable driveable = player.getVehicle() instanceof Seat seat ? seat.getDriveable() : null;
        return driveable != null && driveable.getConfigType() != null && driveable.getConfigType().isMagicArtilleryMode() ? driveable : null;
    }

    /** Switches the shell camera of the player's driveable on or off. @return whether it is now on, or null when the driveable has none */
    @Nullable
    public static Boolean toggleShellCamera(LocalPlayer player)
    {
        if (shellCameraDriveable(player) == null)
            return null;
        shellCameraEnabled = !shellCameraEnabled;
        return shellCameraEnabled;
    }

    /** While the shell camera is on, follows the newest shell, missile or bomb fired from the player's driveable, in third person. */
    private static void updateShellCamera(Minecraft mc, LocalPlayer player)
    {
        Driveable driveable = shellCameraDriveable(player);
        if (driveable == null)
        {
            shellCameraEnabled = false;
            return;
        }
        if (!shellCameraEnabled || mc.getCameraEntity() != player)
            return;
        Bullet newest = null;
        for (Bullet bullet : player.level().getEntitiesOfClass(Bullet.class, driveable.getBoundingBox().inflate(200D, 500D, 200D), bullet -> isShellCameraRound(bullet, driveable)))
        {
            if (newest == null || bullet.tickCount < newest.tickCount)
                newest = bullet;
        }
        if (newest == null)
            return;
        mc.setCameraEntity(newest);
        changedCameraEntity = true;
        shellCameraRestoreType = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
    }

    private static boolean isShellCameraRound(Bullet bullet, Driveable driveable)
    {
        if (!bullet.isAlive() || bullet.getConfigType() == null || bullet.getFiredShot() == null)
            return false;
        EnumWeaponType weapon = bullet.getConfigType().getWeaponType();
        if (weapon != EnumWeaponType.SHELL && weapon != EnumWeaponType.MISSILE && weapon != EnumWeaponType.BOMB)
            return false;
        return bullet.getFiredShot().getAttacker().map(attacker -> attacker.getRootVehicle() == driveable).orElse(false);
    }

    /** Moves the camera onto a TV-guided round the local player just fired from a driveable seat. */
    public static void viewFromProjectile(Entity projectile, @Nullable Entity owner)
    {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || owner != player || !(player.getVehicle() instanceof Seat) || mc.getCameraEntity() != player || !projectile.isAlive())
            return;
        mc.setCameraEntity(projectile);
        changedCameraEntity = true;
    }

    public static boolean isMouseControlEnabled()
    {
        return controlModeMouse;
    }

    /** Switches between the virtual mouse flight stick and keyboard/free-look controls. */
    public static boolean tryToggleDriveableControlMode(LocalPlayer player, Driveable driveable)
    {
        if (!(driveable instanceof Plane) || controlModeSwitchTimer > 0)
            return false;

        controlModeMouse = !controlModeMouse;
        controlModeSwitchTimer = 10;
        MouseInputHandler.resetFlightControls();
        if (player.getVehicle() instanceof Seat seat)
            seat.resetClientAim();
        player.setYRot(driveable.getYaw());
        player.setXRot(driveable.getPitch());
        player.displayClientMessage(Component.translatable(controlModeMouse ? "message.flansmodultimate.driveable_control.mouse" : "message.flansmodultimate.driveable_control.keyboard"), true);
        return true;
    }

    @NotNull
    public static GunAnimations getGunAnimations(LivingEntity living, InteractionHand hand)
    {
        Map<LivingEntity, GunAnimations> map = (hand == InteractionHand.OFF_HAND) ? gunAnimationsLeft : gunAnimationsRight;
        return map.computeIfAbsent(living, k -> new GunAnimations());
    }

    @NotNull
    public static GunAnimations getGunAnimations(ItemDisplayContext context)
    {
        LivingEntity living;
        if (context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND || context == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND)
            living = Minecraft.getInstance().player;
        else
            living = entityRenderContext.get();

        if (living == null)
            return new GunAnimations();

        GunAnimations animations = null;

        if (context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND)
        {
            if (gunAnimationsLeft.containsKey(living))
                animations = gunAnimationsLeft.get(living);
            else
            {
                animations = new GunAnimations();
                gunAnimationsLeft.put(living, animations);
            }
        }
        else if (context == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND)
        {
            if (gunAnimationsRight.containsKey(living))
                animations = gunAnimationsRight.get(living);
            else
            {
                animations = new GunAnimations();
                gunAnimationsRight.put(living, animations);
            }
        }

        return Objects.requireNonNullElse(animations, new GunAnimations());
    }

    public static void updateScope(@Nullable IScope desiredScope, ItemStack gunStack, GunItem gunItem, InteractionHand hand)
    {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        Options opts = mc.options;

        if (scopeTime > 0 || player == null || mc.screen != null || currentScope == desiredScope)
            return;

        if (!canUseScope(player, hand))
            return;

        if (currentScope == null && desiredScope != null)
        {
            // entering scope
            currentScope = desiredScope;
            scopeHand = hand;
            lastZoomLevel = gunItem.hasVariableZoom(gunStack) ? gunItem.getCurrentVariableZoom(gunStack) : desiredScope.getZoomFactor();
            lastFOVZoomLevel = desiredScope.getFovFactor();

            // save originals
            originalMouseSensitivity = opts.sensitivity().get();
            originalCameraType = opts.getCameraType();

            // adjust sensitivity by sqrt(zoom)
            double newSensitivity = originalMouseSensitivity / Math.sqrt(Math.max(0.01F, lastZoomLevel));
            opts.sensitivity().set(newSensitivity);

            // force first-person while scoped
            opts.setCameraType(CameraType.FIRST_PERSON);

            // The server applies the gun's ADS spread itself, per shot, from this state
            PacketHandler.sendToServer(new PacketGunScopedState(true));
        }
        else
        {
            // exiting scope
            currentScope = null;

            // restore
            opts.sensitivity().set(originalMouseSensitivity);
            opts.setCameraType(originalCameraType);

            PacketHandler.sendToServer(new PacketGunScopedState(false));
        }
        scopeTime = 10;
    }

    public static void tick()
    {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;

        if (player == null || level == null)
        {
            VehicleOpticsClient.reset();
            TutorialClient.stop();
            ArenaGuideState.clear();
            return;
        }

        VehicleOpticsClient.tick();

        PlayerData data = PlayerData.getInstance(player);

        updateFlashlights(level);
        InstantBulletRenderer.updateAllTrails();
        KillMessageFeed.tick();
        updateTimers();
        updateWoundedFlash(player);

        isShooting = data.isShooting(InteractionHand.MAIN_HAND) || data.isShooting(InteractionHand.OFF_HAND);

        updateRecoil(player);
        updateGunAnimations();
        FirstPersonGunEffects.tick(player);
        updateScopeState(mc, player);
        updateZoom();
        updateSprintTransition(player, InteractionHand.MAIN_HAND);
        updateSprintTransition(player, InteractionHand.OFF_HAND);
        playGunItemSounds(player, InteractionHand.MAIN_HAND);
        playGunItemSounds(player, InteractionHand.OFF_HAND);
        JetpackClient.tickEffects(level);
        SoundHelper.tickClient();

        // A TV-guided round's view ends with the round, or once its operator leaves the seat they fired from.
        if (changedCameraEntity && (mc.getCameraEntity() == null || !mc.getCameraEntity().isAlive() || !(player.getVehicle() instanceof Seat)))
        {
            mc.setCameraEntity(player);
            changedCameraEntity = false;
            if (shellCameraRestoreType != null)
                mc.options.setCameraType(shellCameraRestoreType);
            shellCameraRestoreType = null;
        }
        updateShellCamera(mc, player);
        RemoteDroneClient.tick(mc);

        MouseInputHandler.beginTick(player);
        double dx = Minecraft.getInstance().mouseHandler.getXVelocity();
        double dy = Minecraft.getInstance().mouseHandler.getYVelocity();

        // Only handle if the velocity vector is not too small
        if (dx * dx + dy * dy > 0.001)
            MouseInputHandler.handleMouseMove(dx, dy);
        KeyInputHandler.checkKeys();
        TutorialClient.tick(player);
        updateMountedPlayerView(player);
        MouseInputHandler.endTick(player);

        DebugHelper.getActiveDebugEntities().forEach(DebugColor::tick);
    }

    private static void updateMountedPlayerView(LocalPlayer player)
    {
        Driveable driveable = KeyInputHandler.resolveDriveable(player);
        if (driveable == null || !(player.getVehicle() instanceof Seat seat))
            return;

        boolean fixedPlaneView = MountedCameraView.isViewLockedToDriveable(driveable, seat);
        float wrappedYaw = fixedPlaneView ? seat.getMountedForwardYaw() : seat.getMountedViewYaw();
        // Keep the equivalent angle nearest to the player's current rotation.
        // Assigning the wrapped value directly creates a 358-degree interpolation
        // jump whenever the mounted camera crosses from +180 to -180 degrees.
        float yaw = player.getYRot() + Mth.wrapDegrees(wrappedYaw - player.getYRot());
        float pitch = fixedPlaneView ? Mth.clamp(driveable.getEntityFacingPitch(), -89.9F, 89.9F) : seat.getMountedViewPitch();
        player.setYRot(yaw);
        player.setXRot(pitch);
        player.yHeadRot += Mth.wrapDegrees(yaw - player.yHeadRot);
        if (driveable instanceof Plane)
        {
            // Keep the torso planted in the cockpit while allowing natural
            // free-look. Past this angle the torso follows enough to prevent
            // the head from twisting unrealistically through the body. The
            // twist is measured on the seat's own aim, because the world yaw
            // the composed view lands on says nothing about how far the pilot
            // turned inside a banked cockpit.
            float aimYaw = fixedPlaneView ? 0F : Mth.wrapDegrees(seat.getViewAimYaw());
            float torsoAimYaw = aimYaw - Mth.clamp(aimYaw, -75F, 75F);
            float bodyTarget = driveable.getMountedViewAngles(torsoAimYaw, 0F).yaw();
            player.yBodyRot += Mth.wrapDegrees(bodyTarget - player.yBodyRot);
        }
        else
        {
            player.yBodyRot += Mth.wrapDegrees(yaw - player.yBodyRot);
        }
    }

    /** Handle flashlight block light override */
    private static void updateFlashlights(ClientLevel level)
    {
        if (lightingLevel != level)
        {
            clearTransientLighting();
            lightingLevel = level;
        }
        // A light in a hand moves with every step, so it is refreshed more often
        if (!dynamicLights.tick((hasFancyGraphics() ? 10 : 20) / (heldLights ? 3 : 1)))
            return;

        Long2ByteOpenHashMap requested = new Long2ByteOpenHashMap();
        if (!ColouredLights.isActive())
            handlePlayerFlashlights(level, requested);
        Long2ByteOpenHashMap darkSkyLight = new Long2ByteOpenHashMap();
        handleDynamicEntityLights(level, requested, darkSkyLight);
        dynamicLights.apply(requested, new DynamicLightUpdates.Access()
        {
            @Override
            public int lightAt(long position)
            {
                BlockPos pos = BlockPos.of(position);
                if (!level.hasChunkAt(pos))
                    return -1;
                BlockState state = level.getBlockState(pos);
                if (state.isAir())
                    return 0;
                return state.is(Blocks.LIGHT) && state.getValue(LightBlock.LEVEL) > 0 ? state.getValue(LightBlock.LEVEL) : -1;
            }

            @Override
            public void setLight(long position, int light)
            {
                level.setBlock(BlockPos.of(position), light == 0 ? Blocks.AIR.defaultBlockState() : Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, light), Block.UPDATE_CLIENTS);
            }
        });
        forceDarkSkyLight.set(darkSkyLight.isEmpty() ? Long2ByteMaps.EMPTY_MAP : Long2ByteMaps.unmodifiable(darkSkyLight));
    }

    public static boolean hasFancyGraphics()
    {
        GraphicsStatus graphics = Minecraft.getInstance().options.graphicsMode().get();
        return graphics != GraphicsStatus.FAST;
    }

    /** Handle lights from player-held flashlights. */
    private static void handlePlayerFlashlights(ClientLevel level, Long2ByteMap requested)
    {
        for (Player player : level.players())
        {
            AttachmentType grip = getFlashlightGrip(player);
            if (grip != null)
                placeFlashlightLightsForPlayer(player, grip, requested);
        }
    }

    /** Handle lights from bullets, mechas and glowing weapons in the hands of players and mobs. */
    private static void handleDynamicEntityLights(ClientLevel level, Long2ByteMap requested, Long2ByteOpenHashMap darkSkyLight)
    {
        LocalPlayer localPlayer = Minecraft.getInstance().player;
        if (localPlayer == null)
            return;

        // Light that shows for less than a second has to be taken up quickly
        heldLights = AbilityEffects.isGlowing();
        AbilityEffects.lights((pos, light) -> DynamicLightUpdates.request(requested, pos.asLong(), light));
        double maxDistanceSq = 64D * 64D;
        for (Entity entity : level.entitiesForRendering())
        {
            if (entity.distanceToSqr(localPlayer) > maxDistanceSq)
                continue;

            if (entity instanceof LivingEntity living && !ColouredLights.isActive())
                handleHeldLight(living, requested);

            if (entity instanceof Shootable shootable)
                handleShootableLight(shootable, requested);
            else if (entity instanceof Mecha mecha)
                handleMechaLight(mecha, requested, darkSkyLight);
            else if (entity instanceof IMechaEquipment equipment)
            {
                DynamicLightUpdates.request(requested, entity.blockPosition().asLong(), equipment.flansmodultimateMechaLightLevel());
                if (equipment.flansmodultimateMechaForceDark())
                    addForceDarkOverrides(entity.blockPosition(), darkSkyLight);
            }
        }
    }

    /** The flashlight a player has switched on at the gun in their hand. */
    @Nullable
    public static AttachmentType getFlashlightGrip(Player player)
    {
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof GunItem itemGun))
            return null;

        GunType gunType = itemGun.getConfigType();
        AttachmentType grip = gunType.getGrip(stack);
        if (grip != null && grip.isFlashlight() && gunType.isAttachmentActive(stack, grip))
            return grip;

        return null;
    }

    private static void placeFlashlightLightsForPlayer(Player player, AttachmentType grip, Long2ByteMap requested)
    {
        for (int i = 0; i < 2; i++)
        {
            float partialTicks = 1.0F;
            double distance = grip.getFlashlightRange() / 2F * (i + 1);

            HitResult hit = player.pick(distance, partialTicks, false);
            if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK)
            {
                BlockPos targetPos = blockHit.getBlockPos().relative(blockHit.getDirection());
                DynamicLightUpdates.request(requested, targetPos.asLong(), 12);
            }
        }
    }

    private static void handleShootableLight(Shootable shootable, Long2ByteMap requested)
    {
        if (shootable.isRemoved() || !shootable.getConfigType().isHasDynamicLight() || ColouredLights.covers(shootable.getConfigType()))
            return;

        BlockPos pos = shootable.blockPosition();
        DynamicLightUpdates.request(requested, pos.asLong(), 15);
    }

    /** Light of weapons with {@code HeldLight}, at the height of the holder's hands. */
    private static void handleHeldLight(LivingEntity living, Long2ByteMap requested)
    {
        int light = 0;
        for (InteractionHand hand : InteractionHand.values())
        {
            ItemStack stack = living.getItemInHand(hand);
            if (stack.getItem() instanceof GunItem gunItem && !gunItem.getConfigType().isPoweredOff(stack))
                light = Math.max(light, gunItem.getConfigType().getBladeEffects(stack).heldLight());
        }
        if (light == 0 || living.isSpectator())
            return;
        heldLights = true;
        DynamicLightUpdates.request(requested, BlockPos.containing(living.getX(), living.getY() + living.getBbHeight() * 0.6D, living.getZ()).asLong(), light);
    }

    private static void handleMechaLight(Mecha mecha, Long2ByteMap requested, Long2ByteOpenHashMap darkSkyLight)
    {
        BlockPos mechaPos = mecha.blockPosition();

        // Mecha light
        int mechaLight = mecha.lightLevel();
        if (mechaLight > 0)
            // The light engine combines ambient sources; sampling our previous light here
            // would keep a formerly brighter source alive after it moves away.
            DynamicLightUpdates.request(requested, mechaPos.asLong(), mechaLight);

        if (mecha.forceDark())
            addForceDarkOverrides(mechaPos, darkSkyLight);
    }

    // An existing entry is also lowered, which computeIfAbsent cannot express.
    @SuppressWarnings("java:S3824")
    private static void addForceDarkOverrides(BlockPos center, Long2ByteOpenHashMap overrides)
    {
        for (int i = -3; i <= 3; i++)
        {
            for (int j = -3; j <= 3; j++)
            {
                for (int k = -3; k <= 3; k++)
                {
                    BlockPos pos = center.offset(i, j, k);
                    byte light = (byte) Mth.clamp(Math.abs(i) + Math.abs(j) + Math.abs(k), 0, 15);
                    long key = pos.asLong();
                    if (!overrides.containsKey(key) || light < overrides.get(key))
                        overrides.put(key, light);
                }
            }
        }
    }

    /** Called by the client-only light-engine mixin for sky-light samples. */
    public static int applyForceDarkSkyLight(BlockPos pos, int vanillaLight)
    {
        Long2ByteMap overrides = forceDarkSkyLight.get();
        long key = pos.asLong();
        return overrides.containsKey(key) ? Math.min(vanillaLight, Byte.toUnsignedInt(overrides.get(key))) : vanillaLight;
    }

    public static void clearTransientLighting()
    {
        forceDarkSkyLight.set(Long2ByteMaps.EMPTY_MAP);
        dynamicLights.reset();
        lightingLevel = null;
    }

    /** Refreshes the blood flash timer while the player is taking damage, then lets it fade out. */
    private static void updateWoundedFlash(LocalPlayer player)
    {
        if (player.hurtTime > 0)
            woundedTime = WOUNDED_FLASH_TICKS;
        else if (woundedTime > 0)
            woundedTime--;
    }

    private static void updateTimers()
    {
        if (switchTime > 0)
            switchTime -= 1F;
        if (scopeTime > 0)
            scopeTime--;
        if (hitMarkerTime > 0)
            hitMarkerTime--;
        if (flashTime > 0 && --flashTime <= 0)
        {
            isInFlash = false;
            flashDuration = 0;
        }
        if (controlModeSwitchTimer > 0)
            controlModeSwitchTimer--;
    }

    private static void updateRecoil(LocalPlayer player)
    {
        impulsePitch = 0.0F;
        impulseYaw = 0.0F;

        if (isFancyRecoilEnabled(player))
        {
            computeImpulseForFancyRecoil(player);
        }
        else
        {
            computeImpulseForLegacyRecoil(player);
        }

        // deadzone tiny noise
        impulsePitch = deadzone(impulsePitch);
        impulseYaw = deadzone(impulseYaw);

        // accumulate; will be applied smoothly during render frames
        pendingPitch += impulsePitch;
        pendingYaw += impulseYaw;
    }

    private static float deadzone(float v)
    {
        return (Math.abs(v) < DEADZONE) ? 0.0f : v;
    }

    private static boolean isFancyRecoilEnabled(LocalPlayer player)
    {
        return (player.getMainHandItem().getItem() instanceof GunItem mainHandGunItem && mainHandGunItem.getConfigType().isUseFancyRecoil())
            || (player.getOffhandItem().getItem() instanceof GunItem offhandGunItem && offhandGunItem.getConfigType().isUseFancyRecoil());
    }

    private static void computeImpulseForFancyRecoil(LocalPlayer player)
    {
        float recoilToAdd = playerRecoil.update(ProneSupport.isBraced(player), currentScope != null, (float) player.getDeltaMovement().length());

        if (player.getVehicle() instanceof Seat seat && seat.getSeatInfo() != null)
        {
            seat.applyClientAimDelta(playerRecoil.getHorizontal(), recoilToAdd);
            impulsePitch = 0.0F;
            impulseYaw = 0.0F;
            return;
        }

        float oldPitch = player.getXRot();
        float newPitch = Mth.clamp(oldPitch + recoilToAdd, -90.0F, 90.0F);

        impulsePitch = newPitch - oldPitch;
        impulseYaw = (newPitch > -90.0F && newPitch < 90.0F) ? playerRecoil.getHorizontal() : 0.0F;
    }

    public static float getPlayerRecoilPitch()
    {
        return viewRecoil.getPitch();
    }

    public static void setPlayerRecoilPitch(float pitch)
    {
        viewRecoil.setPitch(pitch);
    }

    public static float getPlayerRecoilYaw()
    {
        return viewRecoil.getYaw();
    }

    public static void setPlayerRecoilYaw(float yaw)
    {
        viewRecoil.setYaw(yaw);
    }

    private static void computeImpulseForLegacyRecoil(LocalPlayer player)
    {
        // No anti-recoil if realistic recoil is on, and no anti-recoil if firing and enable sight downward movement is off
        boolean returnsPitch = !ModCommonConfig.get().realisticRecoil() && (!isShooting || ModCommonConfig.get().enableSightDownwardMovement());
        ViewRecoil.Step step = viewRecoil.update(viewRecoil.isKicking() ? getHeldRecoilControl(player) : GunType.DEFAULT_RECOIL_CONTROL, returnsPitch);

        float oldPitch = player.getXRot();
        float newPitch = Mth.clamp(oldPitch - step.pitchKick(), -90.0F, 90.0F);
        newPitch = Mth.clamp(newPitch + step.pitchReturn(), -90.0F, 90.0F);

        impulsePitch = newPitch - oldPitch;
        impulseYaw = Mth.wrapDegrees(step.yawReturn() - step.yawKick());
    }

    private static float getHeldRecoilControl(LocalPlayer player)
    {
        ItemStack mainHand = player.getMainHandItem();
        ItemStack offhand = player.getOffhandItem();
        boolean mainGun = mainHand.getItem() instanceof GunItem;
        boolean offhandGun = offhand.getItem() instanceof GunItem;

        if (mainGun && offhandGun)
            return Math.max(getRecoilControl(player, mainHand), getRecoilControl(player, offhand));
        if (mainGun)
            return getRecoilControl(player, mainHand);
        return offhandGun ? getRecoilControl(player, offhand) : GunType.DEFAULT_RECOIL_CONTROL;
    }

    private static float getRecoilControl(LocalPlayer player, ItemStack gunStack)
    {
        return ((GunItem) gunStack.getItem()).getConfigType().getRecoilControl(gunStack, player.isSprinting(), player.isCrouching(), ProneSupport.isProne(player));
    }

    private static void updateGunAnimations()
    {
        for (GunAnimations g : gunAnimationsRight.values())
            g.update();
        for (GunAnimations g : gunAnimationsLeft.values())
            g.update();
    }

    private static void updateScopeState(Minecraft mc, LocalPlayer player)
    {
        if (currentScope != null)
        {
            if (!canUseScope(player, scopeHand))
            {
                exitScope(mc);
                return;
            }

            ItemStack stackInHand = player.getItemInHand(scopeHand);
            Item itemInHand = stackInHand.getItem();

            // If the currently held item is not a gun or is the wrong gun, unscope
            // If we've opened a GUI page, or we switched weapons, close the current scope
            boolean guiOpen = mc.screen != null;
            boolean notAGun = !(itemInHand instanceof GunItem);
            boolean differentScope = itemInHand instanceof GunItem gun && gun.getConfigType().getCurrentScope(stackInHand) != currentScope;

            if (guiOpen || notAGun || differentScope)
            {
                exitScope(mc);
            }
            else if (itemInHand instanceof GunItem gunItem)
            {
                float desiredZoom = gunItem.hasVariableZoom(stackInHand) ? gunItem.getCurrentVariableZoom(stackInHand) : currentScope.getZoomFactor();
                if (Math.abs(desiredZoom - lastZoomLevel) > 0.0001F)
                {
                    lastZoomLevel = desiredZoom;
                    mc.options.sensitivity().set(originalMouseSensitivity / Math.sqrt(Math.max(0.01F, lastZoomLevel)));
                    zoomProgress = Math.min(zoomProgress, 0.9F);
                }
            }
        }
    }

    /**
     * Leaves the scope and restores the options it borrowed.
     *
     * <p>
     * The server has to hear about every one of these: aim state it is told about but never
     * told the end of would leave the player aiming forever as far as the aimed spread and the
     * scope's night vision are concerned.
     */
    private static void exitScope(Minecraft mc)
    {
        currentScope = null;
        mc.options.sensitivity().set(originalMouseSensitivity);
        mc.options.setCameraType(originalCameraType);

        PacketHandler.sendToServer(new PacketGunScopedState(false));
    }

    private static boolean canUseScope(Player player, InteractionHand hand)
    {
        if (player.getVehicle() instanceof Seat || player.isSprinting() || getScopingHand(player) != hand)
            return false;

        GunAnimations mainAnims = getGunAnimations(player, InteractionHand.MAIN_HAND);
        GunAnimations offAnims = getGunAnimations(player, InteractionHand.OFF_HAND);

        return !mainAnims.isReloading() && !offAnims.isReloading();
    }

    /**
     * The hand whose gun can be looked down: the main hand's gun, or an off-hand gun held alone. A gun
     * in each hand is fired from the hip only.
     */
    @Nullable
    public static InteractionHand getScopingHand(Player player)
    {
        if (player.getMainHandItem().getItem() instanceof GunItem)
            return InteractionHand.MAIN_HAND;
        if (player.getMainHandItem().isEmpty() && player.getOffhandItem().getItem() instanceof GunItem)
            return InteractionHand.OFF_HAND;
        return null;
    }

    /** Whether the first-person gun in this arm is the one being looked down, or the last one that was. */
    public static boolean isScopeArm(HumanoidArm arm)
    {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null)
            return arm == HumanoidArm.RIGHT;
        HumanoidArm mainArm = player.getMainArm();
        return arm == (scopeHand == InteractionHand.MAIN_HAND ? mainArm : mainArm.getOpposite());
    }

    private static void updateZoom()
    {
        lastZoomProgress = zoomProgress;
        Player player = Minecraft.getInstance().player;
        ItemStack stack = player == null ? ItemStack.EMPTY : player.getItemInHand(scopeHand);
        float constant = stack.getItem() instanceof GunItem gun ? gun.getConfigType().getAimTimeConstant() : 0.66F;
        zoomProgress = com.flansmodultimate.common.guns.GunHandlingTiming.aimProgress(zoomProgress, currentScope != null, constant);
        if (constant == 0F)
            lastZoomProgress = zoomProgress;
    }

    private static void updateSprintTransition(Player player, InteractionHand hand)
    {
        ItemStack stack = player.getItemInHand(hand);
        GunAnimations animations = getGunAnimations(player, hand);
        if (!(stack.getItem() instanceof GunItem gun) || gun.getConfigType().getRunPosTime() < 0F)
        {
            animations.setSprintTransitionProgress(0F);
            animations.setLastSprintTransitionProgress(0F);
            return;
        }
        boolean fancy = ModelCache.getOrLoadTypeModel(gun.getConfigType()) instanceof ModelGun model && model.isFancyStance();
        float zoom = hand == scopeHand ? zoomProgress : 0F;
        boolean sprinting = player.isSprinting() && fancy && !animations.isReloading() && zoom < 0.1F
            && animations.getStanceTimer() == 0 && ModClientConfig.get().enableWeaponSprintStance;
        animations.updateSprintTransition(sprinting, gun.getConfigType().getRunPosTime());
    }

    private static void playGunItemSounds(Player player, InteractionHand hand)
    {
        ItemStack stack = player.getItemInHand(hand);
        if (!(stack.getItem() instanceof GunItem gunItem) || !(ModelCache.getOrLoadTypeModel(gunItem.getConfigType()) instanceof ModelGun modelGun))
            return;

        GunType type = gunItem.getConfigType();
        GunAnimations animations = getGunAnimations(player, hand);
        AttachmentType pump = type.getPump(stack);

        if (shotState != -1 && (((1F - Math.abs(animations.getLastPumped())) * modelGun.getBoltCycleDistance() != 0F)
            || (pump != null && (1F - Math.abs(animations.getLastPumped())) * modelGun.getPumpHandleDistance() != 0F)))
        {
            ModClient.setShotState(-1);
            SoundHelper.playSoundLocalAndBroadcast(type.getActionSound(), player.position(), ModCommonConfig.get().gunActionSoundRange(), hand, Kind.ACTION);
        }

        if (animations.isPumpFinished() && (modelGun.getBoltCycleDistance() != 0F || pump != null && modelGun.getPumpHandleDistance() != 0F))
            SoundHelper.playSoundLocalAndBroadcast(type.getActionEndSound(), player.position(), ModCommonConfig.get().gunActionSoundRange(), hand, Kind.ACTION_END);

        EnumAnimationType anim = modelGun.getAnimationType();
        if (anim == EnumAnimationType.CUSTOMRIFLE || anim == EnumAnimationType.SHOTGUN || anim == EnumAnimationType.STRIKER || anim == EnumAnimationType.CUSTOMSHOTGUN
            || anim == EnumAnimationType.CUSTOMSTRIKER)
        {
            float clipPosition = GunItemRenderer.getClipPosition(modelGun, stack, animations.getLastReloadAnimationProgress());
            float maxBullets = GunItemRenderer.getNumBulletsInReload(modelGun, animations);
            float ammoPosition = clipPosition * maxBullets;
            int bulletNum = Mth.floor(ammoPosition);
            float bulletProgress = ammoPosition - bulletNum;

            if ((anim == EnumAnimationType.CUSTOMRIFLE || maxBullets > 1) && type.getNumAmmoItemsInGun(stack) > 1 && StringUtils.isNotBlank(type.getBulletInsert())
                && ModClient.getLastBulletReload() != -2)
            {
                if (maxBullets == 2 && ModClient.getLastBulletReload() != -1)
                {
                    int time = (int) (animations.getReloadAnimationTime() / maxBullets);
                    SoundHelper.playSoundDelayedLocalAndBroadcast(type.getBulletInsert(), player.position(), ModCommonConfig.get().reloadSoundRange(), time, hand, Kind.INSERT);
                    ModClient.setLastBulletReload(-1);
                }
                else if ((bulletNum == (int) maxBullets || bulletNum == ModClient.lastBulletReload - 1))
                {
                    ModClient.setLastBulletReload(bulletNum);
                    SoundHelper.playSoundLocalAndBroadcast(type.getBulletInsert(), player.position(), ModCommonConfig.get().reloadSoundRange(), hand, Kind.INSERT);
                }

                if ((ammoPosition < 0.03 && bulletProgress > 0))
                {
                    ModClient.setLastBulletReload(-2);
                    SoundHelper.playSoundLocalAndBroadcast(type.getBulletInsert(), player.position(), ModCommonConfig.get().reloadSoundRange(), hand, Kind.INSERT);
                }
            }
        }

    }

    /** Whether the local player is fully zoomed through a gun scope that shows thermal imaging. */
    public static boolean isThermalScoped()
    {
        return currentScope != null && zoomProgress > 0.8F && currentScope.hasThermalVision();
    }

    /** The field of view after the scope, sight-zoom and vehicle-optics zoom, from the frame's base field of view. */
    public static double cameraFov(double fov, double partialTick)
    {
        // If the zoom has changed sufficiently, update it
        if (Math.abs(zoomProgress - lastZoomProgress) > 0.0001F)
        {
            float actualZoomProgress = lastZoomProgress + (zoomProgress - lastZoomProgress) * (float) partialTick;
            float botchedZoomProgress = zoomProgress > 0.8F ? 1F : 0F;
            float zoomLevel = botchedZoomProgress * lastZoomLevel + (1 - botchedZoomProgress);
            float fovZoomLevel = actualZoomProgress * lastFOVZoomLevel + (1 - actualZoomProgress);
            if (Math.abs(zoomLevel - 1F) < 0.01F)
                zoomLevel = 1.0F;

            fov /= Math.max(fovZoomLevel, zoomLevel);
        }
        else if (currentScope != null)
        {
            fov /= Math.max(lastZoomLevel, lastFOVZoomLevel);
        }

        LocalPlayer archer = Minecraft.getInstance().player;
        InteractionHand drawingHand = archer == null ? null : BowDraw.drawingHand(archer);
        if (drawingHand != null)
            fov *= 1D - BOW_DRAW_ZOOM * BowDraw.power(archer, drawingHand, (float) partialTick);

        float vehicleZoom = VehicleOpticsClient.zoom();
        if (vehicleZoom > 1F)
            fov = Math.toDegrees(2D * Math.atan(Math.tan(Math.toRadians(fov) / 2D) / vehicleZoom));
        return fov;
    }

    /**
     * The field of view for the first-person hand and gun. 1.7.10 kept them at their own fixed field of view, so
     * FOVZoomLevel never enlarged the held gun; only a near-complete ZoomLevel did, through the projection's camera zoom.
     */
    public static double handFov(double fov)
    {
        float zoomLevel = zoomProgress > 0.8F ? lastZoomLevel : 1F;
        if (Math.abs(zoomLevel - 1F) < 0.01F)
            return fov;
        return Math.toDegrees(2D * Math.atan(Math.tan(Math.toRadians(fov) / 2D) / zoomLevel));
    }

    public static void renderTick()
    {
        PackTextures.uploadFinished();
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null)
            return;

        // Frame delta in seconds (approx). getDeltaFrameTime() is in ticks.
        float dtTicks = ClientPlatform.realtimeDeltaTicks();
        float dtSeconds = dtTicks / 20.0F;

        // frame-rate independent smoothing
        float t = 1.0F - (float) Math.exp(-RECOIL_SMOOTH_PER_SECOND * dtSeconds);

        float applyPitch = pendingPitch * t;
        float applyYaw = pendingYaw * t;

        pendingPitch -= applyPitch;
        pendingYaw -= applyYaw;

        if (Math.abs(applyPitch) < 1.0E-6F && Math.abs(applyYaw) < 1.0E-6F)
            return;

        // Shift both ends of vanilla's interpolation interval. Assigning the
        // old rotations to the new current value here collapses mounted camera
        // interpolation to one frame and looks like low FPS while driving.
        float newPitch = Mth.clamp(player.getXRot() + applyPitch, -90.0F, 90.0F);
        player.setXRot(newPitch);

        float newYaw = player.getYRot() + Mth.wrapDegrees(applyYaw);
        player.setYRot(newYaw);

        player.xRotO = Mth.clamp(player.xRotO + applyPitch, -90F, 90F);
        player.yRotO += Mth.wrapDegrees(applyYaw);
        player.yHeadRot += applyYaw;
        player.yBodyRot += applyYaw;
        player.yHeadRotO += applyYaw;
        player.yBodyRotO += applyYaw;
    }
}
