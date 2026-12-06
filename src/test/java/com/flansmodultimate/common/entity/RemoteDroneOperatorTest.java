package com.flansmodultimate.common.entity;

import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Whoever flies a remote drone from afar fires its weapons and is credited with what they and the drone hit. */
class RemoteDroneOperatorTest
{
    private static final UUID PILOT = UUID.fromString("6f1c1b8e-4a4e-4d84-9d0b-8f5f2c7f0a11");

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    private static Plane plane(boolean remoteDrone, LivingEntity seated, Player remotePilot)
    {
        Plane plane = mock(Plane.class);
        Level level = mock(Level.class);
        when(plane.getOperator()).thenCallRealMethod();
        when(plane.getControllingEntity()).thenReturn(seated);
        when(plane.isRemoteDrone()).thenReturn(remoteDrone);
        when(plane.getRemotePilotId()).thenReturn(remotePilot == null ? null : PILOT);
        when(plane.level()).thenReturn(level);
        when(level.getPlayerByUUID(PILOT)).thenReturn(remotePilot);
        return plane;
    }

    @Test
    void theRemotePilotFiresADroneWithAnEmptySeat()
    {
        Player pilot = mock(Player.class);
        assertSame(pilot, plane(true, null, pilot).getOperator());
    }

    @Test
    void aSeatedDriverFiresTheWeaponsThemselves()
    {
        LivingEntity seated = mock(LivingEntity.class);
        assertSame(seated, plane(true, seated, mock(Player.class)).getOperator());
        assertSame(seated, plane(false, seated, null).getOperator());
    }

    @Test
    void nobodyFiresAnEmptyAircraftThatIsNotFlownFromAfar()
    {
        assertNull(plane(true, null, null).getOperator());
        assertNull(plane(false, null, mock(Player.class)).getOperator());
    }
}
