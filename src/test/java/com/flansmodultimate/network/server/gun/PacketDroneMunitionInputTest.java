package com.flansmodultimate.network.server.gun;

import com.flansmodultimate.common.guns.DroneMunitionControls;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.platform.network.PacketBuffer;
import com.flansmodultimate.platform.network.TestPacketBuffers;
import io.netty.buffer.ByteBufUtil;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PacketDroneMunitionInputTest
{
    @Test
    void theDroneKeysSurviveThePacketRoundTripWithinTheirLimits()
    {
        byte[] bytes = encode(new PacketDroneMunitionInput(DroneMunitionControls.CLIMB | DroneMunitionControls.HOVER | 0x80, 2, 0, 1, 99));
        assertArrayEquals(new byte[] {(byte) (DroneMunitionControls.CLIMB | DroneMunitionControls.HOVER), 2, 0, 1, (byte) DroneMunitionControls.MAX_TAPS}, bytes);
        var input = TestPacketBuffers.wrap(bytes);
        try
        {
            PacketDroneMunitionInput decoded = new PacketDroneMunitionInput();
            decoded.decodeInto(new PacketBuffer(input));
            assertEquals(0, input.readableBytes());
            assertArrayEquals(bytes, encode(decoded));
        }
        finally
        {
            input.release();
        }
        assertTrue(PacketHandler.serverPacketTypes().contains(PacketDroneMunitionInput.class));
        assertFalse(PacketHandler.clientPacketTypes().contains(PacketDroneMunitionInput.class));
    }

    private static byte[] encode(PacketDroneMunitionInput packet)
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
