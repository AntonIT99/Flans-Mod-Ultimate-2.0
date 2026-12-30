package com.flansmodultimate.platform.event;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.FlansModBlocks;
import com.flansmodultimate.FlansModEntities;
import com.flansmodultimate.apocalyse.ApocalypseDatapackSource;
import com.flansmodultimate.common.entity.bot.FlanBot;
import com.flansmodultimate.common.entity.EvilCrew;
import com.flansmodultimate.common.entity.ProjectedImage;
import com.flansmodultimate.common.integration.AgentHooks;
import com.flansmodultimate.compat.adastra.AdAstraCompat;
import com.flansmodultimate.config.ConfigBaking;
import com.flansmodultimate.config.ModApocalypseConfig;
import com.flansmodultimate.content.ContentManager;
import com.flansmodultimate.content.EnchantmentItemRepositorySource;
import com.flansmodultimate.content.ModRepositorySource;
import com.flansmodultimate.content.PackBlockTagSource;
import com.flansmodultimate.content.PackagedContentRepositorySource;
import com.flansmodultimate.content.SoundPriority;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;

import net.minecraft.server.packs.PackType;

import java.nio.file.Files;

/**
 * NeoForge mod-bus lifecycle subscribers: block capabilities, entity attributes, pack sources in loader insertion order and config baking.
 * Payloads and recipe conditions register from ModBootstrap; Forge does both in common setup.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
@EventBusSubscriber(modid = FlansMod.MOD_ID)
public final class CommonModEvents
{
    @SubscribeEvent
    public static void commonSetup(FMLCommonSetupEvent event)
    {
        event.enqueueWork(AdAstraCompat::init);
        // Checked first, because AgentHooks refers to classes of the bridge.
        if (ModList.get().isLoaded("testbridge") || ModList.get().isLoaded("promptbridge"))
            AgentHooks.register();
    }

    @SubscribeEvent
    public static void registerCapabilities(RegisterCapabilitiesEvent event)
    {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, FlansModBlocks.itemHolderBlockEntity.get(), (blockEntity, direction) -> blockEntity.getItemHandler());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, FlansModBlocks.paintjobTableBlockEntity.get(), (blockEntity, direction) -> blockEntity.getItemHandler());
    }

    @SubscribeEvent
    public static void registerAttributes(EntityAttributeCreationEvent event)
    {
        event.put(FlansModEntities.botEntity.get(), FlanBot.createAttributes().build());
        event.put(FlansModEntities.evilCrewEntity.get(), EvilCrew.createAttributes().build());
        event.put(FlansModEntities.projectedImageEntity.get(), ProjectedImage.createAttributes().build());
    }

    @SubscribeEvent
    public static void registerPack(AddPackFindersEvent event)
    {
        // NeoForge sorts within each repository source, then inserts required TOP packs
        // in reverse discovery order. Discover the sound overlay before packaged assets.
        if (event.getPackType() == PackType.CLIENT_RESOURCES)
            event.addRepositorySource(SoundPriority.repositorySource());
        event.addRepositorySource(PackagedContentRepositorySource.create(event.getPackType()));
        if (event.getPackType() == PackType.SERVER_DATA)
        {
            event.addRepositorySource(EnchantmentItemRepositorySource.create());
            event.addRepositorySource(PackBlockTagSource.create());
        }

        if (event.getPackType() == PackType.SERVER_DATA && ModApocalypseConfig.apocalypseDimensionDatapackEnabled())
            event.addRepositorySource(ApocalypseDatapackSource.create());

        if (ContentManager.getFlanFolder() != null && Files.exists(ContentManager.getFlanFolder()))
            event.addRepositorySource(new ModRepositorySource(ContentManager.getFlanFolder(), event.getPackType()));
    }

    @SubscribeEvent
    public static void onConfigLoading(ModConfigEvent.Loading event)
    {
        ConfigBaking.onConfigLoaded(event.getConfig().getSpec());
    }

    @SubscribeEvent
    public static void onConfigReloading(ModConfigEvent.Reloading event)
    {
        ConfigBaking.onConfigLoaded(event.getConfig().getSpec());
    }
}
