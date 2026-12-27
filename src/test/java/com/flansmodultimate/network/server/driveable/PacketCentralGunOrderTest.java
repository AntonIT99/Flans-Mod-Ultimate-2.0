package com.flansmodultimate.network.server.driveable;

import com.flansmodultimate.common.driveables.CentralGunControl;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.flansmodultimate.platform.network.PacketBuffer;
import com.flansmodultimate.platform.network.TestPacketBuffers;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PacketCentralGunOrderTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void theOrderReachesTheNamedDriveable()
    {
        var buffer = TestPacketBuffers.buffer();
        try
        {
            new PacketCentralGunOrder(42, CentralGunControl.Order.FIRE, true).encodeInto(new PacketBuffer(buffer));
            PacketCentralGunOrder decoded = new PacketCentralGunOrder();
            decoded.decodeInto(new PacketBuffer(buffer));
            assertEquals(0, buffer.readableBytes());

            ServerPlayer player = mock(ServerPlayer.class);
            ServerLevel level = mock(ServerLevel.class);
            Driveable driveable = mock(Driveable.class);
            when(level.getEntity(42)).thenReturn(driveable);
            decoded.handleServerSide(player, level);
            verify(driveable).orderCentralGuns(player, CentralGunControl.Order.FIRE, true);
        }
        finally
        {
            buffer.release();
        }
        assertTrue(PacketHandler.serverPacketTypes().contains(PacketCentralGunOrder.class));
    }

    @Test
    void anUnknownOrderDoesNothing()
    {
        var buffer = TestPacketBuffers.buffer();
        try
        {
            buffer.writeInt(42).writeByte(99).writeBoolean(true);
            PacketCentralGunOrder decoded = new PacketCentralGunOrder();
            decoded.decodeInto(new PacketBuffer(buffer));
            ServerLevel level = mock(ServerLevel.class);
            Driveable driveable = mock(Driveable.class);
            when(level.getEntity(42)).thenReturn(driveable);
            ServerPlayer player = mock(ServerPlayer.class);
            decoded.handleServerSide(player, level);
            verify(driveable).orderCentralGuns(player, CentralGunControl.Order.NONE, true);
        }
        finally
        {
            buffer.release();
        }
    }
}
