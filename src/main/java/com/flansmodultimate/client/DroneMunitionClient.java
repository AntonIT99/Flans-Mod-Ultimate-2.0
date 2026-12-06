package com.flansmodultimate.client;

import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.server.gun.PacketDroneMunitionInput;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

/**
 * The local player's side of the Labjac drone munitions: while a drone munition they fired flies, their drone keys go to the server,
 * on every change and every few ticks besides, so the server knows they still control it, as the fork's guidance packets did.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DroneMunitionClient
{
    /** The longest the server goes without a report while the player controls a drone, well inside the fork's 15-tick grace. */
    private static final int REPORT_INTERVAL = 3;

    private static long flyingAt = Long.MIN_VALUE;
    private static int lastHeld = -1;
    private static long reportedAt = Long.MIN_VALUE;

    /** Called by each drone munition on the client, every tick it flies. */
    public static void flying(@Nullable Entity owner)
    {
        Minecraft mc = Minecraft.getInstance();
        if (owner != null && owner == mc.player && mc.level != null)
            flyingAt = mc.level.getGameTime();
    }

    /** @return whether a drone munition the local player fired flew this tick or the last */
    public static boolean isFlyingOne(Minecraft mc)
    {
        return mc.level != null && mc.level.getGameTime() - flyingAt <= 1L;
    }

    public static void report(int held, int upTaps, int downTaps, int rightTaps, int leftTaps)
    {
        Minecraft mc = Minecraft.getInstance();
        long now = mc.level == null ? 0L : mc.level.getGameTime();
        boolean tapped = upTaps + downTaps + rightTaps + leftTaps > 0;
        if (held == lastHeld && !tapped && now - reportedAt < REPORT_INTERVAL && now >= reportedAt)
            return;
        PacketHandler.sendToServer(new PacketDroneMunitionInput(held, upTaps, downTaps, rightTaps, leftTaps));
        lastHeld = held;
        reportedAt = now;
    }
}
