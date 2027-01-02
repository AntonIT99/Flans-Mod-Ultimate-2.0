package com.flansmodultimate.client.particle;

import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class TintedEffectParticleTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @ParameterizedTest
    @EnumSource(TintedEffectParticle.Style.class)
    void keepsTheColourItWasGivenUntilItEnds(TintedEffectParticle.Style style) throws ReflectiveOperationException
    {
        ParticleBase particle = (ParticleBase) new TintedEffectParticle.Provider(mock(SpriteSet.class), style).createParticle(new SimpleParticleType(false), mock(ClientLevel.class), 0D, 64D, 0D, 0D, 0D, 0D);
        particle.setColor(0.25F, 0.5F, 0.75F);
        int lifetime = particle.getLifetime();
        for (int tick = 0; tick < lifetime; tick++)
        {
            particle.tick();
            assertTrue(particle.getQuadSize(1F) >= -1.0E-5F);
            assertEquals(0.25F, colour(particle, "rCol"));
            assertEquals(0.5F, colour(particle, "gCol"));
            assertEquals(0.75F, colour(particle, "bCol"));
        }
        particle.tick();
        assertFalse(particle.isAlive());
    }

    private static float colour(Particle particle, String channel) throws ReflectiveOperationException
    {
        Field field = Particle.class.getDeclaredField(channel);
        field.setAccessible(true);
        return field.getFloat(particle);
    }
}
