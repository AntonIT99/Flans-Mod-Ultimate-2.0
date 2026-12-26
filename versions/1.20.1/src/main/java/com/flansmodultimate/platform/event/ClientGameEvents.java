package com.flansmodultimate.platform.event;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.client.ProneClient;
import com.flansmodultimate.client.jetpack.JetpackClient;
import com.flansmodultimate.client.debug.*;
import com.flansmodultimate.client.sound.SoundSpatialization;
import com.flansmodultimate.common.driveables.collision.HullCarry;
import com.flansmodultimate.event.handler.ClientEventHandler;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.sound.PlaySoundSourceEvent;
import net.minecraftforge.client.event.sound.PlayStreamingSourceEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Forge client game-bus subscribers for events whose type, phase or accessors differ between loaders.
 * They adapt the event and call the shared handlers.
 */
@Mod.EventBusSubscriber(modid = FlansMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ClientGameEvents
{
    private ClientGameEvents()
    {}

    @SubscribeEvent
    public static void onPlaySoundSource(PlaySoundSourceEvent event)
    {
        SoundSpatialization.apply(event.getSound(), event.getChannel());
    }

    @SubscribeEvent
    public static void onPlayStreamingSource(PlayStreamingSourceEvent event)
    {
        SoundSpatialization.apply(event.getSound(), event.getChannel());
    }

    @SubscribeEvent
    public static void onRegisterClientCommands(RegisterClientCommandsEvent event)
    {
        RenderDiagnosticsCommand.register(event.getDispatcher());
        AimOffsetDebugCommand.register(event.getDispatcher());
        ReloadModelsCommand.register(event.getDispatcher());
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event)
    {
        if (event.phase == TickEvent.Phase.START)
        {
            HullCarry.beginClientTick();
            ClientEventHandler.onClientTickStart();
            return;
        }
        ClientEventHandler.onClientTick();
        com.flansmodultimate.apocalyse.event.handler.ClientEventHandler.onClientTick();
    }

    @SubscribeEvent
    public static void onMovementInputUpdate(MovementInputUpdateEvent event)
    {
        ProneClient.filterMovementInput(event.getEntity(), event.getInput());
        JetpackClient.tickMovement(event.getEntity(), event.getInput());
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event)
    {
        if (event.phase == TickEvent.Phase.START)
            ClientEventHandler.onRenderFrameStart();
        else
            ClientEventHandler.onRenderTick();
    }

    /** Crosshair pre: the hit marker replaces the vanilla crosshair when it should be hidden. */
    @SubscribeEvent
    public static void onPreRenderGuiOverlay(RenderGuiOverlayEvent.Pre event)
    {
        if (event.getOverlay() == VanillaGuiOverlay.CROSSHAIR.type() && ClientEventHandler.hidesCrosshair())
        {
            ClientEventHandler.renderCrosshairHitMarker(event.getGuiGraphics(), event.getPartialTick());
            event.setCanceled(true);
        }
    }

    /** Crosshair post: the hit marker is drawn over the vanilla crosshair. */
    @SubscribeEvent
    public static void onPostRenderGuiOverlay(RenderGuiOverlayEvent.Post event)
    {
        if (event.getOverlay() == VanillaGuiOverlay.CROSSHAIR.type())
            ClientEventHandler.renderCrosshairHitMarker(event.getGuiGraphics(), event.getPartialTick());
    }
}
