package com.flansmodultimate.event.handler;

import com.flansmodultimate.client.model.legacy.LegacyMeshRenderer;
import com.flansmodultimate.*;
import com.flansmodultimate.client.damage.GroundDustProvider;
import com.flansmodultimate.client.distant.DistantHorizonsClient;
import com.flansmodultimate.client.eras.EraClientState;
import com.flansmodultimate.client.eras.EraClientViews;
import com.flansmodultimate.client.input.KeyInputHandler;
import com.flansmodultimate.client.integration.TestBridgeHooks;
import com.flansmodultimate.client.model.BewlrRoutingModel;
import com.flansmodultimate.client.model.LayeredIcons;
import com.flansmodultimate.client.model.ItemIconAtlas;
import com.flansmodultimate.client.model.ModelCache;
import com.flansmodultimate.client.particle.*;
import com.flansmodultimate.client.render.RemoteDroneFeedRenderer;
import com.flansmodultimate.client.render.blockentity.CapturePointRenderer;
import com.flansmodultimate.client.render.blockentity.ItemHolderRenderer;
import com.flansmodultimate.client.render.blockentity.PropRenderer;
import com.flansmodultimate.client.render.blockentity.TeamBannerRenderer;
import com.flansmodultimate.client.render.entity.*;
import com.flansmodultimate.client.render.item.CustomItemRenderers;
import com.flansmodultimate.client.render.layer.*;
import com.flansmodultimate.client.render.thermal.VehicleThermalRenderer;
import com.flansmodultimate.common.block.entity.TeamSpawnerBlockEntity;
import com.flansmodultimate.common.item.*;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.content.ContentManager;
import com.flansmodultimate.platform.client.ClientPlatform;
import com.flansmodultimate.platform.item.ItemStackData;
import com.flansmodultimate.platform.registry.RegistryEntry;
import com.flansmodultimate.util.FlansLog;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.event.sound.SoundEngineLoadEvent;
import org.jetbrains.annotations.NotNull;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;

import java.util.*;
import java.util.stream.Collectors;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
@EventBusSubscriber(modid = FlansMod.MOD_ID, value = Dist.CLIENT)
public final class ModClientEventHandler
{
    /** Opaque ARGB: the 1.21 item renderer reads the tint's alpha byte. */
    private static final int CAPTURE_POINT_ITEM_TINT = 0xFFFFD966;
    private static boolean isSoundEngineInitialized;

    @SubscribeEvent
    public static void clientSetup(FMLClientSetupEvent event)
    {
        // The config screen, menu screens and EntityCulling are set up by platform/event/ClientModEvents.
        event.enqueueWork(() ->
        {
            CustomItemRenderers.registerAll();
            EraClientState.addListener(EraClientViews::refreshCreativeTabs);
            DistantHorizonsClient.init();

            // Paintjob registrations
            for (RegistryEntry<Item> item : FlansMod.getItems())
            {
                if (item.get() instanceof IPaintableItem<?>)
                {
                    ItemProperties.register(item.get(), FlansMod.PAINTJOB, (stack, level, entity, seed) ->
                    {
                        CompoundTag tag = ItemStackData.copy(stack);
                        return tag.contains(IPaintableItem.NBT_PAINTJOB_ID) ? tag.getInt(IPaintableItem.NBT_PAINTJOB_ID) : 0;
                    });
                }

                // Like the trident's, lets a model switch to a raised pose while a throw is charged
                if (item.get() instanceof GunItem gunItem && gunItem.getConfigType().isThrowable())
                {
                    ItemProperties.register(item.get(), FlansMod.THROWING, (stack, level, entity, seed) -> entity != null && gunItem.isChargingThrow(entity, stack) ? 1F : 0F);
                }
            }
            ItemProperties.register(FlansModItems.opStick.get(), ResourceLocation.fromNamespaceAndPath(FlansMod.FLANSMOD_ID, "teams_mode"),
                (stack, level, entity, seed) -> ItemOpStick.getMode(stack).ordinal());

            // The Test Bridge, or PromptBridge with the same API, is rarely installed, so its classes
            // must not be touched before this check. The literal mod id is deliberate: naming a
            // constant from the bridge would load a bridge class to read it.
            if (ModList.get().isLoaded("testbridge") || ModList.get().isLoaded("promptbridge"))
                TestBridgeHooks.register();
        });
    }

