package com.flansmodultimate.common.outside;

import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.outside.PacketOutsideEvents;
import com.flansmodultimate.network.client.outside.PacketOutsideWorld;
import com.flansmodultimate.platform.network.PacketRelay;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerPlayerConnection;

import java.util.ArrayList;
import java.util.List;

/**
 * Stands beside a ship in place of somebody in its rooms. The trackers of the entities there send it what they send the players around,
 * and it passes that on with a mark that says it is about the world outside. Server thread only.
 */
public final class OutsideWatcher implements ServerPlayerConnection
{
    /** One packet carries about this many bytes at most, far below what the game refuses. */
    private static final int BYTES_PER_PACKET = 200_000;

    /** Who gets what is sent to their player right now, because it is about an entity outside. */
    @Nullable
    private static OutsideWatcher redirected;
    /** What was packed last, since everybody in the same rooms gets the same. */
    @Nullable
    private static Packet<?> lastPacket;
    private static List<byte[]> lastPacked = List.of();

    @Getter
    private final ServerPlayer player;
    private final List<byte[]> waiting = new ArrayList<>();

    OutsideWatcher(ServerPlayer player, ServerLevel level)
    {
        this.player = player;
        PacketHandler.sendTo(new PacketOutsideWorld(level.dimension().location(), level.dimensionTypeRegistration().unwrapKey().orElseThrow().location()), player);
    }

    /** Passes on what the action sends the player, which is how the game introduces an entity to somebody and takes it away again. */
    public void redirect(Runnable action)
    {
        redirect(this, action);
    }

    private static void redirect(OutsideWatcher watcher, Runnable action)
    {
        OutsideWatcher before = redirected;
        redirected = watcher;
        try
        {
            action.run();
        }
        finally
        {
            redirected = before;
        }
    }

    /** @return whether the packet has been taken over and must not reach the player as it is */
    public static boolean takes(Connection connection, Packet<?> packet)
    {
        OutsideWatcher watcher = redirected;
        // Other threads send too, and read the field at any time.
        if (watcher == null || !watcher.player.server.isSameThread() || PacketRelay.connectionOf(watcher.player) != connection)
            return false;
        watcher.send(packet);
        return true;
    }

    @Override
    public void send(Packet<?> packet)
    {
        waiting.addAll(pack(player.server, packet));
    }

    private static List<byte[]> pack(MinecraftServer server, Packet<?> packet)
    {
        if (packet != lastPacket)
        {
            lastPacked = PacketRelay.pack(server.registryAccess(), packet);
            lastPacket = packet;
        }
        return lastPacked;
    }

    /** Sends everything that has come together. */
    void flush()
    {
        int from = 0;
        int bytes = 0;
        for (int i = 0; i < waiting.size(); i++)
        {
            bytes += waiting.get(i).length;
            if (bytes >= BYTES_PER_PACKET || i == waiting.size() - 1)
            {
                PacketHandler.sendTo(new PacketOutsideEvents(List.copyOf(waiting.subList(from, i + 1))), player);
                from = i + 1;
                bytes = 0;
            }
        }
        waiting.clear();
    }

    /** Lets the player forget the world outside. */
    void end()
    {
        waiting.clear();
        if (!player.hasDisconnected())
            PacketHandler.sendTo(new PacketOutsideWorld(), player);
    }

    /** Lets go of the last packet, which may hold on to a world. */
    static void forgetPacked()
    {
        lastPacket = null;
        lastPacked = List.of();
    }
}
