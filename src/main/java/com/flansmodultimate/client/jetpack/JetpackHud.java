package com.flansmodultimate.client.jetpack;

import com.flansmodultimate.platform.client.HudOverlayPlatform;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

/** A thin bar below the crosshair with the fuel left in the jetpack, while it is not full. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JetpackHud
{
    private static final int WIDTH = 40;
    private static final int HEIGHT = 2;
    /** Below the crosshair and the attack indicator under it. */
    private static final int BELOW_CENTRE = 22;
    private static final float LOW_FUEL = 0.25F;
    private static final int BACKGROUND = 0x80000000;
    private static final int FUEL_COLOUR = 0xFFFFFFFF;
    private static final int LOW_FUEL_COLOUR = 0xFFFF5555;

    public static final HudOverlayPlatform.HudLayer LAYER = (g, partialTick, sw, sh) ->
    {
        Minecraft mc = Minecraft.getInstance();
        float fuel = mc.options.hideGui ? -1F : JetpackClient.shownFuel(mc.player);
        if (fuel < 0F)
            return;
        int left = (sw - WIDTH) / 2;
        int top = sh / 2 + BELOW_CENTRE;
        g.fill(left - 1, top - 1, left + WIDTH + 1, top + HEIGHT + 1, BACKGROUND);
        g.fill(left, top, left + Mth.ceil(WIDTH * fuel), top + HEIGHT, fuel <= LOW_FUEL ? LOW_FUEL_COLOUR : FUEL_COLOUR);
    };
}
