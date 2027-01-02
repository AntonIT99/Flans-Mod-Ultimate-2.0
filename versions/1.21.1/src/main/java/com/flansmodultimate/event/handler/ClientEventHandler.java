package com.flansmodultimate.event.handler;

import com.flansmodultimate.client.search.CreativeSearchPreparation;
import com.flansmodultimate.FlansMod;
import com.flansmodultimate.client.*;
import com.flansmodultimate.client.abilities.AbilityClient;
import com.flansmodultimate.client.abilities.AbilityEffects;
import com.flansmodultimate.client.abilities.AbilityPoses;
import com.flansmodultimate.client.damage.DriveableDamageEffects;
import com.flansmodultimate.client.debug.*;
import com.flansmodultimate.client.distant.DistantBoxRenderer;
import com.flansmodultimate.client.distant.DistantHorizonsClient;
import com.flansmodultimate.client.eras.EraClientState;
import com.flansmodultimate.client.eras.EraClientViews;
import com.flansmodultimate.client.gui.AbilitiesScreen;
import com.flansmodultimate.client.gui.CraftingChoiceButton;
import com.flansmodultimate.client.gui.TeamsDeployScreen;
import com.flansmodultimate.client.gui.UpdateNoticeWidget;
import com.flansmodultimate.client.gui.options.FlansOptionsScreen;
import com.flansmodultimate.client.gui.options.MenuButtonPlacement;
import com.flansmodultimate.client.input.*;
import com.flansmodultimate.client.model.ChosenSkins;
import com.flansmodultimate.client.model.ModelPreloader;
import com.flansmodultimate.client.model.SpeciesModels;
import com.flansmodultimate.client.outside.OutsideScene;
import com.flansmodultimate.client.outside.OutsideSound;
import com.flansmodultimate.client.particle.ParticleHelper;
import com.flansmodultimate.client.particle.WeaponShotEffects;
import com.flansmodultimate.client.render.CustomRenderType;
import com.flansmodultimate.client.render.OpStickConnectionRenderer;
import com.flansmodultimate.client.render.RemoteDroneFeedRenderer;
import com.flansmodultimate.client.render.effects.*;
import com.flansmodultimate.client.render.entity.DriveableImpostorCache;
import com.flansmodultimate.client.render.gpu.GpuModelCache;
import com.flansmodultimate.client.render.hud.*;
import com.flansmodultimate.client.render.layer.ArmorLayers;
import com.flansmodultimate.client.render.layer.LateArmorGlow;
import com.flansmodultimate.client.render.layer.PlayerSkinOverrides;
import com.flansmodultimate.client.render.layer.PosedArmorModel;
import com.flansmodultimate.client.render.light.ColouredLightRenderer;
import com.flansmodultimate.client.render.thermal.ThermalHotParticles;
import com.flansmodultimate.client.render.thermal.VehicleThermalRenderer;
import com.flansmodultimate.client.teams.TeamFlagTextures;
import com.flansmodultimate.client.teams.TeamsClientState;
import com.flansmodultimate.common.driveables.collision.DriveableCollisionBypass;
import com.flansmodultimate.common.entity.*;
import com.flansmodultimate.common.guns.EnumFunction;
import com.flansmodultimate.common.guns.GunArmPoses;
import com.flansmodultimate.common.guns.MeleeGuard;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.species.Species;
import com.flansmodultimate.common.species.SpeciesChoices;
import com.flansmodultimate.config.*;
import com.flansmodultimate.hooks.client.ClientGunHooksImpl;
import com.flansmodultimate.mixin.DeathScreenAccessor;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.driveable.PacketDriveableDamage;
import com.flansmodultimate.network.server.driveable.PacketRequestDismount;
import com.flansmodultimate.platform.client.ClientPlatform;
import com.flansmodultimate.platform.client.ContentMismatchScreens;
import com.flansmodultimate.util.ModUtils;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderArmEvent;
import net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import org.jetbrains.annotations.Nullable;

import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

import java.util.List;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
@EventBusSubscriber(modid = FlansMod.MOD_ID, value = Dist.CLIENT)
public final class ClientEventHandler
{
    /**
     * The mob model whose arm poses {@link #applyGunArmPoses} changed for the entity being rendered. A mob
     * renderer shares one model between all its entities and, unlike the player renderer, does not set its
     * arm poses every frame, so they are put back once the entity is drawn.
     */
    @Nullable
    private static HumanoidModel<?> posedMobModel;
    private static HumanoidModel.ArmPose savedRightArmPose;
    private static HumanoidModel.ArmPose savedLeftArmPose;

