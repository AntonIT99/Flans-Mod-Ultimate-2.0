package com.flansmodultimate.common.types;

import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mockStatic;

class GunTypeShooterKnockbackTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @ParameterizedTest
    @ValueSource(floats = {0F, 0.5F, 1F, 3F})
    void globalModifierScalesShooterKnockback(float modifier)
    {
        GunType type = new GunType();
        type.knockback = 0.25F;

        try (var config = mockStatic(ModCommonConfig.class))
        {
            config.when(ModCommonConfig::gunShooterKnockbackModifier).thenReturn(modifier);
            assertEquals(0.25F * modifier, type.getShooterKnockback(), 1E-6F);
            assertEquals(0.25F, type.getKnockback(), 1E-6F);

            type.knockback = 1000F;
            assertEquals(GunType.MAX_SHOOTER_KNOCKBACK * modifier, type.getShooterKnockback(), 1E-6F);
        }
    }
}
