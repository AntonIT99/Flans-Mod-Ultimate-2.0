package com.flansmodultimate.network.server.gun;

import com.flansmodultimate.common.guns.DroneMunitionControls;
import com.flansmodultimate.network.IServerPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * The keys a player commands their drone munitions with: the held climb, sink, yaw and hover keys of a rotorcraft drone, and how often
 * each missile control key was tapped since the last report, for a TPV drone. Intent only: the server decides what the drones do.
 */
@NoArgsConstructor
public class PacketDroneMunitionInput implements IServerPacket
{
    private int held;
    private int upTaps;
    private int downTaps;
    private int rightTaps;
    private int leftTaps;

    public PacketDroneMunitionInput(int held, int upTaps, int downTaps, int rightTaps, int leftTaps)
    {
        this.held = held;
        this.upTaps = upTaps;
        this.downTaps = downTaps;
        this.rightTaps = rightTaps;
        this.leftTaps = leftTaps;
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeByte(held & DroneMunitionControls.HELD_MASK);
        data.writeByte(clampTaps(upTaps));
        data.writeByte(clampTaps(downTaps));
        data.writeByte(clampTaps(rightTaps));
        data.writeByte(clampTaps(leftTaps));
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        held = data.readUnsignedByte() & DroneMunitionControls.HELD_MASK;
        upTaps = clampTaps(data.readUnsignedByte());
        downTaps = clampTaps(data.readUnsignedByte());
        rightTaps = clampTaps(data.readUnsignedByte());
        leftTaps = clampTaps(data.readUnsignedByte());
    }

    @Override
    public void handleServerSide(@NotNull ServerPlayer player, @NotNull ServerLevel level)
    {
        DroneMunitionControls.report(player.getUUID(), level.getGameTime(), held, upTaps, downTaps, rightTaps, leftTaps);
    }

    private static int clampTaps(int taps)
    {
        return Math.max(0, Math.min(DroneMunitionControls.MAX_TAPS, taps));
    }
}