    @SubscribeEvent
    public static void onComputeCameraFov(ViewportEvent.ComputeFov event)
    {
        // Without the configured FOV this is the hand pass, which 1.7.10 kept at its own fixed field of view
        if (!event.usedConfiguredFov())
        {
            event.setFOV(ModClient.handFov(event.getFOV()));
            return;
        }
        double fov = ModClient.cameraFov(event.getFOV(), event.getPartialTick());
        // The firing punch narrows the world view only
        if (ModCommonConfig.get().gunScreenShake())
            fov = Math.max(1D, fov + GunScreenShake.fovOffset((float) event.getPartialTick()));
        event.setFOV(fov);
    }

    /** Uses a safe disconnect screen for content mismatches and the deployment screen for Conquest/Assault deaths. */
    @SubscribeEvent
    public static void onScreenOpening(ScreenEvent.Opening event)
    {
        Screen safeScreen = ContentMismatchScreens.safeScreen(event.getNewScreen());
        if (safeScreen != null && safeScreen != event.getNewScreen())
            event.setNewScreen(safeScreen);
        if (event.getNewScreen() instanceof DeathScreen death && TeamsClientState.usesDeployment())
            event.setNewScreen(new TeamsDeployScreen(((DeathScreenAccessor) death).flansmodultimateCauseOfDeath()));
    }

