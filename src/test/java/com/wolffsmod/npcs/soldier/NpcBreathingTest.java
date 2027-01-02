package com.wolffsmod.npcs.soldier;

import com.flansmodultimate.api.species.FlansSpecies;
import com.flansmodultimate.api.teams.IPlayerClass;
import com.flansmodultimate.api.teams.ITeam;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.wolffsmod.npcs.model.FlanModelEntity;
import noppes.npcs.ModelData;
import noppes.npcs.entity.EntityCustomNpc;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NpcBreathingTest
{
    private static final String DROID = "droid/b1";

    private MockedStatic<FlansSpecies> species;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @BeforeEach
    void setUp()
    {
        species = mockStatic(FlansSpecies.class);
        species.when(() -> FlansSpecies.ofUniform(anyString())).thenReturn("");
        species.when(() -> FlansSpecies.needsAir(anyString())).thenAnswer(call -> !DROID.equals(call.getArgument(0)));
        species.when(() -> FlansSpecies.ofBody(any())).thenAnswer(call -> ((ItemStack) call.getArgument(0)).is(Items.IRON_HELMET) ? DROID : "");
    }

    @AfterEach
    void tearDown()
    {
        species.close();
    }

    @Test
    void theClassOfADroidIsKnownByItsArmour()
    {
        IPlayerClass droid = playerClass();
        when(droid.getArmour(EquipmentSlot.HEAD)).thenReturn(new ItemStack(Items.IRON_HELMET));
        assertFalse(NpcBreathing.classNeedsAir(new FlanSoldierSelection(null, droid)));
        assertTrue(NpcBreathing.classNeedsAir(new FlanSoldierSelection(null, playerClass())));
    }

    @Test
    void theArmourAClassGetsFromItsTeamCountsToo()
    {
        IPlayerClass soldier = playerClass();
        when(soldier.usesTeamArmour(any())).thenReturn(true);
        ITeam droids = mock(ITeam.class);
        when(droids.getArmour(any())).thenReturn(ItemStack.EMPTY);
        when(droids.getArmour(EquipmentSlot.HEAD)).thenReturn(new ItemStack(Items.IRON_HELMET));
        assertFalse(NpcBreathing.classNeedsAir(new FlanSoldierSelection(droids, soldier, 0)));
    }

    @Test
    void aClassOfOneSpeciesThatNeedsNoAirNeedsNoArmour()
    {
        IPlayerClass droid = playerClass();
        when(droid.getSpeciesChoices()).thenReturn(List.of(DROID));
        assertFalse(NpcBreathing.classNeedsAir(new FlanSoldierSelection(null, droid)));
    }

    @Test
    void anNpcIsWhatItShowsAndWears()
    {
        EntityCustomNpc npc = mock(EntityCustomNpc.class);
        npc.modelData = mock(ModelData.class);
        species.when(() -> FlansSpecies.get(npc)).thenReturn("human");
        assertTrue(NpcBreathing.bodyNeedsAir(npc));
        species.when(() -> FlansSpecies.get(npc)).thenReturn(DROID);
        assertFalse(NpcBreathing.bodyNeedsAir(npc));

        species.when(() -> FlansSpecies.get(npc)).thenReturn("human");
        LivingEntity golem = mock(LivingEntity.class);
        when(npc.modelData.getEntity(npc)).thenReturn(golem);
        assertFalse(NpcBreathing.bodyNeedsAir(npc));
        species.when(() -> FlansSpecies.needsAir(golem)).thenReturn(true);
        assertTrue(NpcBreathing.bodyNeedsAir(npc));
        FlanModelEntity machine = mock(FlanModelEntity.class);
        when(npc.modelData.getEntity(npc)).thenReturn(machine);
        assertFalse(NpcBreathing.bodyNeedsAir(npc));
    }

    private static IPlayerClass playerClass()
    {
        IPlayerClass playerClass = mock(IPlayerClass.class);
        when(playerClass.getArmour(any())).thenReturn(ItemStack.EMPTY);
        return playerClass;
    }
}
