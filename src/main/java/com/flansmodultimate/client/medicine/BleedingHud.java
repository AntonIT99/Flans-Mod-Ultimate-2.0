package com.flansmodultimate.client.medicine;

import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.medicine.BleedingState;
import com.flansmodultimate.platform.client.HudOverlayPlatform;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.Locale;

/** A red bar below the crosshair with the blood left, and under it how badly the player bleeds. Hidden while healthy. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class BleedingHud
{
    private static final int WIDTH = 60;
    private static final int HEIGHT = 3;
    /** Below the crosshair, the attack indicator and the jetpack's fuel bar. */
    private static final int BELOW_CENTRE = 28;
    private static final int BACKGROUND = 0x80000000;
    private static final int BLOOD_COLOUR = 0xFFC01818;
    private static final int TEXT_COLOUR = 0xFFFFB0B0;
    private static final int FATAL_COLOUR = 0xFFFF3030;

    public static final HudOverlayPlatform.HudLayer LAYER = (g, partialTick, sw, sh) ->
    {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null || mc.player.isSpectator() || !mc.player.isAlive())
            return;
        BleedingState state = PlayerData.getInstance(mc.player).getBleeding();
        if (state.isHealthy())
            return;
        int left = (sw - WIDTH) / 2;
        int top = sh / 2 + BELOW_CENTRE;
        g.fill(left - 1, top - 1, left + WIDTH + 1, top + HEIGHT + 1, BACKGROUND);
        g.fill(left, top, left + Mth.ceil(WIDTH * state.getBlood() / BleedingState.FULL_BLOOD), top + HEIGHT, BLOOD_COLOUR);
        BleedingState.Severity severity = state.getSeverity();
        if (severity != BleedingState.Severity.NONE)
        {
            Component text = Component.translatable("hud.flansmodultimate.bleeding." + severity.name().toLowerCase(Locale.ROOT));
            g.drawCenteredString(mc.font, text, sw / 2, top + HEIGHT + 3, severity == BleedingState.Severity.INTERNAL ? FATAL_COLOUR : TEXT_COLOUR);
        }
    };
}
