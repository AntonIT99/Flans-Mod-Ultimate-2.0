package com.flansmodultimate.apocalyse.client;

import com.flansmodultimate.apocalyse.common.entity.NukeDropEntity;
import com.flansmodultimate.platform.client.HudOverlayPlatform;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/** Counts the apocalypse in, once an AI-chip mecha has armed it, and whites out the view inside a nuclear blast. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ApocalypseHudOverlays
{
    private static final int TOP_MARGIN = 8;
    /** Below this many seconds the warning pulses. */
    private static final int URGENT_SECONDS = 10;
    private static final int CALM_COLOUR = 0xFFD54F;
    private static final int URGENT_COLOUR = 0xFF5252;
    private static final int WHITE = 0xFFFFFF;

    public static void register(HudOverlayPlatform.Registrar registrar)
    {
        registrar.aboveCameraOverlays("apocalypse_nuke_flash", NUKE_FLASH);
        registrar.aboveHotbar("apocalypse_countdown", COUNTDOWN);
    }

    public static final HudOverlayPlatform.HudLayer COUNTDOWN = (graphics, partialTick, screenWidth, screenHeight) ->
    {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.options.hideGui || minecraft.player == null || !ApocalypseClientState.isCountingDown())
            return;

        int ticks = ApocalypseClientState.getCountdownTicks();
        int seconds = Mth.positiveCeilDiv(ticks, 20);
        Component text = Component.translatable("hud.flansmodultimate.apocalypse_countdown", seconds);

        Font font = minecraft.font;
        int x = (screenWidth - font.width(text)) / 2;
        graphics.drawString(font, text, x, TOP_MARGIN, colourFor(seconds, ticks), true);
    };

    /** Every blast the player stands in whitens the view a little more, as in 1.12.2. */
    public static final HudOverlayPlatform.HudLayer NUKE_FLASH = (graphics, partialTick, screenWidth, screenHeight) ->
    {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null)
            return;

        for (Entity entity : minecraft.level.entitiesForRendering())
        {
            if (!(entity instanceof NukeDropEntity nuke) || nuke.getExplodedTicks() <= 0)
                continue;
            float radius = nuke.getBlastRadius(partialTick);
            int alpha = Math.round(nuke.getBlastAlpha(partialTick) * 255F);
            if (alpha > 0 && minecraft.player.distanceToSqr(nuke) < radius * radius)
                graphics.fill(0, 0, screenWidth, screenHeight, alpha << 24 | WHITE);
        }
    };

    private static int colourFor(int seconds, int ticks)
    {
        if (seconds > URGENT_SECONDS)
            return CALM_COLOUR;
        // One flash per second in the last stretch, so the warning cannot be read past.
        return ticks % 20 < 10 ? URGENT_COLOUR : CALM_COLOUR;
    }
}
