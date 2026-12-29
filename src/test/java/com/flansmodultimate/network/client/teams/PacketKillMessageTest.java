package com.flansmodultimate.network.client.teams;

import com.flansmodultimate.client.render.hud.KillMessageData;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.flansmodultimate.platform.network.PacketBuffer;
import com.flansmodultimate.platform.network.TestPacketBuffers;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.ChatFormatting;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PacketKillMessageTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void roundTripKeepsTheDestroyedDriveable() throws ReflectiveOperationException
    {
        assertRoundTrip(new KillMessageData(false, "panzerfaust", "Alex", ChatFormatting.BLUE, "Hans", ChatFormatting.RED, "tiger"));
        assertRoundTrip(new KillMessageData(true, "rifle", "Alex", ChatFormatting.BLUE, "Hans", ChatFormatting.RED));
    }

    private static void assertRoundTrip(KillMessageData message) throws ReflectiveOperationException
    {
        PacketBuffer buffer = new PacketBuffer(TestPacketBuffers.buffer());
        try
        {
            new PacketKillMessage(message).encodeInto(buffer);
            PacketKillMessage decoded = new PacketKillMessage();
            decoded.decodeInto(buffer);
            assertEquals(0, buffer.readableBytes());
            var field = PacketKillMessage.class.getDeclaredField("message");
            field.setAccessible(true);
            assertEquals(message, field.get(decoded));
        }
        finally
        {
            buffer.release();
        }
    }
}
