package com.flansmodultimate.network.client.effects;

import com.flansmodultimate.common.guns.ImpactSparks;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.platform.network.PacketBuffer;
import com.flansmodultimate.platform.network.TestPacketBuffers;
import io.netty.buffer.ByteBufUtil;
import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

class PacketImpactSparksTest
{
    @Test
    void sparksKeepTheirPositionDirectionAndLook()
    {
        PacketBuffer original = new PacketBuffer(TestPacketBuffers.buffer());
        PacketBuffer encoded = new PacketBuffer(TestPacketBuffers.buffer());
        try
        {
            new PacketImpactSparks(new Vec3(29000123.125D, 72.5D, -918.125D), new Vec3(0D, 1D, 0D), new Vec3(-1D, 0D, 0D), new ImpactSparks(6, 0.1F, 0.4F, 1F, 1.4F)).encodeInto(original);
            byte[] expected = ByteBufUtil.getBytes(original);
            PacketImpactSparks decoded = new PacketImpactSparks();
            decoded.decodeInto(original);
            assertEquals(0, original.readableBytes());
            decoded.encodeInto(encoded);
            assertArrayEquals(expected, ByteBufUtil.getBytes(encoded));
        }
        finally
        {
            original.release();
            encoded.release();
        }
    }

    @Test
    void effectIsRegisteredWithoutLoadingClientRenderingClasses()
    {
        assertTrue(PacketHandler.clientPacketTypes().contains(PacketImpactSparks.class));
    }
}
