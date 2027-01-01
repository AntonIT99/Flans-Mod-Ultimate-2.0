package com.flansmodultimate.platform.event;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.client.EntityCullingCompat;
import com.flansmodultimate.client.gui.ModMenuScreens;
import com.flansmodultimate.client.gui.options.FlansSettingsHubScreen;
import com.flansmodultimate.client.model.ItemIconAtlas;
import com.flansmodultimate.client.render.gpu.GpuModelCache;
import com.flansmodultimate.client.render.hud.ClientHudOverlays;
import com.flansmodultimate.common.item.CustomArmorItem;
import com.flansmodultimate.common.item.ICustomRendereredItem;
import com.flansmodultimate.content.SelectableSoundPacks;
import com.flansmodultimate.hooks.ClientHooks;
import com.flansmodultimate.platform.client.HudOverlayPlatform;
import com.flansmodultimate.platform.render.ColouredLightShader;
import com.flansmodultimate.platform.render.ImpostorShaders;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterMaterialAtlasesEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RegisterSpriteSourceTypesEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.event.AddPackFindersEvent;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;

/**
 * NeoForge client mod-bus subscribers whose events or registration hooks differ between loaders: the mod list config screen,
 * menu screens, compatibility setup, item client extensions, HUD layers, shaders and the item icon atlas. The shared client setup stays in
 * ModClientEventHandler.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
@EventBusSubscriber(modid = FlansMod.MOD_ID, value = Dist.CLIENT)
public final class ClientModEvents
{
    @SubscribeEvent
    public static void registerSoundPackSelection(AddPackFindersEvent event)
    {
        SelectableSoundPacks.setSelection(() -> Minecraft.getInstance().getResourcePackRepository().getSelectedIds());
    }

    @SubscribeEvent
    public static void clientSetup(FMLClientSetupEvent event)
    {
        // The Config button of the mod list opens the same screen as the pause menu button
        ModList.get().getModContainerById(FlansMod.MOD_ID)
            .ifPresent(container -> container.registerExtensionPoint(IConfigScreenFactory.class, (IConfigScreenFactory) (mod, parent) -> new FlansSettingsHubScreen(parent)));
    }

    /** EntityCulling on NeoForge creates its instance during client setup, which is complete by now. */
    @SubscribeEvent
    public static void loadComplete(FMLLoadCompleteEvent event)
    {
        event.enqueueWork(EntityCullingCompat::init);
    }

    @SubscribeEvent
    public static void registerMenuScreens(RegisterMenuScreensEvent event)
    {
        ModMenuScreens.register(event::register);
    }

    @SubscribeEvent
    public static void registerClientExtensions(RegisterClientExtensionsEvent event)
    {
        // Asks the registry, because hidden items that stand in for merged ones are missing in FlansMod.getItems()
        Item[] customRenderedItems = BuiltInRegistries.ITEM.stream().filter(ICustomRendereredItem.class::isInstance).toArray(Item[]::new);
        if (customRenderedItems.length > 0)
            event.registerItem(ClientHooks.RENDER.customItemExtensions(), customRenderedItems);
        Item[] armor = BuiltInRegistries.ITEM.stream().filter(CustomArmorItem.class::isInstance).toArray(Item[]::new);
        if (armor.length > 0)
            event.registerItem(ClientHooks.RENDER.armorItemExtensions(), armor);
    }

    @SubscribeEvent
    public static void registerOverlays(RegisterGuiLayersEvent event)
    {
        ClientHudOverlays.register(HudOverlayPlatform.registrar(event));
    }

    @SubscribeEvent
    public static void registerGpuModelShader(RegisterShadersEvent event)
    {
        GpuModelCache.registerShader(event);
        ImpostorShaders.register(event);
        ColouredLightShader.register(event);
    }

    /** Forge has no atlas registration hook, so it adds the item icon atlas from a {@code ModelManager} mixin instead. */
    @SubscribeEvent
    public static void registerItemIconAtlas(RegisterMaterialAtlasesEvent event)
    {
        event.register(ItemIconAtlas.ATLAS, ItemIconAtlas.ATLAS_INFO);
        ItemIconAtlas.readVideoMemoryBudget();
    }

    /** Vanilla's own registration would put the type in the minecraft namespace. */
    @SubscribeEvent
    public static void registerItemIconSpriteSource(RegisterSpriteSourceTypesEvent event)
    {
        event.register(ItemIconAtlas.SPRITE_SOURCE_TYPE_ID, ItemIconAtlas.spriteSourceType());
    }
}
