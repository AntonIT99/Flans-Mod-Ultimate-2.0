package com.flansmodultimate.platform.entity;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EffectPlatformTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void instantEffectTakesHoldOnceInsteadOfLasting()
    {
        LivingEntity target = mock(LivingEntity.class);
        when(target.isAlive()).thenReturn(true);
        when(target.canBeAffected(any())).thenReturn(true);

        assertTrue(EffectPlatform.apply(target, new MobEffectInstance(MobEffects.HEAL, 250, 0), null, null));

        verify(target).heal(4F);
        verify(target, never()).addEffect(any());
        verify(target, never()).addEffect(any(), any());
    }

    @Test
    void instantEffectSkipsDeadOrImmuneTargets()
    {
        LivingEntity dead = mock(LivingEntity.class);
        when(dead.canBeAffected(any())).thenReturn(true);
        LivingEntity immune = mock(LivingEntity.class);
        when(immune.isAlive()).thenReturn(true);

        assertFalse(EffectPlatform.apply(dead, new MobEffectInstance(MobEffects.HEAL, 250, 0), null, null));
        assertFalse(EffectPlatform.apply(immune, new MobEffectInstance(MobEffects.HEAL, 250, 0), null, null));

        verify(dead, never()).heal(anyFloat());
        verify(immune, never()).heal(anyFloat());
    }

    @Test
    void lastingEffectIsAddedAsACopyCreditedToTheOwner()
    {
        LivingEntity target = mock(LivingEntity.class);
        Entity bullet = mock(Entity.class);
        Entity shooter = mock(Entity.class);
        MobEffectInstance definition = new MobEffectInstance(MobEffects.POISON, 100, 1);
        when(target.addEffect(any(), any())).thenReturn(true);

        assertTrue(EffectPlatform.apply(target, definition, bullet, shooter));

        ArgumentCaptor<MobEffectInstance> added = ArgumentCaptor.forClass(MobEffectInstance.class);
        verify(target).addEffect(added.capture(), same(shooter));
        assertNotSame(definition, added.getValue());
        assertEquals(MobEffects.POISON, added.getValue().getEffect());
        assertEquals(100, added.getValue().getDuration());
        assertEquals(1, added.getValue().getAmplifier());
    }
}
