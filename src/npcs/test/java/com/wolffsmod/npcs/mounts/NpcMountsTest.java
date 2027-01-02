package com.wolffsmod.npcs.mounts;

import com.flansmodultimate.api.teams.ClassHorse;
import com.flansmodultimate.api.teams.FlansTeams;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.wolffsmod.npcs.sim.NpcTargetRules;
import noppes.npcs.entity.EntityNPCInterface;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.animal.horse.Markings;
import net.minecraft.world.entity.animal.horse.Variant;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NpcMountsTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void aHorseIsKeptAsItsClassDescribesIt()
    {
        ClassHorse horse = NpcHorseSettings.decode(NpcHorseSettings.encode(new ClassHorse(Variant.CHESTNUT, Markings.WHITE_DOTS, new ItemStack(Items.IRON_HORSE_ARMOR), 26D, 11D, 1.5D)));
        assertEquals(Variant.CHESTNUT, horse.colour());
        assertEquals(Markings.WHITE_DOTS, horse.markings());
        assertTrue(horse.armour().is(Items.IRON_HORSE_ARMOR));
        assertEquals(26D, horse.health());
        assertEquals(11D, horse.speed());
        assertEquals(1.5D, horse.jumpHeight());

        ClassHorse random = NpcHorseSettings.decode(NpcHorseSettings.encode(new ClassHorse(null, null, ItemStack.EMPTY, 24D, 10D, 2D)));
        assertNull(random.colour());
        assertNull(random.markings());
        assertTrue(random.armour().isEmpty());
    }

    @Test
    void aCopyOfAnNpcHasNotHadItsHorseYet()
    {
        CompoundTag data = new CompoundTag();
        EntityNPCInterface npc = npc(data);
        NpcHorseSettings.write(npc, new ClassHorse(null, null, ItemStack.EMPTY, 24D, 10D, 2D), true);
        assertFalse(NpcHorseSettings.given(npc));
        NpcHorseSettings.given(npc, true);
        assertTrue(NpcHorseSettings.given(npc));
        assertTrue(NpcHorseSettings.single(npc));
        assertFalse(NpcHorseSettings.given(npc(data)));

        NpcHorseSettings.write(npc, null, true);
        assertTrue(data.isEmpty());
    }

    @Test
    void aRiderOfAHorseIsNotSeated()
    {
        EntityNPCInterface npc = npc(new CompoundTag());
        assertFalse(NpcMounts.seated(npc));
        Horse horse = mock(Horse.class);
        when(npc.isPassenger()).thenReturn(true);
        when(npc.getVehicle()).thenReturn(horse);
        assertTrue(NpcMounts.seated(npc), "behind another rider");
        when(horse.getFirstPassenger()).thenReturn(npc);
        assertFalse(NpcMounts.seated(npc));
        assertTrue(NpcMounts.mounted(npc));
        assertTrue(NpcMounts.carriesNpc(horse));
        Player player = mock(Player.class);
        when(horse.getFirstPassenger()).thenReturn(player);
        assertFalse(NpcMounts.carriesNpc(horse));
    }

    /** A led horse accelerates by the square of its speed value, one under a player by the value. */
    @Test
    void aGallopIsAsFastAsUnderAPlayer()
    {
        for (double speed : new double[]{0.15D, 0.23D, 0.34D})
            assertEquals(speed, Math.pow(NpcRiding.gallop(speed) * speed, 2D), 1.0E-9D);
    }

    @Test
    void aClassHorseIsATargetOnlyWithItsRider()
    {
        LivingEntity attacker = mock(LivingEntity.class);
        LivingEntity rider = mock(LivingEntity.class);
        Horse horse = mock(Horse.class);
        try (MockedStatic<FlansTeams> teams = mockStatic(FlansTeams.class))
        {
            teams.when(() -> FlansTeams.isClassHorse(horse)).thenReturn(true);
            teams.when(() -> FlansTeams.getJudged(any())).thenAnswer(call -> call.getArgument(0));
            assertFalse(NpcTargetRules.mayTarget(attacker, horse));
            assertFalse(NpcTargetRules.mayPick(mock(EntityNPCInterface.class), horse));
            assertTrue(NpcTargetRules.mayTarget(attacker, rider));
            teams.when(() -> FlansTeams.getJudged(horse)).thenReturn(rider);
            assertTrue(NpcTargetRules.mayTarget(attacker, horse));
        }
    }

    private static EntityNPCInterface npc(CompoundTag data)
    {
        EntityNPCInterface npc = mock(EntityNPCInterface.class);
        when(npc.getPersistentData()).thenReturn(data);
        when(npc.getUUID()).thenReturn(UUID.randomUUID());
        return npc;
    }
}
