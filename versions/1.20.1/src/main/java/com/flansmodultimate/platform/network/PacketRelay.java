package com.flansmodultimate.platform.network;

import io.netty.buffer.Unpooled;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.core.RegistryAccess;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns packets of the game and its mods into bytes and back, for somebody who gets them in another dimension than the one they are about. What does not belong there is left out.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PacketRelay
{
    /** What concerns entities and effects at a place. Everything else is about the player themself or about blocks, which the world outside does not have. */
    private static final List<Class<?>> PASSED_ON = List.of(ClientboundAddPlayerPacket.class, ClientboundAddEntityPacket.class, ClientboundSetEntityDataPacket.class, ClientboundMoveEntityPacket.class, ClientboundTeleportEntityPacket.class,
        ClientboundRotateHeadPacket.class, ClientboundSetEntityMotionPacket.class, ClientboundSetEquipmentPacket.class, ClientboundUpdateAttributesPacket.class, ClientboundSetPassengersPacket.class,
        ClientboundSetEntityLinkPacket.class, ClientboundAnimatePacket.class, ClientboundEntityEventPacket.class, ClientboundHurtAnimationPacket.class, ClientboundDamageEventPacket.class,
        ClientboundRemoveEntitiesPacket.class, ClientboundSoundPacket.class, ClientboundSoundEntityPacket.class, ClientboundLevelEventPacket.class, ClientboundLevelParticlesPacket.class,
        ClientboundExplodePacket.class, ClientboundCustomPayloadPacket.class);

    private static boolean isPassedOn(Packet<?> packet)
    {
        return PASSED_ON.stream().anyMatch(type -> type.isInstance(packet));
    }

    public static Connection connectionOf(ServerPlayer player)
    {
        return player.connection.connection;
    }

    /** @return what a packet consists of, each part ready to be sent */
    public static List<byte[]> pack(RegistryAccess registries, Packet<?> packet)
    {
        List<byte[]> packed = new ArrayList<>();
        if (packet instanceof ClientboundBundlePacket bundle)
            bundle.subPackets().forEach(part -> packed.addAll(pack(registries, part)));
        else if (isPassedOn(packet))
            packed.add(write(registries, packet));
        return packed;
    }

    // Part of the cross-version platform signature; other loader versions use the parameter.
    @SuppressWarnings("java:S1172")
    private static byte[] write(RegistryAccess registries, Packet<?> packet)
    {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try
        {
            buffer.writeVarInt(ConnectionProtocol.PLAY.getPacketId(PacketFlow.CLIENTBOUND, packet));
            packet.write(buffer);
            byte[] bytes = new byte[buffer.readableBytes()];
            buffer.readBytes(bytes);
            return bytes;
        }
        finally
        {
            buffer.release();
        }
    }

    /** Lets the client act on a packet at once. */
    // The registries are part of the cross-version platform signature. All packets that are passed on are for this listener.
    @SuppressWarnings({"unchecked", "java:S1172"})
    public static void handle(byte[] bytes, ClientGamePacketListener listener, RegistryAccess registries)
    {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.wrappedBuffer(bytes));
        Packet<?> packet = ConnectionProtocol.PLAY.createPacket(PacketFlow.CLIENTBOUND, buffer.readVarInt(), buffer);
        if (packet != null && isPassedOn(packet))
            ((Packet<ClientGamePacketListener>) packet).handle(listener);
    }
}
