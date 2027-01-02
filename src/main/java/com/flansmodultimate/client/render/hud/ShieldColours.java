package com.flansmodultimate.client.render.hud;

import com.flansmodultimate.common.driveables.damage.HullDeflector;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/** Colours of the sides of a deflector shield in the readouts: its own when strong, red when weak, and blinking while it is broken. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ShieldColours
{
    /** A craft as long as wide, which splits the ring around it evenly. */
    static final AABB CRAFT = new AABB(-1D, 0D, -1D, 1D, 0D, 1D);

    private static final int WEAK = 0xFFFF3A2A;
    private static final int OUT = 0xFF5A1C18;
    private static final long BLINK_MILLIS = 400L;
    /** Share of the strength from which a side shows its full colour. */
    private static final float STRONG = 0.8F;

    static int of(HullDeflector shield, int region, int full, long millis)
    {
        if (!shield.holds(region))
            return millis / BLINK_MILLIS % 2L == 0L ? WEAK : OUT;
        return FastColor.ARGB32.lerp(Mth.clamp(shield.strength(region) / STRONG, 0F, 1F), WEAK, 0xFF000000 | full);
    }
}
