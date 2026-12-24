package com.flansmodultimate.common.guns;

import com.flansmodultimate.common.types.GunType;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PlayerShooterPushTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @ParameterizedTest(name = "crouching {0}, flying {1}, gliding {2}: pushed {3}")
    @CsvSource({"false, false, false, true", "true, false, false, false", "false, true, false, false", "false, false, true, false"})
    void onlyAPlayerWhoNeitherBracesNorFliesIsPushed(boolean crouching, boolean flying, boolean gliding, boolean pushed)
    {
        Abilities abilities = new Abilities();
        abilities.flying = flying;
        Player player = mock(Player.class);
        when(player.isCrouching()).thenReturn(crouching);
        when(player.getAbilities()).thenReturn(abilities);
        when(player.isFallFlying()).thenReturn(gliding);
        when(player.getLookAngle()).thenReturn(new Vec3(1D, 0D, 0D));
        when(player.getDeltaMovement()).thenReturn(Vec3.ZERO);
        GunType type = mock(GunType.class);
        when(type.getShooterKnockback()).thenReturn(0.5F);

        ShootingHelper.pushShooter(player, type);

        if (pushed)
            verify(player).setDeltaMovement(new Vec3(-0.05D, 0D, 0D));
        else
            verify(player, never()).setDeltaMovement(any(Vec3.class));
    }
}
