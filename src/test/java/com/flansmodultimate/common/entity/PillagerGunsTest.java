package com.flansmodultimate.common.entity;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Pillager;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PillagerGunsTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void rollsOnlyForEligibleSpawns()
    {
        Pillager pillager = pillager();
        CompoundTag data = pillager.getPersistentData();
        for (MobSpawnType reason : List.of(MobSpawnType.SPAWN_EGG, MobSpawnType.SPAWNER, MobSpawnType.COMMAND, MobSpawnType.EVENT))
        {
            PillagerGuns.onSpawn(pillager, reason, 100);
            assertTrue(data.isEmpty(), reason.name());
        }

        PillagerGuns.onSpawn(pillager, MobSpawnType.PATROL, 0);
        assertTrue(data.isEmpty());

        for (MobSpawnType reason : List.of(MobSpawnType.NATURAL, MobSpawnType.CHUNK_GENERATION, MobSpawnType.STRUCTURE, MobSpawnType.PATROL))
        {
            when(pillager.getPersistentData()).thenReturn(new CompoundTag());
            PillagerGuns.onSpawn(pillager, reason, 100);
            assertFalse(pillager.getPersistentData().isEmpty(), reason.name());
        }
    }

    @Test
    void evaluatesRaidEquipmentAfterSpawnAndOnlyOnce()
    {
        Pillager pillager = pillager();
        when(pillager.getCurrentRaid()).thenReturn(mock(Raid.class));
        PillagerGuns.onSpawn(pillager, MobSpawnType.EVENT, 100);
        assertFalse(pillager.getPersistentData().isEmpty());

        ItemStack crossbow = new ItemStack(Items.CROSSBOW);
        when(pillager.getMainHandItem()).thenReturn(crossbow);
        try (var mod = mockStatic(FlansMod.class))
        {
            mod.when(() -> FlansMod.getItems(EnumType.GUN)).thenReturn(List.of());
            PillagerGuns.equipIfPending(pillager);
            PillagerGuns.equipIfPending(pillager);
            mod.verify(() -> FlansMod.getItems(EnumType.GUN), times(1));
        }
        assertTrue(pillager.getPersistentData().isEmpty());
        verify(pillager, never()).setItemSlot(any(), any());
    }

    @Test
    void preservesACustomSpawnWeapon()
    {
        Pillager pillager = pillager();
        when(pillager.getMainHandItem()).thenReturn(new ItemStack(Items.BOW));
        PillagerGuns.onSpawn(pillager, MobSpawnType.PATROL, 100);
        PillagerGuns.equipIfPending(pillager);
        assertTrue(pillager.getPersistentData().isEmpty());
        verify(pillager, never()).setItemSlot(any(), any());
    }

    private static Pillager pillager()
    {
        Pillager pillager = mock(Pillager.class);
        when(pillager.getPersistentData()).thenReturn(new CompoundTag());
        when(pillager.getRandom()).thenReturn(RandomSource.create(42L));
        return pillager;
    }
}
