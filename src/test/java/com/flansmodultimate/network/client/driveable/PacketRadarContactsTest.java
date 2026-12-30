package com.flansmodultimate.network.client.driveable;

import com.flansmodultimate.common.driveables.radar.RadarContact;
import com.flansmodultimate.common.driveables.radar.RadarStatus;
import com.flansmodultimate.platform.network.PacketBuffer;
import com.flansmodultimate.platform.network.TestPacketBuffers;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PacketRadarContactsTest
{
    @Test
    void aSweepSurvivesARoundTrip()
    {
        List<RadarContact> contacts = List.of(new RadarContact(RadarContact.Kind.AIRCRAFT, true, 1500.25D, 180D, -320.5D), new RadarContact(RadarContact.Kind.MISSILE, false, -8D, 70.5D, 4D));
        var buffer = TestPacketBuffers.buffer();
        new PacketRadarContacts(42, RadarStatus.COVERED, 40, 250F, contacts).encodeInto(new PacketBuffer(buffer));
        PacketRadarContacts decoded = new PacketRadarContacts();
        decoded.decodeInto(new PacketBuffer(buffer));

        assertEquals(42, decoded.getDriveableId());
        assertEquals(RadarStatus.COVERED, decoded.getStatus());
        assertEquals(40, decoded.getInterval());
        assertEquals(250F, decoded.getRange());
        assertEquals(contacts, decoded.getContacts());
        assertEquals(0, buffer.readableBytes());
    }

    @Test
    void implausibleValuesAreRejected()
    {
        assertRejected(1, 1_000_000);
        assertRejected(99, 0);
    }

    private static void assertRejected(int status, int count)
    {
        var buffer = TestPacketBuffers.buffer();
        buffer.writeVarInt(1);
        buffer.writeVarInt(status);
        buffer.writeVarInt(5);
        buffer.writeFloat(100F);
        buffer.writeVarInt(count);
        PacketRadarContacts packet = new PacketRadarContacts();
        PacketBuffer data = new PacketBuffer(buffer);
        assertThrows(IllegalStateException.class, () -> packet.decodeInto(data));
    }
}
