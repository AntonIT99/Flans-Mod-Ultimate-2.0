package com.wolffsmod.npcs.properties;

import com.flansmodultimate.api.content.IContentType;
import com.flansmodultimate.api.driveables.IDriveableType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EvilModelRangesTest
{
    @Test
    void anEvilMachineLendsItsOwnSearchRangeForAggroAndFiring()
    {
        IDriveableType evil = mock(IDriveableType.class);
        when(evil.isEvil()).thenReturn(true);
        when(evil.getEvilRange()).thenReturn(120);
        assertEquals(new NpcTypeProperties.ModelRanges(120, 120, true), NpcTypeProperties.ModelRanges.of(evil, 64, 96, true));

        IDriveableType tank = mock(IDriveableType.class);
        when(tank.getEvilRange()).thenReturn(120);
        assertEquals(new NpcTypeProperties.ModelRanges(64, 96, false), NpcTypeProperties.ModelRanges.of(tank, 64, 96, false));
        assertEquals(new NpcTypeProperties.ModelRanges(64, 96, false), NpcTypeProperties.ModelRanges.of(mock(IContentType.class), 64, 96, false));
        assertEquals(new NpcTypeProperties.ModelRanges(64, 96, false), NpcTypeProperties.ModelRanges.of(null, 64, 96, false));
    }
}
