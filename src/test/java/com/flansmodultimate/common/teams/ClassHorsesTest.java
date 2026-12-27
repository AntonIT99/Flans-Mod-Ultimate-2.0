package com.flansmodultimate.common.teams;

import com.flansmodultimate.api.teams.ClassHorse;
import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.types.HorseDefinition;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.animal.horse.Markings;
import net.minecraft.world.entity.animal.horse.Variant;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ClassHorsesTest
{
    private static final String TAG = "flansmodultimate_class_horse";

    private TeamsManager manager;
    private Horse horse;
    private ServerPlayer owner;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @BeforeEach
    void setUp()
    {
        manager = mock(TeamsManager.class);
        owner = player();
        CompoundTag tag = new CompoundTag();
        tag.putUUID("owner", owner.getUUID());
        CompoundTag data = new CompoundTag();
        data.put(TAG, tag);
        horse = horse(data);
    }

    private static ServerPlayer player()
    {
        ServerPlayer player = mock(ServerPlayer.class);
        ServerLevel level = mock(ServerLevel.class);
        when(player.getUUID()).thenReturn(UUID.randomUUID());
        when(player.level()).thenReturn(level);
        return player;
    }

    private static Horse horse(CompoundTag data)
    {
        Horse horse = mock(Horse.class);
        when(horse.getPersistentData()).thenReturn(data);
        when(horse.getUUID()).thenReturn(UUID.randomUUID());
        when(horse.isAlive()).thenReturn(true);
        return horse;
    }

    private void tick(int ticks)
    {
        try (var managers = mockStatic(TeamsManager.class))
        {
            managers.when(TeamsManager::getInstance).thenReturn(manager);
            for (int i = 0; i < ticks; i++)
                ClassHorses.tick(horse);
        }
    }

    @Test
    void aRiddenClassHorseIsJudgedByItsRiderAndOthersByThemselves()
    {
        assertSame(horse, ClassHorses.judged(horse));
        when(horse.getFirstPassenger()).thenReturn(owner);
        assertSame(owner, ClassHorses.judged(horse));
        Horse wild = horse(new CompoundTag());
        when(wild.getFirstPassenger()).thenReturn(owner);
        assertSame(wild, ClassHorses.judged(wild));
        LivingEntity other = mock(LivingEntity.class);
        assertSame(other, ClassHorses.judged(other));
    }

    @Test
    void aHorseLeavesOnceItHasGoneWithoutARiderForLong()
    {
        tick(ClassHorses.RIDERLESS_TICKS - 1);
        verify(horse, never()).discard();
        // Any rider starts the wait anew.
        when(horse.getFirstPassenger()).thenReturn(mock(LivingEntity.class));
        tick(1);
        when(horse.getFirstPassenger()).thenReturn(null);
        tick(ClassHorses.RIDERLESS_TICKS - 1);
        verify(horse, never()).discard();
        tick(1);
        verify(horse).discard();
    }

    @Test
    void aHorseOfAFinishedRoundLeavesEvenWithItsRider()
    {
        when(horse.getFirstPassenger()).thenReturn(owner);
        when(manager.isStaleRoundDevice(horse)).thenReturn(true);
        tick(1);
        verify(horse).discard();
    }

    @Test
    void ordinaryHorsesAreLeftAlone()
    {
        horse = horse(new CompoundTag());
        tick(ClassHorses.RIDERLESS_TICKS + 1);
        verify(horse, never()).discard();
        verify(horse, never()).skipDropExperience();
    }

    @Test
    void ridingTheirHorseAgainRemindsThePlayerWhichOneIsTheirs()
    {
        when(horse.getFirstPassenger()).thenReturn(owner);
        tick(1);
        assertEquals(horse.getUUID(), PlayerData.getInstance(owner).getClassHorse());
    }

    @Test
    void theOldHorseGoesWithItsOwnerButNotFromUnderSomeoneElse()
    {
        when(owner.getVehicle()).thenReturn(horse);
        ClassHorses.remove(owner);
        verify(horse).discard();
        ServerPlayer thief = player();
        when(thief.getVehicle()).thenReturn(horse);
        ClassHorses.remove(thief);
        verify(horse, times(1)).discard();
    }

    @Test
    void theHorseIsTameSaddledArmouredAndAsStrongAsTheClassSays()
    {
        ServerLevel level = mock(ServerLevel.class, RETURNS_DEEP_STUBS);
        when(level.getProfilerSupplier()).thenReturn(() -> InactiveProfiler.INSTANCE);
        when(level.enabledFeatures()).thenReturn(FeatureFlags.REGISTRY.allFlags());
        when(level.registryAccess()).thenReturn(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        Horse created = ClassHorses.create(level, owner.getUUID(), new ClassHorse(Variant.GRAY, Markings.WHITE_DOTS, new ItemStack(Items.IRON_HORSE_ARMOR), 30D, 12D, 2D), RandomSource.create(1L));
        assertNotNull(created);
        assertTrue(ClassHorses.isClassHorse(created));
        assertTrue(created.isTamed());
        assertTrue(created.isSaddled());
        assertFalse(created.isBaby());
        assertEquals(Variant.GRAY, created.getVariant());
        assertEquals(Markings.WHITE_DOTS, created.getMarkings());
        assertEquals(30F, created.getHealth());
        assertEquals(HorseDefinition.speedAttribute(12D), created.getAttributeValue(Attributes.MOVEMENT_SPEED), 1.0E-6D);
        assertEquals(HorseDefinition.jumpAttribute(2D), created.getAttributeValue(Attributes.JUMP_STRENGTH), 1.0E-6D);
        // The base armour value applies on the horse's next tick; what it wears is there at once.
        assertTrue(created.saveWithoutId(new CompoundTag()).toString().contains("iron_horse_armor"));
    }
}
