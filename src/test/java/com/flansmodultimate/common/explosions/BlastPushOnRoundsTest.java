package com.flansmodultimate.common.explosions;

import com.flansmodultimate.common.entity.Bullet;
import com.flansmodultimate.common.entity.Grenade;
import com.flansmodultimate.common.types.DamageStats;
import com.flansmodultimate.platform.PlatformEvents;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.world.damagesource.DamageSources;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import static org.mockito.Mockito.*;

class BlastPushOnRoundsTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void roundsOfASalvoKeepTheirCourseWhenTheFirstOneGoesOff()
    {
        Bullet bolt = pushed(Bullet.class);

        verify(bolt, never()).setDeltaMovement(any());
    }

    @Test
    void grenadesAreStillThrownByABlast()
    {
        Grenade grenade = pushed(Grenade.class);

        verify(grenade).setDeltaMovement(argThat(motion -> motion.z > 0D));
    }

    /** An entity two blocks away from the blast of 5 kg TNT, the charge of a turbolaser bolt. */
    private static <T extends Entity> T pushed(Class<T> kind)
    {
        Level level = mock(Level.class);
        when(level.damageSources()).thenReturn(mock(DamageSources.class));
        T entity = mock(kind);
        when(entity.getEyePosition()).thenReturn(new Vec3(0D, 0D, 2D));
        when(entity.getDeltaMovement()).thenReturn(Vec3.ZERO);
        try (var events = mockStatic(PlatformEvents.class))
        {
            // Construct without running world effects, then exercise the push alone.
            events.when(() -> PlatformEvents.onExplosionStart(eq(level), any())).thenReturn(true);
            new FlanExplosion(level, null, null, 0D, 0D, 0D, new FlanExplosion.Stats(4F, 1F, 6F, new DamageStats(), 0F, 0F, new DamageStats(), 5F), false, true, false, 0, 0, false)
                .applyKnockback(entity, 1D, 0.5D);
        }
        return entity;
    }
}