    /** Greys the slots of items an era restriction blocks for the local player. */
    @SubscribeEvent
    public static void onRegisterItemDecorations(RegisterItemDecorationsEvent event)
    {
        for (RegistryEntry<Item> item : FlansMod.getItems())
        {
            if (item.get() instanceof IFlanItem<?>)
                event.register(item.get(), (graphics, font, stack, x, y) ->
                {
                    EraClientViews.renderSlotOverlay(graphics, stack, x, y);
                    return false;
                });
        }
    }

    @SubscribeEvent
    public static void onModifyBakingResult(ModelEvent.ModifyBakingResult event)
    {
        // Asks the registry, because hidden items that stand in for merged ones are missing in FlansMod.getItems()
        Set<ResourceLocation> customRenderedItemIds = BuiltInRegistries.ITEM.stream().filter(ICustomRendereredItem.class::isInstance).map(BuiltInRegistries.ITEM::getKey)
            .collect(Collectors.toUnmodifiableSet());

        // Wrap all variants in one pass. Large legacy installations can have
        // thousands of registered Flan items, so one full map scan per item is
        // prohibitively expensive during every resource reload.
        event.getModels().replaceAll((location, original) ->
        {
            BakedModel model = ItemIconAtlas.wrap(location, original);
            if (customRenderedItemIds.contains(ClientPlatform.modelItemId(location)) && !(model instanceof BewlrRoutingModel))
                return new BewlrRoutingModel(model);
            return model;
        });
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    @SubscribeEvent
    public static void registerArmorLayer(EntityRenderersEvent.AddLayers event)
    {
        for (var skin : event.getSkins())
        {
            var renderer = event.getSkin(skin);
            if (renderer instanceof PlayerRenderer playerRenderer)
                ArmorLayers.ensureOn(playerRenderer, skin == PlayerSkin.Model.SLIM);
        }

        for (EntityType<?> entityType : event.getEntityTypes())
        {
            EntityType<? extends LivingEntity> livingType = (EntityType<? extends LivingEntity>) entityType;
            EntityRenderer<? extends LivingEntity> renderer = event.getRenderer(livingType);

            if (renderer instanceof LivingEntityRenderer<?, ?> livingRenderer && livingRenderer.getModel() instanceof HumanoidModel<?>)
            {
                livingRenderer.addLayer(new CustomArmorLayer<>((RenderLayerParent) livingRenderer));
                livingRenderer.addLayer(new ArmorCapeLayer<>((RenderLayerParent) livingRenderer));
            }
        }
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event)
    {
        event.registerEntityRenderer(FlansModEntities.bulletEntity.get(), BulletRenderer::new);
        event.registerEntityRenderer(FlansModEntities.grenadeEntity.get(), GrenadeRenderer::new);
        event.registerEntityRenderer(FlansModEntities.thrownGunEntity.get(), ThrownGunRenderer::new);
        event.registerEntityRenderer(FlansModEntities.thrownSaberEntity.get(), ThrownSaberRenderer::new);
        event.registerEntityRenderer(FlansModEntities.projectedImageEntity.get(), ProjectedImageRenderer::new);
        event.registerEntityRenderer(FlansModEntities.deployedGunEntity.get(), DeployableGunRenderer::new);
        event.registerEntityRenderer(FlansModEntities.aaGunEntity.get(), AAGunRenderer::new);
        event.registerEntityRenderer(FlansModEntities.parachuteEntity.get(), ParachuteRenderer::new);
        event.registerEntityRenderer(FlansModEntities.planeEntity.get(), DriveableRenderer::new);
        event.registerEntityRenderer(FlansModEntities.vehicleEntity.get(), DriveableRenderer::new);
        event.registerEntityRenderer(FlansModEntities.mechaEntity.get(), DriveableRenderer::new);
        event.registerEntityRenderer(FlansModEntities.seatEntity.get(), InvisibleEntityRenderer::new);
        event.registerEntityRenderer(FlansModEntities.wheelEntity.get(), InvisibleEntityRenderer::new);
        event.registerEntityRenderer(FlansModEntities.flagpoleEntity.get(), TeamObjectRenderer::new);
        event.registerEntityRenderer(FlansModEntities.flagEntity.get(), TeamObjectRenderer::new);
        event.registerEntityRenderer(FlansModEntities.placedFlagEntity.get(), PlacedFlagRenderer::new);
        event.registerEntityRenderer(FlansModEntities.gunItemEntity.get(), net.minecraft.client.renderer.entity.ItemEntityRenderer::new);
        event.registerEntityRenderer(FlansModEntities.teamItemEntity.get(), net.minecraft.client.renderer.entity.ItemEntityRenderer::new);
        event.registerEntityRenderer(FlansModEntities.botEntity.get(), BotRenderer::new);
        event.registerEntityRenderer(FlansModEntities.evilCrewEntity.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);
        event.registerEntityRenderer(FlansModEntities.propSeatEntity.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);
        event.registerBlockEntityRenderer(FlansModBlocks.itemHolderBlockEntity.get(), ItemHolderRenderer::new);
        event.registerBlockEntityRenderer(FlansModBlocks.propBlockEntity.get(), context -> new PropRenderer());
        event.registerBlockEntityRenderer(FlansModBlocks.capturePointBlockEntity.get(), CapturePointRenderer::new);
        event.registerBlockEntityRenderer(FlansModBlocks.teamBannerBlockEntity.get(), context -> new TeamBannerRenderer());
    }

    @SubscribeEvent
    public static void registerParticles(RegisterParticleProvidersEvent event)
    {
        event.registerSpriteSet(FlansModParticles.legacyBloodParticle.get(), sprites -> new LegacyEffectParticle.Provider(sprites, LegacyEffectParticle.Style.BLOOD));
        event.registerSpriteSet(FlansModParticles.legacyOverkillParticle.get(), sprites -> new LegacyEffectParticle.Provider(sprites, LegacyEffectParticle.Style.OVERKILL));
        event.registerSpriteSet(FlansModParticles.legacyTankDeathParticle.get(), sprites -> new LegacyEffectParticle.Provider(sprites, LegacyEffectParticle.Style.TANK_DEATH));
        event.registerSpriteSet(FlansModParticles.legacyShipDeathParticle.get(), sprites -> new LegacyEffectParticle.Provider(sprites, LegacyEffectParticle.Style.SHIP_DEATH));
        event.registerSpriteSet(FlansModParticles.legacyNukeParticle.get(), sprites -> new LegacyEffectParticle.Provider(sprites, LegacyEffectParticle.Style.NUKE));
        event.registerSpriteSet(FlansModParticles.legacySmokeShellParticle.get(), sprites -> new LegacyEffectParticle.Provider(sprites, LegacyEffectParticle.Style.SMOKE_SHELL));
        event.registerSpriteSet(FlansModParticles.legacyMustardParticle.get(), sprites -> new LegacyEffectParticle.Provider(sprites, LegacyEffectParticle.Style.MUSTARD));
        event.registerSpriteSet(FlansModParticles.legacyChlorineParticle.get(), sprites -> new LegacyEffectParticle.Provider(sprites, LegacyEffectParticle.Style.CHLORINE));
        event.registerSpriteSet(FlansModParticles.legacyWaterParticle.get(), sprites -> new LegacyEffectParticle.Provider(sprites, LegacyEffectParticle.Style.WATER));
        event.registerSpriteSet(FlansModParticles.legacyWaterMiniParticle.get(), sprites -> new LegacyEffectParticle.Provider(sprites, LegacyEffectParticle.Style.WATER_MINI));
        event.registerSpriteSet(FlansModParticles.legacyShipSmokeParticle.get(), sprites -> new LegacyEffectParticle.Provider(sprites, LegacyEffectParticle.Style.SHIP_SMOKE));
        event.registerSpriteSet(FlansModParticles.legacyGunSmokeParticle.get(), sprites -> new LegacyEffectParticle.Provider(sprites, LegacyEffectParticle.Style.GUN_SMOKE));
        event.registerSpriteSet(FlansModParticles.powderSmokeParticle.get(), sprites -> new LegacyEffectParticle.Provider(sprites, LegacyEffectParticle.Style.POWDER_SMOKE));
        event.registerSpriteSet(FlansModParticles.legacyLockedParticle.get(), sprites -> new LegacyEffectParticle.Provider(sprites, LegacyEffectParticle.Style.LOCKED));
        event.registerSpriteSet(FlansModParticles.legacyFlasherParticle.get(), sprites -> new LegacyEffectParticle.Provider(sprites, LegacyEffectParticle.Style.FLASHER));
        event.registerSpriteSet(FlansModParticles.legacyNuFlashParticle.get(), sprites -> new LegacyEffectParticle.Provider(sprites, LegacyEffectParticle.Style.NU_FLASH));
        event.registerSpriteSet(FlansModParticles.legacyNuMuzzleParticle.get(), sprites -> new LegacyEffectParticle.Provider(sprites, LegacyEffectParticle.Style.NU_MUZZLE));
        event.registerSpriteSet(FlansModParticles.legacyNuSparkParticle.get(), sprites -> new LegacyEffectParticle.Provider(sprites, LegacyEffectParticle.Style.NU_SPARK));
        event.registerSpriteSet(FlansModParticles.legacyCasingParticle.get(), sprites -> new LegacyEffectParticle.Provider(sprites, LegacyEffectParticle.Style.CASING));
        event.registerSpriteSet(FlansModParticles.legacyTurretTestParticle.get(), sprites -> new LegacyEffectParticle.Provider(sprites, LegacyEffectParticle.Style.TURRET_TEST));
        event.registerSpriteSet(FlansModParticles.classicMuzzleParticle.get(), FmMuzzleFlashParticle.Provider::new);
        event.registerSpriteSet(FlansModParticles.afterburnParticle.get(), AfterburnParticle.Provider::new);
        event.registerSpriteSet(FlansModParticles.bigSmokeParticle.get(), BigSmokeParticle.Provider::new);
        event.registerSpriteSet(FlansModParticles.blastPuffParticle.get(), BlastPuffParticle.Provider::new);
        event.registerSpriteSet(FlansModParticles.debris1Particle.get(), Debris1Particle.Provider::new);
        event.registerSpriteSet(FlansModParticles.explodeParticle.get(), LegacyExplodeParticle.Provider::new);
        event.registerSpriteSet(FlansModParticles.fireExplosionParticle.get(), FireExplosionParticle.Provider::new);
        event.registerSpriteSet(FlansModParticles.groundBloodParticle.get(), GroundBloodParticle.Provider::new);
        event.registerSpriteSet(FlansModParticles.flareParticle.get(), FlareParticle.Provider::new);
        event.registerSpriteSet(FlansModParticles.flashParticle.get(), FlashParticle.Provider::new);
        event.registerSpriteSet(FlansModParticles.fmFlameParticle.get(), FmFlameParticle.Provider::new);
        event.registerSpriteSet(FlansModParticles.fmMuzzleFlashParticle.get(), FmMuzzleFlashParticle.Provider::new);
        event.registerSpriteSet(FlansModParticles.fmSmokeParticle.get(), FmSmokeParticle.Provider::new);
        event.registerSpriteSet(FlansModParticles.fmTracerParticle.get(), FmTracerParticle.Provider::new);
        event.registerSpriteSet(FlansModParticles.fmTracerGreenParticle.get(), FmTracerParticle.Provider::new);
        event.registerSpriteSet(FlansModParticles.fmTracerRedParticle.get(), FmTracerParticle.Provider::new);
        event.registerSpriteSet(FlansModParticles.rocketExhaustParticle.get(), RocketExhaustParticle.Provider::new);
        event.registerSpriteSet(FlansModParticles.smokeBurstParticle.get(), SmokeBurstParticle.Provider::new);
        event.registerSpriteSet(FlansModParticles.smokeGrenadeParticle.get(), SmokeGrenadeParticle.Provider::new);
        event.registerSpriteSet(FlansModParticles.groundDustParticle.get(), GroundDustProvider::new);
        event.registerSpriteSet(FlansModParticles.glintParticle.get(), sprites -> new TintedEffectParticle.Provider(sprites, TintedEffectParticle.Style.GLINT));
        event.registerSpriteSet(FlansModParticles.mistParticle.get(), sprites -> new TintedEffectParticle.Provider(sprites, TintedEffectParticle.Style.MIST));
        event.registerSpriteSet(FlansModParticles.arcParticle.get(), sprites -> new TintedEffectParticle.Provider(sprites, TintedEffectParticle.Style.ARC));
    }

    /** Team spawners paint their overlay decal in the colour of the team that owns them. */
    @SubscribeEvent
    public static void registerBlockColors(RegisterColorHandlersEvent.Block event)
    {
        event.register((state, level, pos, tintIndex) ->
        {
            if (tintIndex != 0 || level == null || pos == null)
                return TeamSpawnerBlockEntity.UNOWNED_COLOUR;
            return level.getBlockEntity(pos) instanceof TeamSpawnerBlockEntity spawner ? spawner.getTeamColour() : TeamSpawnerBlockEntity.UNOWNED_COLOUR;
        }, FlansModBlocks.playerSpawner.get(), FlansModBlocks.itemSpawner.get(), FlansModBlocks.vehicleSpawner.get());
    }

    @SubscribeEvent
    public static void registerItemColors(RegisterColorHandlersEvent.Item event)
    {
        // A spawner in the inventory belongs to no team yet
        event.register((stack, tintIndex) -> tintIndex == 0 ? 0xFF000000 | TeamSpawnerBlockEntity.UNOWNED_COLOUR : 0xFFFFFFFF, FlansModItems.playerSpawnerItem.get(),
            FlansModItems.itemSpawnerItem.get(), FlansModItems.vehicleSpawnerItem.get());
        // The capture point shares the flagpole icon; a gold tint tells the two apart
        event.register((stack, tintIndex) -> CAPTURE_POINT_ITEM_TINT, FlansModItems.capturePointItem.get());

        event.register((stack, tintIndex) ->
        {
            Item item = stack.getItem();
            if (item instanceof IFlanItem<?> flanItem)
                // Legacy content packs store colours as 24-bit RGB. The 1.21
                // item renderer reads ARGB and would treat the missing high
                // byte as alpha=0, making tinted items transparent; 1.20.1
                // ignores the alpha byte.
                return 0xFF000000 | LayeredIcons.getColour(flanItem.getConfigType(), stack, tintIndex);
            return 0xFFFFFFFF;
        }, FlansMod.getItems().stream().map(RegistryEntry::get).toArray(Item[]::new));
    }

    @SubscribeEvent
    public static void registerKeyMappings(RegisterKeyMappingsEvent event)
    {
        KeyInputHandler.registerKeys(event::register);
    }

    @SubscribeEvent
    public static void onClientReload(RegisterClientReloadListenersEvent event)
    {
        event.registerReloadListener(new SimplePreparableReloadListener<List<String>>()
        {
            // The texture check walks every pack: it runs on a reload worker, leaving the render thread the resets and the log.
            @Override
            @NotNull
            protected List<String> prepare(@NotNull ResourceManager resourceManager, @NotNull ProfilerFiller profiler)
            {
                return ContentManager.findMissingModelTextures(resourceManager);
            }

            @Override
            protected void apply(@NotNull List<String> missingTextures, @NotNull ResourceManager resourceManager, @NotNull ProfilerFiller profiler)
            {
                VehicleThermalRenderer.reset();
                RemoteDroneFeedRenderer.reset();
                ModelCache.reload();
                LegacyMeshRenderer.clearCache();
                PlayerSkinOverrides.clearValidationCache();
                ArmorCapeLayer.clearValidationCache();
                missingTextures.forEach(FlansLog.log::warn);
            }
        });
    }

    @SubscribeEvent
    public static void onSoundEngineLoad(SoundEngineLoadEvent event)
    {
        // Only start checking for missing sounds if the sound engine has been initialized once
        if (!isSoundEngineInitialized)
        {
            isSoundEngineInitialized = true;
            return;
        }

        SoundManager soundManager = event.getEngine().soundManager;

        FlansMod.getSoundsOrigins().entrySet().stream()
            .sorted(Comparator.<Map.Entry<ResourceLocation, TypeFile>, String>comparing(e -> e.getValue().getContentPack().getName(), Comparator.naturalOrder())
                .thenComparing(e -> e.getValue().getType(), Comparator.naturalOrder()).thenComparing(e -> e.getValue().getName(), Comparator.naturalOrder()))
            .forEach(e ->
            {
                if (soundManager.getSoundEvent(e.getKey()) == null)
                    FlansLog.log.warn("Missing sound {}: {}", e.getKey(), e.getValue());
            });
    }
}
