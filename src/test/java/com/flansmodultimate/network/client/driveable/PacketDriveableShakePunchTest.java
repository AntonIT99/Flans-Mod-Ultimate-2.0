package com.flansmodultimate.network.client.driveable;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PacketDriveableShakePunchTest
{
    @Test
    void thePunchFadesOutToItsRange()
    {
        assertEquals(1F, PacketDriveableShakePunch.share(0D, 50F));
        assertEquals(0.5F, PacketDriveableShakePunch.share(25D, 50F), 1e-6F);
        assertEquals(0F, PacketDriveableShakePunch.share(60D, 50F));
        assertEquals(1F, PacketDriveableShakePunch.share(8D, 0F), "a cannonRecoil punch lands at full strength");
    }
}
