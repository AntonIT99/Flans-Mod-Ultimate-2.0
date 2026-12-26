package com.flansmodultimate.network.client;

import com.flansmodultimate.client.jetpack.JetpackClient;
import com.flansmodultimate.network.IClientPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.UUID;

/**
 * Whether a player's jetpack thrusts and how full its tank is. Sent to the player and everyone who sees them when thrust starts
 * or stops, to anyone who starts seeing them, and to the player now and then while the fuel changes. A shut-off is the server's
 * own decision, which the player's client has to follow.
 */
@NoArgsConstructor
public class PacketJetpackState implements IClientPacket
{
    private UUID playerUUID;
    private boolean thrusting;
    private boolean shutOff;
    private float fuel;

    public PacketJetpackState(UUID playerUUID, boolean thrusting, boolean shutOff, float fuel)
    {
        this.playerUUID = playerUUID;
        this.thrusting = thrusting;
        this.shutOff = shutOff;
        this.fuel = fuel;
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeUUID(playerUUID);
        data.writeBoolean(thrusting);
        data.writeBoolean(shutOff);
        data.writeFloat(fuel);
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        playerUUID = data.readUUID();
        thrusting = data.readBoolean();
        shutOff = data.readBoolean();
        fuel = data.readFloat();
    }

    @Override
    public void handleClientSide(@NotNull Player player, @NotNull Level level)
    {
        JetpackClient.receive(player, playerUUID, thrusting, shutOff, fuel);
    }
}
