package com.flansmodultimate.network.client.driveable;

import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.platform.network.PacketBuffer;
import com.flansmodultimate.platform.network.TestPacketBuffers;
import io.netty.buffer.ByteBufUtil;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PacketRemoteDroneFeedLostTest
{
    @Test
    void theStaticSoundSurvivesThePacketRoundTrip()
    {
        for (String sound : new String[] {"dronestatic", ""})
        {
            byte[] bytes = encode(new PacketRemoteDroneFeedLost(sound));
            var input = TestPacketBuffers.wrap(bytes);
            try
            {
                PacketRemoteDroneFeedLost decoded = new PacketRemoteDroneFeedLost();
                decoded.decodeInto(new PacketBuffer(input));
                assertEquals(0, input.readableBytes());
                assertArrayEquals(bytes, encode(decoded));
            }
            finally
            {
                input.release();
            }
        }
        assertTrue(PacketHandler.clientPacketTypes().contains(PacketRemoteDroneFeedLost.class));
        assertFalse(PacketHandler.serverPacketTypes().contains(PacketRemoteDroneFeedLost.class));
    }

    private static byte[] encode(PacketRemoteDroneFeedLost packet)
    {
        var buffer = TestPacketBuffers.buffer();
        try
        {
            packet.encodeInto(new PacketBuffer(buffer));
            return ByteBufUtil.getBytes(buffer);
        }
        finally
        {
            buffer.release();
        }
    }
}
