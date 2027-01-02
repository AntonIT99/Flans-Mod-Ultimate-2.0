package com.flansmodultimate.platform.network;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.neoforged.neoforge.network.connection.ConnectionType;

import net.minecraft.core.RegistryAccess;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Turns packets of the game and its mods into bytes and back, for somebody who gets them in another dimension than the one they are about. What does not belong there is left out.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PacketRelay
{
    /** What concerns entities and effects at a place. Everything else is about the player themself or about blocks, which the world outside does not have. */
    private static final List<Class<?>> PASSED_ON = List.of(ClientboundAddEntityPacket.class, ClientboundSetEntityDataPacket.class, ClientboundMoveEntityPacket.class, ClientboundTeleportEntityPacket.class,
        ClientboundRotateHeadPacket.class, ClientboundSetEntityMotionPacket.class, ClientboundSetEquipmentPacket.class, ClientboundUpdateAttributesPacket.class, ClientboundSetPassengersPacket.class,
        ClientboundSetEntityLinkPacket.class, ClientboundAnimatePacket.class, ClientboundEntityEventPacket.class, ClientboundHurtAnimationPacket.class, ClientboundDamageEventPacket.class,
        ClientboundRemoveEntitiesPacket.class, ClientboundSoundPacket.class, ClientboundSoundEntityPacket.class, ClientboundLevelEventPacket.class, ClientboundLevelParticlesPacket.class,
        ClientboundExplodePacket.class, ClientboundCustomPayloadPacket.class);

    private record Codec(RegistryAccess registries, StreamCodec<ByteBuf, Packet<? super ClientGamePacketListener>> packets)
    {}

    /** A server within the game has registries of its own, and its thread too. */
    private static final AtomicReference<Codec> SENDING = new AtomicReference<>();
    private static final AtomicReference<Codec> RECEIVING = new AtomicReference<>();

    private static boolean isPassedOn(Packet<?> packet)
    {
        return PASSED_ON.stream().anyMatch(type -> type.isInstance(packet));
    }

    public static Connection connectionOf(ServerPlayer player)
    {
        return player.connection.getConnection();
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

    private static byte[] write(RegistryAccess registries, Packet<?> packet)
    {
        ByteBuf buffer = Unpooled.buffer();
        try
        {
            codecFor(registries, SENDING).encode(buffer, sendable(packet));
            byte[] bytes = new byte[buffer.readableBytes()];
            buffer.readBytes(bytes);
            return bytes;
        }
        finally
        {
            buffer.release();
        }
    }

    @SuppressWarnings("unchecked") // All packets that are passed on are for this listener.
    private static Packet<? super ClientGamePacketListener> sendable(Packet<?> packet)
    {
        return (Packet<? super ClientGamePacketListener>) packet;
    }

    /** Lets the client act on a packet at once. */
    public static void handle(byte[] bytes, ClientGamePacketListener listener, RegistryAccess registries)
    {
        Packet<? super ClientGamePacketListener> packet = codecFor(registries, RECEIVING).decode(Unpooled.wrappedBuffer(bytes));
        if (isPassedOn(packet))
            packet.handle(listener);
    }

    /** Putting the codec of the game together takes longer than using it. */
    private static StreamCodec<ByteBuf, Packet<? super ClientGamePacketListener>> codecFor(RegistryAccess registries, AtomicReference<Codec> last)
    {
        Codec codec = last.get();
        if (codec == null || codec.registries != registries)
        {
            codec = new Codec(registries, GameProtocols.CLIENTBOUND_TEMPLATE.bind(RegistryFriendlyByteBuf.decorator(registries, ConnectionType.NEOFORGE)).codec());
            last.set(codec);
        }
        return codec.packets;
    }
}