    /**
     * Adds the mod's options button to the vanilla options screen and pause menu, as configured, and the update
     * notice to the title screen, which shows what the loader's update check found. Crafting grids get a button to
     * choose between items with the same recipe.
     */
    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event)
    {
        Screen screen = event.getScreen();
        if (screen instanceof AbstractContainerScreen<?> container)
        {
            CraftingChoiceButton choice = CraftingChoiceButton.create(container);
            if (choice != null)
                event.addListener(choice);
        }

        ModClientConfig config = ModClientConfig.get();
        if (config == null)
            return;

        // Beside the inventory as long as there is something to see behind the button
        if (screen instanceof InventoryScreen inventory && !AbilityClient.progress().isEmpty())
            event.addListener(Button.builder(Component.translatable("gui.flansmodultimate.abilities.title"), button -> Minecraft.getInstance().setScreen(new AbilitiesScreen(screen)))
                .bounds(inventory.getGuiLeft() + inventory.getXSize() - 70, inventory.getGuiTop() - 20, 70, 18).build());
        if (screen instanceof TitleScreen && config.checkForUpdates)
            event.addListener(new UpdateNoticeWidget(screen));

        boolean wanted = screen instanceof OptionsScreen && config.optionsButtonPlacement.inOptionsScreen() || screen instanceof PauseScreen && config.optionsButtonPlacement.inPauseMenu();
        if (!wanted)
            return;

        List<MenuButtonPlacement.Rect> buttons = event.getListenersList().stream().filter(Button.class::isInstance).map(Button.class::cast)
            .map(button -> new MenuButtonPlacement.Rect(button.getX(), button.getY(), button.getWidth(), button.getHeight())).toList();

        // The pause screen shown while the game is still loading has no menu to hang the button on
        MenuButtonPlacement.Placement placement = MenuButtonPlacement.compute(buttons, screen.width, screen.height);
        if (placement == null)
            return;

        // The row the button takes over, and everything below it, moves down to make room
        for (GuiEventListener listener : event.getListenersList())
        {
            if (listener instanceof AbstractWidget widget && widget.getY() >= placement.shiftFromY())
                widget.setY(widget.getY() + placement.shiftBy());
        }

        event.addListener(Button.builder(Component.translatable("gui.flansmodultimate.options.menu_button"), button -> FlansOptionsScreen.open())
            .bounds(placement.x(), placement.y(), placement.width(), placement.height()).build());
    }

    @SubscribeEvent
    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event)
    {
        Entity cameraEntity = event.getCamera().getEntity();
        var view = MountedCameraView.resolve(cameraEntity, (float) event.getPartialTick());
        if (view != null)
        {
            // The reversed third person view turns the camera around, which swaps
            // which way the driveable's roll leans on screen.
            boolean frontView = Minecraft.getInstance().options.getCameraType() == CameraType.THIRD_PERSON_FRONT;
            event.setYaw(Mth.wrapDegrees(frontView ? view.yaw() + 180F : view.yaw()));
            event.setPitch(Mth.clamp(frontView ? -view.pitch() : view.pitch(), -89.9F, 89.9F));
            event.setRoll(event.getRoll() + (frontView ? -view.roll() : view.roll()));
        }
        else if (cameraEntity instanceof Bullet bullet)
            lookAlongFlight(event, bullet);
        applyVehicleScreenShake(event);
        applyGunScreenShake(event);
        applyAircraftTremor(event);
        applyCombatScreenEffects(event);
    }

    /** A TV-guided round's camera looks the way the round is flying. */
    private static void lookAlongFlight(ViewportEvent.ComputeCameraAngles event, Bullet bullet)
    {
        double dx = bullet.getX() - bullet.xo;
        double dy = bullet.getY() - bullet.yo;
        double dz = bullet.getZ() - bullet.zo;
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        if (horizontal < 1.0E-4D && Math.abs(dy) < 1.0E-4D)
            return;
        event.setYaw((float) Math.toDegrees(Math.atan2(-dx, dz)));
        event.setPitch(Mth.clamp((float) -Math.toDegrees(Math.atan2(dy, horizontal)), -89.9F, 89.9F));
        event.setRoll(0F);
    }

    /** Composes cosmetic explosion and near-miss motion without changing player or mounted weapon aim. */
    private static void applyCombatScreenEffects(ViewportEvent.ComputeCameraAngles event)
    {
        long now = Util.getMillis();
        if (!ModCommonConfig.get().explosionScreenShake())
            CombatScreenEffects.resetExplosion();
        if (!ModCommonConfig.get().nearMissSuppression())
            CombatScreenEffects.resetSuppression();
        if (Minecraft.getInstance().player == null || !Minecraft.getInstance().player.isAlive() || Minecraft.getInstance().player.isSpectator())
        {
            CombatScreenEffects.reset();
            return;
        }
        float explosion = (float) (CombatScreenEffects.explosionLevel(now, ModCommonConfig.get().explosionShakeDuration()) * ModCommonConfig.get().explosionShakeIntensity() * 0.05D);
        float roll = explosion * (float) Math.sin(now * 0.071D);
        roll += (float) (Mth.clamp(CombatScreenEffects.suppressionRoll(now, ModCommonConfig.get().suppressionDuration()), -1D, 1D) * ModCommonConfig.get().suppressionCameraRoll());
        event.setPitch(Mth.clamp(event.getPitch() - explosion * 0.4F, -89.9F, 89.9F));
        event.setRoll(event.getRoll() + roll);
    }

    /** Adds the camera kick of a screen-shaking gun the player just fired. 1.7.10 applied it through view bobbing. */
    private static void applyGunScreenShake(ViewportEvent.ComputeCameraAngles event)
    {
        if (!ModCommonConfig.get().gunScreenShake())
            return;
        float pitch = GunScreenShake.pitchOffset((float) event.getPartialTick());
        if (pitch != 0F)
            event.setPitch(Mth.clamp(event.getPitch() + pitch, -89.9F, 89.9F));
    }

    /** Shakes the view of the pilot of a damaged aircraft, harder the worse the damage. */
    private static void applyAircraftTremor(ViewportEvent.ComputeCameraAngles event)
    {
        if (!ModCommonConfig.get().vehicleScreenShake())
            return;
        float partialTick = (float) event.getPartialTick();
        float pitch = AircraftCockpit.tremorPitch(partialTick);
        float roll = AircraftCockpit.tremorRoll(partialTick);
        if (pitch == 0F && roll == 0F)
            return;
        event.setPitch(Mth.clamp(event.getPitch() + pitch, -89.9F, 89.9F));
        event.setRoll(event.getRoll() + roll);
    }

    /** Adds the camera kick of a nearby firing driveable on top of whatever angles the view already has. */
    private static void applyVehicleScreenShake(ViewportEvent.ComputeCameraAngles event)
    {
        if (!ModCommonConfig.get().vehicleScreenShake())
            return;
        long now = Util.getMillis();
        float pitch = VehicleScreenShake.pitchOffset(now);
        float roll = VehicleScreenShake.rollOffset(now);
        if (pitch == 0F && roll == 0F)
            return;
        event.setPitch(Mth.clamp(event.getPitch() + pitch, -89.9F, 89.9F));
        event.setRoll(event.getRoll() + roll);
    }

    /**
     * Runs at the start of every client tick. Vanilla consumes its own key clicks later in the same tick,
     * so a driveable bind has to claim a shared key before that happens.
     */
    public static void onClientTickStart()
    {
        KeyInputHandler.claimConflictingVanillaKeys();
    }

    /** Runs at the end of every client tick. */
    public static void onClientTick()
    {
        PacketDriveableDamage.applyPending(Minecraft.getInstance().level);
        ClientGunHooksImpl.releaseEmptyHands(Minecraft.getInstance().player);
        GunInputState.tick();
        GrenadeThrowInput.tick();
        GunScreenShake.tick();
        AbilityClient.tick();
        AbilityEffects.tick();
        DeflectorEffects.tick();
        ModClient.tick();
        ParticleHelper.tick();
        DriveableDamageEffects.tickClient();
        GuidanceWireRenderer.tick(Minecraft.getInstance().level);
        OutsideScene.tick();
        FireControlClient.tick();
        AircraftCockpit.tick();
        DistantHorizonsClient.tick();
        ModelPreloader.tick();
        CreativeSearchPreparation.tick();
    }

    /** Runs once per rendered frame, before the frame, with the main render target bound. */
    public static void onRenderFrameStart()
    {
        GpuModelCache.beginFrame();
        DriveableImpostorCache.capturePending();
    }

    /** Runs once per rendered frame, after the frame. */
    public static void onRenderTick()
    {
        ModClient.renderTick();
    }

    @SubscribeEvent
    public static void onMouseScrolling(InputEvent.MouseScrollingEvent event)
    {
        Player player = Minecraft.getInstance().player;
        if (player == null)
            return;
        if (AbilityClient.scroll(ClientPlatform.scrollDelta(event)))
        {
            event.setCanceled(true);
            return;
        }

        ItemStack mainHand = player.getMainHandItem();

        if (mainHand.getItem() instanceof GunItem gunItem)
        {
            boolean isOneHanded = gunItem.getConfigType().isOneHanded();
            boolean isSneakingKeyDown = Minecraft.getInstance().options.keyShift.isDown();
            double scrollDelta = ClientPlatform.scrollDelta(event);

            if (isOneHanded && isSneakingKeyDown && Math.abs(scrollDelta) > 0.0D)
            {
                // Block vanilla handling (e.g. prevent hotbar slot scroll) when sneaking with a gun
                event.setCanceled(true);
            }
        }
    }

    /** Render world-space geometry AFTER particles/translucents so the trail blends nicely. */
    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event)
    {
        VehicleThermalRenderer.render(event);
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY)
            ColouredLightRenderer.renderInShaderPack(event.getModelViewMatrix(), event.getProjectionMatrix(), event.getCamera().getPosition(), ClientPlatform.partialTick(event));
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL)
            RemoteDroneFeedRenderer.render(ClientPlatform.partialTick(event));
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES)
        {
            DistantBoxRenderer.render(event.getPoseStack(), event.getCamera(), ClientPlatform.partialTick(event));
            DriveableDamageEffects.render(event.getPoseStack(), event.getCamera(), ClientPlatform.partialTick(event));
            LateArmorGlow.drawAfterEntities();
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES)
            return;
        ColouredLightRenderer.render(event.getModelViewMatrix(), event.getProjectionMatrix(), event.getCamera().getPosition(), ClientPlatform.partialTick(event));
        LateArmorGlow.drawAfterWater();
        WeaponShotEffects.captureWorldView(event.getModelViewMatrix(), event.getProjectionMatrix());
        float partialTick = ClientPlatform.partialTick(event);
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        InstantBulletRenderer.renderAllTrails(event.getPoseStack(), buffers, partialTick, event.getCamera());
        OpStickConnectionRenderer.render(event.getPoseStack(), buffers, event.getCamera(), partialTick);
        GuidanceWireRenderer.render(event.getPoseStack(), buffers, event.getCamera(), partialTick);
        AbilityEffects.render(event.getPoseStack(), buffers, event.getCamera(), partialTick);
        DeflectorEffects.render(event.getPoseStack(), buffers, event.getCamera(), partialTick);

        if (ModClient.isDebug())
        {
            for (DebugColor debugEntity : DebugHelper.getActiveDebugEntities())
            {
                if (event.getFrustum().isVisible(debugEntity.getAABB()))
                    debugEntity.render(event.getPoseStack(), buffers, event.getCamera());
            }
            // Flush now, while everything drawn so far (entities included) is already on screen to draw over
            buffers.endBatch(CustomRenderType.debugFilledBoxSeeThrough());
            DriveableHitboxRenderer.renderAll(event.getPoseStack(), buffers, event.getCamera(), event.getFrustum(), partialTick);
            PlayerHitboxRenderer.renderAll(event.getPoseStack(), buffers, event.getCamera(), event.getFrustum(), partialTick);
        }
        // Part bodies outline themselves outside debug mode when their owner asks for it.
        DriveableHitboxRenderer.renderPartBodies(event.getPoseStack(), buffers, event.getCamera(), event.getFrustum(), partialTick);
    }

    /** Whether the vanilla crosshair is replaced by the hit marker alone for the current frame. */
    public static boolean hidesCrosshair()
    {
        Player player = Minecraft.getInstance().player;
        if (player == null)
            return false;

        // A private singleplayer world leaves scoped crosshair visibility to the client.
        var integratedServer = Minecraft.getInstance().getSingleplayerServer();
        boolean multiplayer = integratedServer == null || integratedServer.isPublished();
        boolean serverHidesScopedCrosshair = multiplayer && ModCommonConfig.get().disableCrosshairWhileScoped();
        // Remove crosshairs for config option, gun config, or if looking down the sights of a gun
        boolean holdingNonMeleeGun = ModUtils.hasGunItemInHands(player) && !ModUtils.getGunItemsInHands(player).stream().allMatch(gunItem -> gunItem.getConfigType().getPrimaryFunction().isMelee());
        boolean gunConfigHidesCrosshair = ModCommonConfig.get().allowGunCrosshairOverride() && ModUtils.getGunItemsInHands(player).stream().anyMatch(gunItem -> !gunItem.getConfigType().shouldShowCrosshair());
        return VehicleOpticsClient.activeSeat() != null && !VehicleOpticsClient.activeSeat().getOptics().isShowCrosshair()
            || (ModClient.getCurrentScope() != null && (ModClient.getCurrentScope().hasZoomOverlay() || serverHidesScopedCrosshair || !ModClientConfig.get().showCrosshairWhileScoped))
            || gunConfigHidesCrosshair || ((ModCommonConfig.get().disableCrosshairForGuns() || ModClientConfig.get().hideCrosshairForGuns) && holdingNonMeleeGun);
    }

    /** Draws the hit marker where the crosshair is, whether or not the crosshair itself is shown. */
    public static void renderCrosshairHitMarker(GuiGraphics graphics, float partialTick)
    {
        Minecraft mc = Minecraft.getInstance();
        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();
        ClientHudOverlays.renderHitMarker(graphics, partialTick, w, h);
    }

    /** Set up RenderContext for gun animations and set the gun arm poses of players and humanoid mobs */
    @SubscribeEvent
    public static void onRenderLivingPre(RenderLivingEvent.Pre<?, ?> event)
    {
        // Vanilla invisibility only hides the body and still draws armor and held
        // items. Canceling here skips every layer; Post is not fired, so do it
        // before the render context is set.
        if (Driveable.isRiderHiddenByDriveable(event.getEntity()) || AbilityEffects.isCloaked(event.getEntity()))
        {
            event.setCanceled(true);
            return;
        }

        ModClient.entityRenderContext.set(event.getEntity());
        RenderedMuzzles.beginEntity(event.getEntity(), event.getPoseStack(), event.getPartialTick());

        LivingEntity entity = event.getEntity();
        if (event.getRenderer().getModel() instanceof HumanoidModel<?> humanoid && !(entity instanceof ArmorStand))
            applyGunArmPoses(entity, humanoid);
    }

    @SubscribeEvent
    public static void onRenderLivingPost(RenderLivingEvent.Post<?, ?> e)
    {
        ModClient.entityRenderContext.remove();
        RenderedMuzzles.endEntity();

        if (posedMobModel != null && e.getRenderer().getModel() == posedMobModel)
        {
            posedMobModel.rightArmPose = savedRightArmPose;
            posedMobModel.leftArmPose = savedLeftArmPose;
        }
        posedMobModel = null;
    }

    /** Replaces the arm pose of each arm holding a raised gun or shield, leaving the others to vanilla. */
    private static void applyGunArmPoses(LivingEntity entity, HumanoidModel<?> humanoid)
    {
        GunArmPoses.Result poses = GunArmPoses.resolve(entity);
        HumanoidModel.ArmPose mainPose = armPose(poses.mainHand());
        HumanoidModel.ArmPose offPose = armPose(poses.offHand());
        if (mainPose == null && offPose == null)
            return;

        if (!(entity instanceof Player))
        {
            posedMobModel = humanoid;
            savedRightArmPose = humanoid.rightArmPose;
            savedLeftArmPose = humanoid.leftArmPose;
        }

        boolean rightHanded = entity.getMainArm() == HumanoidArm.RIGHT;
        if (mainPose != null)
        {
            if (rightHanded)
                humanoid.rightArmPose = mainPose;
            else
                humanoid.leftArmPose = mainPose;
        }
        if (offPose != null)
        {
            if (rightHanded)
                humanoid.leftArmPose = offPose;
            else
                humanoid.rightArmPose = offPose;
        }
    }

    @Nullable
    private static HumanoidModel.ArmPose armPose(GunArmPoses.Arm arm)
    {
        return switch (arm)
        {
            case NONE -> null;
            case RELAXED -> HumanoidModel.ArmPose.EMPTY;
            case ONE_ARM -> ModClient.oneArmAim;
            case BOW -> HumanoidModel.ArmPose.BOW_AND_ARROW;
            case BOTH -> ModClient.bothArmsAim;
            case THROW -> ModClient.oneArmThrow;
            case SUPPORT -> ModClient.bowSupport;
            case GUARD -> ModClient.guard;
            case GUARD_SUPPORT -> ModClient.guardSupport;
        };
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onKey(InputEvent.Key event)
    {
        KeyInputHandler.claimKeysOfOtherMods(event.getKey(), event.getScanCode());
    }

    @SubscribeEvent
    public static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event)
    {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null)
            return;

        // Driveable actions are sampled into one compact, server-validated input
        // packet. Prevent vanilla attack/use/pick handling from firing in parallel.
        if (KeyInputHandler.resolveDriveable(player) != null)
        {
            event.setCanceled(true);
            event.setSwingHand(false);
            return;
        }

        // AA guns read the fire button directly in ClientGunHooksImpl, so canceling the
        // vanilla attack here only suppresses the player's hand swing and melee attack.
        if (player.getVehicle() instanceof AAGun && event.isAttack())
        {
            event.setCanceled(true);
            event.setSwingHand(false);
            return;
        }

        // Block all interactions unless it is 'use item' to dismount deployable guns
        if (player.getVehicle() instanceof DeployedGun)
        {
            if (event.isUseItem())
            {
                player.stopRiding();
                PacketHandler.sendToServer(new PacketRequestDismount());
            }
            else
            {
                event.setCanceled(true);
                event.setSwingHand(false);
            }
            return;
        }

        // Hold-to-throw grenades read both buttons themselves in GrenadeThrowInput and throw on release
        if ((event.isAttack() || event.isUseItem()) && GrenadeThrowInput.isHoldingHoldToThrowGrenade(player))
        {
            event.setCanceled(true);
            event.setSwingHand(false);
            return;
        }

        // An off-hand gun held alone may aim with the free main hand's button, whose attack is reported for the main hand
        boolean mainHandEmpty = player.getMainHandItem().isEmpty();
        InteractionHand hand = event.isAttack() && mainHandEmpty && player.getOffhandItem().getItem() instanceof GunItem ? InteractionHand.OFF_HAND : event.getHand();

        if (player.getItemInHand(hand).getItem() instanceof GunItem gunItem && !gunItem.getConfigType().isDeployable())
        {
            // A flag is placed through the vanilla use action, like a block
            if (event.isUseItem() && gunItem.getConfigType().isPlaceable())
                return;

            // Aiming is a right-click, so a player lining up a shot at a chest opens it instead.
            // This suppresses the block, not the aim, which is read from the key itself.
            if (event.isUseItem() && isBlockUseSuppressed(player, mc.hitResult))
            {
                event.setCanceled(true);
                event.setSwingHand(false);
                return;
            }

            EnumMouseButton primaryButton = hand == InteractionHand.OFF_HAND ? ModClientConfig.get().shootButtonOffhand : ModClientConfig.get().shootButton;
            EnumMouseButton secondaryButton = GunInputState.getSecondaryButton(hand, mainHandEmpty);

            boolean isPrimaryButton = event.getKeyMapping().getKey().getValue() == primaryButton.toGlfw();
            boolean isSecondaryButton = event.getKeyMapping().getKey().getValue() == secondaryButton.toGlfw();
            EnumFunction primaryFunction = gunItem.getConfigType().getPrimaryFunction();
            EnumFunction secondaryFunction = gunItem.getConfigType().getSecondaryFunction();

            // A throw is charged and a bow drawn through the vanilla use action, so it must reach the item. Canceling the
            // main hand's use also stops vanilla before it tries the off hand, so an off-hand throwable
            // behind a main-hand gun or shield must let the use through as well, and so must a sword that
            // leaves the key to a vanilla shield.
            if (event.isUseItem() && hand == InteractionHand.MAIN_HAND
                && (isHeldToUse(player.getOffhandItem()) || MeleeGuard.yieldsToOffHand(player, gunItem.getConfigType(), hand)))
                return;

            if (isSecondaryButton && secondaryFunction != EnumFunction.MELEE && secondaryFunction != EnumFunction.THROW && secondaryFunction != EnumFunction.DRAW)
            {
                // Aiming with the attack button must not break the block or hit the entity under the crosshair
                if (mc.hitResult == null || mc.hitResult.getType() == HitResult.Type.MISS || event.isAttack())
                {
                    event.setCanceled(true);
                    event.setSwingHand(false);
                }
            }
            else if (isPrimaryButton && primaryFunction != EnumFunction.MELEE)
            {
                event.setCanceled(true);
                event.setSwingHand(false);
            }
        }
    }

    /** Whether the weapon is thrown or drawn, for which its use key is held. */
    private static boolean isHeldToUse(ItemStack stack)
    {
        return stack.getItem() instanceof GunItem gunItem && (gunItem.getConfigType().isThrowable() || gunItem.getConfigType().isDrawn());
    }

    /**
     * Whether the player's own preference says to leave the block they are looking at alone while
     * they are armed.
     *
     * <p>
     * Sneaking is the way through {@link EnumGunBlockInteraction#NO_CONTAINERS}, so a chest can
     * still be opened without putting the gun away; that is what {@code GunItem.doesSneakBypassUse}
     * already allows for. {@link EnumGunBlockInteraction#NONE} has no way through on purpose: a
     * player who asked for nothing to be used while armed means it.
     */
    private static boolean isBlockUseSuppressed(Player player, @Nullable HitResult hitResult)
    {
        EnumGunBlockInteraction policy = ModClientConfig.get().gunBlockInteraction;
        if (policy == EnumGunBlockInteraction.ALLOW || !(hitResult instanceof BlockHitResult blockHit))
            return false;

        if (policy == EnumGunBlockInteraction.NONE)
            return true;

        if (player.isShiftKeyDown())
            return false;

        Level level = player.level();
        BlockPos pos = blockHit.getBlockPos();
        return level.getBlockState(pos).getMenuProvider(level, pos) != null;
    }

    @SubscribeEvent
    public static void onLogin(ClientPlayerNetworkEvent.LoggingIn event)
    {
        ReloadPreferencesSync.sendToServer();
        AimPoseClient.sendToServer();
        ClassSkinPreferenceSync.sendToServer();
        // Fetched up front so the options screen can show the server settings without a visible delay
        CommonConfigMirror.request();
    }

    /** Every Flan's item tells its service dates, and why it is blocked when an era restriction blocks it. */
    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event)
    {
        EraClientViews.appendTooltip(event.getItemStack(), event.getToolTip());
    }

    /** A body that is not that of a player shows its own arm, if it has one. */
    @SubscribeEvent
    public static void onRenderArm(RenderArmEvent event)
    {
        if (!Species.hidesBody(event.getPlayer()))
            return;
        SpeciesModels.renderBareArm(event.getPlayer(), event.getArm(), event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight());
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event)
    {
        com.flansmodultimate.network.client.debug.PacketDebugHitboxes.clearSession();
        DriveableDamageEffects.clear();
        GuidanceWireRenderer.reset();
        OutsideScene.end();
        AbilityClient.reset();
        SpeciesChoices.clearClient();
        AbilityEffects.reset();
        DeflectorEffects.reset();
        FireControlClient.reset();
        DriveableCollisionBypass.reset();
        VehicleOpticsClient.reset();
        VehicleThermalRenderer.reset();
        RemoteDroneFeedRenderer.reset();
        ThermalHotParticles.reset();
        VehicleScreenShake.reset();
        GunScreenShake.reset();
        CombatScreenEffects.reset();
        GrenadeThrowInput.reset();
        DistantHorizonsClient.reset();
        ModClient.clearTransientLighting();
        GpuModelCache.clear();
        DebugHelper.getActiveDebugEntities().clear(); // cleanup on world/connection change
        TeamsClientState.clear();
        EraClientState.clear();
        com.flansmodultimate.client.teams.EditorClientState.clear();
        PlayerSkinOverrides.clear();
        PosedArmorModel.clear();
        ChosenSkins.clear();
        TeamFlagTextures.clear();
        KillMessageFeed.clear();
        CommonConfigMirror.clear();
        ModClientConfig.applyServerUncensoredContent(false, false);
    }

    @SubscribeEvent
    public static void onRenderPlayer(RenderPlayerEvent.Pre event)
    {
        if (TeamsClientState.shouldHidePlayer(event.getEntity()))
        {
            event.setCanceled(true);
            return;
        }

        Player player = event.getEntity();
        ArmorLayers.ensureOn(event.getRenderer(), ((AbstractClientPlayer) player).getSkin().model() == PlayerSkin.Model.SLIM);
        if (!(player.getVehicle() instanceof Seat seat) || seat.getDriveable() == null)
            return;

        float partialTick = event.getPartialTick();
        Vec3 renderedFeet = new Vec3(Mth.lerp(partialTick, player.xo, player.getX()), Mth.lerp(partialTick, player.yo, player.getY()), Mth.lerp(partialTick, player.zo, player.getZ()));
        Vec3 seatFeet = seat.getDriveable().getInterpolatedRiderWorldPosition(seat.getSeatIndex(), seat.getPassengerRidingOffset(player, partialTick), partialTick);
        Vec3 correction = seatFeet.subtract(renderedFeet);
        event.getPoseStack().translate(correction.x, correction.y, correction.z);
    }

    @SubscribeEvent
    public static void onRenderNameTag(RenderNameTagEvent event)
    {
        if (VehicleThermalRenderer.isRenderingMask())
        {
            ClientPlatform.hideNameTag(event);
            return;
        }
        if (event.getEntity() instanceof Player player ? TeamsClientState.shouldHideNameTag(player) : event.getEntity() instanceof Mob && TeamsClientState.shouldHideBotNameTags())
            ClientPlatform.hideNameTag(event);
    }

    /** The water the player sits in is not drawn over the view from a periscope above it. */
    @SubscribeEvent
    public static void onRenderWaterOverlay(RenderBlockScreenEffectEvent event)
    {
        if (event.getOverlayType() == RenderBlockScreenEffectEvent.OverlayType.WATER && VehicleOpticsClient.periscopeView())
            event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onRenderScopedHand(RenderHandEvent event)
    {
        if (VehicleOpticsClient.activeSeat() != null)
            event.setCanceled(true);
    }

    /**
     * Last of all, because this may cancel the main hand alone. BlockFront saves the pose at the main hand and restores it at the
     * other one, so it has to see both or none.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderAbilityHand(RenderHandEvent event)
    {
        if (AbilityPoses.renderFirstPerson(event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight(), event.getPartialTick(), event.getHand()))
            event.setCanceled(true);
    }

    /** What sounds in the world around a ship is heard through its hull. */
    @SubscribeEvent
    public static void onPlaySound(PlaySoundEvent event)
    {
        event.setSound(OutsideSound.heardInside(event.getSound()));
    }
}
