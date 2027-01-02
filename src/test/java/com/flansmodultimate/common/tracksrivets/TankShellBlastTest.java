package com.flansmodultimate.common.tracksrivets;

import com.flansmodultimate.common.explosions.DriveableBlast;
import com.flansmodultimate.common.explosions.FlanExplosion;
import com.flansmodultimate.config.CommonConfigSnapshot;
import com.flansmodultimate.config.ModCommonConfig;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Mines and grenades of Tracks and Rivets against Flan's driveables. */
class TankShellBlastTest
{
    /** Has the getter of the other mod's charges. */
    public record Charge(double tnt)
    {}

    @Test
    void mineBurstsWithItsExplosiveAndOnlyOnce()
    {
        ServerLevel level = mock(ServerLevel.class);
        CommonConfigSnapshot config = mock(CommonConfigSnapshot.class);
        when(config.newDamageSystemExplosiveDamageReference()).thenReturn(100F);
        when(config.newDamageSystemBlastRadiusReference()).thenReturn(5F);
        try (MockedStatic<DriveableBlast> blasts = mockStatic(DriveableBlast.class); MockedStatic<ModCommonConfig> configs = mockStatic(ModCommonConfig.class))
        {
            configs.when(ModCommonConfig::get).thenReturn(config);
            TankShellBlast.announce(new Charge(5.5D));
            TankShellBlast.detonate(level, Vec3.ZERO, null, null, 9D);
            TankShellBlast.detonate(level, Vec3.ZERO, null, null, 4D);
            TankShellBlast.announce("no charge");
            TankShellBlast.detonate(level, Vec3.ZERO, null, null, 4D);
            ArgumentCaptor<FlanExplosion.Stats> stats = ArgumentCaptor.forClass(FlanExplosion.Stats.class);
            blasts.verify(() -> DriveableBlast.detonate(eq(level), any(), any(), any(), stats.capture()), times(3));
            float mine = stats.getAllValues().get(0).blastRadius();
            float shell = stats.getAllValues().get(1).blastRadius();
            assertTrue(mine > shell * 1.5F);
            assertEquals(shell, stats.getAllValues().get(2).blastRadius());
        }
    }
}
