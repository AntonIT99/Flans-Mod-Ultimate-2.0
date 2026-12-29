package com.wolffsmod.npcs.sim;

import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.wolffsmod.npcs.combat.NpcEquipment;
import com.wolffsmod.npcs.combat.NpcWeaponOptions.Feature;
import com.wolffsmod.npcs.combat.NpcWeaponSettings;
import com.wolffsmod.npcs.sim.NpcTuning.Value;
import com.wolffsmod.npcs.tactics.NpcInfantryAirDefense;
import com.wolffsmod.npcs.teams.TeamsBots;
import noppes.npcs.controllers.data.Faction;
import noppes.npcs.entity.EntityNPCInterface;
import noppes.npcs.entity.data.DataAI;
import noppes.npcs.entity.data.DataAdvanced;
import noppes.npcs.entity.data.DataStats;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.world.entity.LivingEntity;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NpcTargetRulesTest
{
    private static final int LIMIT = 32;
    private static final double HOME = 100D;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void onlyNpcsOfAFactionTheNpcAttacksAreWorthAskingTheSelectorAbout() throws ReflectiveOperationException
    {
        EntityNPCInterface npc = mock(EntityNPCInterface.class);
        EntityNPCInterface enemy = mock(EntityNPCInterface.class);
        EntityNPCInterface ally = mock(EntityNPCInterface.class);
        var advanced = EntityNPCInterface.class.getField("advanced");
        advanced.setAccessible(true);
        advanced.set(npc, mock(DataAdvanced.class));
        npc.advanced.attackOtherFactions = true;
        npc.faction = mock(Faction.class);
        when(npc.faction.isAggressiveToNpc(enemy)).thenReturn(true);
        assertTrue(NpcTargetRules.mayPick(npc, enemy));
        assertFalse(NpcTargetRules.mayPick(npc, ally));
        // Players, mobs and whatever a guard is told to attack are the selector's to judge.
        assertTrue(NpcTargetRules.mayPick(npc, mock(LivingEntity.class)));
        npc.advanced.attackOtherFactions = false;
        assertFalse(NpcTargetRules.mayPick(npc, enemy));
    }

    @Test
    void aTargetHeldMayGetALittleFartherThanANewOne()
    {
        assertTrue(NpcTargetRules.within(0D, LIMIT, LIMIT, false));
        assertFalse(NpcTargetRules.within(0D, LIMIT + 1D, LIMIT, false));
        assertTrue(NpcTargetRules.within(0D, LIMIT + 1D, LIMIT, true));
        assertFalse(NpcTargetRules.within(0D, LIMIT + NpcTargetRules.KEEP_MARGIN + 1D, LIMIT, true));
    }

    @Test
    void nobodyMayTargetAnNpcThatIsNeverTargeted()
    {
        EntityNPCInterface hidden = mock(EntityNPCInterface.class);
        EntityNPCInterface npc = npc(0);
        try (var equipment = mockStatic(NpcEquipment.class); var bots = mockStatic(TeamsBots.class))
        {
            assertTrue(NpcTargetRules.mayTarget(npc, hidden));
            equipment.when(() -> NpcEquipment.enabled(hidden, Feature.NEVER_TARGETED)).thenReturn(true);
            assertFalse(NpcTargetRules.mayTarget(npc, hidden));
            assertFalse(NpcTargetRules.mayTarget(mock(LivingEntity.class), hidden), "other creatures are held to it too");
        }
    }

    @Test
    void theChaseLimitCountsFromTheStartPositionAndZeroSetsNone()
    {
        LivingEntity enemy = at(HOME + LIMIT + 1D);
        try (var equipment = mockStatic(NpcEquipment.class); var bots = mockStatic(TeamsBots.class))
        {
            assertFalse(NpcTargetRules.mayTarget(npc(LIMIT), enemy));
            assertTrue(NpcTargetRules.mayTarget(npc(LIMIT), at(HOME - LIMIT)));
            assertTrue(NpcTargetRules.mayTarget(npc(0), enemy));
        }
    }

    @Test
    void aPatrolCountsFromThePointOfItsRouteItIsAt()
    {
        EntityNPCInterface npc = npc(LIMIT);
        when(npc.ais.getMovingType()).thenReturn(2);
        when(npc.ais.getCurrentMovingPath()).thenReturn(new int[]{(int) HOME + 100, 64, (int) HOME});
        try (var equipment = mockStatic(NpcEquipment.class); var bots = mockStatic(TeamsBots.class))
        {
            assertTrue(NpcTargetRules.mayTarget(npc, at(HOME + 100D)));
            assertFalse(NpcTargetRules.mayTarget(npc, at(HOME)));
        }
    }

    @Test
    void whoeverFollowsOrdersIsNotHeldToAPlace()
    {
        LivingEntity enemy = at(HOME + LIMIT * 4D);
        try (var equipment = mockStatic(NpcEquipment.class); var bots = mockStatic(TeamsBots.class))
        {
            EntityNPCInterface follower = npc(LIMIT);
            when(follower.isFollower()).thenReturn(true);
            assertTrue(NpcTargetRules.mayTarget(follower, enemy));
            EntityNPCInterface crew = npc(LIMIT);
            EntityNPCInterface vehicle = mock(EntityNPCInterface.class);
            when(crew.getVehicle()).thenReturn(vehicle);
            assertTrue(NpcTargetRules.mayTarget(crew, enemy));
            EntityNPCInterface bot = npc(LIMIT);
            bots.when(() -> TeamsBots.underOrders(bot)).thenReturn(true);
            assertTrue(NpcTargetRules.mayTarget(bot, enemy));
        }
    }

    @Test
    void anAircraftASoldierMayNotFireAtIsNoTargetButMayStillBeReported()
    {
        EntityNPCInterface npc = npc(0);
        LivingEntity aircraft = at(HOME);
        try (var equipment = mockStatic(NpcEquipment.class); var bots = mockStatic(TeamsBots.class); var air = mockStatic(NpcInfantryAirDefense.class))
        {
            assertFalse(NpcTargetRules.mayTarget(npc, aircraft));
            assertTrue(NpcTargetRules.mayReport(npc, aircraft));
            air.when(() -> NpcInfantryAirDefense.mayFight(npc, aircraft)).thenReturn(true);
            assertTrue(NpcTargetRules.mayTarget(npc, aircraft));
        }
    }

    private static EntityNPCInterface npc(int limit)
    {
        EntityNPCInterface npc = mock(EntityNPCInterface.class);
        npc.stats = mock(DataStats.class, withSettings().extraInterfaces(NpcWeaponSettings.class));
        try
        {
            var ai = EntityNPCInterface.class.getField("ais");
            ai.setAccessible(true);
            ai.set(npc, mock(DataAI.class));
        }
        catch (ReflectiveOperationException e)
        {
            throw new AssertionError(e);
        }
        NpcTuning tuning = new NpcTuning();
        tuning.set(Value.CHASE_LIMIT, limit);
        when(((NpcWeaponSettings) npc.stats).wolffsmodnpcsTuning()).thenReturn(tuning);
        when(npc.getStartXPos()).thenReturn((float) HOME);
        when(npc.getStartZPos()).thenReturn((float) HOME);
        return npc;
    }

    private static LivingEntity at(double x)
    {
        LivingEntity entity = mock(LivingEntity.class);
        when(entity.getX()).thenReturn(x);
        when(entity.getZ()).thenReturn(HOME);
        return entity;
    }
}
