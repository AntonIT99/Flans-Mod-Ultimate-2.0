package com.wolffsmod.npcs.sim;

import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.wolffsmod.npcs.NpcsCommonConfig;
import com.wolffsmod.npcs.tactics.NpcSafetyGoal;
import com.wolffsmod.npcs.tactics.NpcTacticState;
import noppes.npcs.entity.EntityNPCInterface;
import noppes.npcs.entity.data.DataMelee;
import noppes.npcs.entity.data.DataStats;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NpcTickLodTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void aSoldierFarFromEveryPlayerDecidesEachTickOnlyWithItsEnemyInStrikingDistance()
    {
        EntityNPCInterface npc = mock(EntityNPCInterface.class, withSettings().extraInterfaces(NpcTacticState.Holder.class));
        LivingEntity target = mock(LivingEntity.class);
        Level level = mock(Level.class);
        when(npc.level()).thenReturn(level);
        when(level.players()).thenReturn(List.of());
        when(((NpcTacticState.Holder) npc).wolffsmodnpcsTacticState()).thenReturn(new NpcTacticState());
        npc.stats = mock(DataStats.class);
        npc.stats.melee = mock(DataMelee.class);
        try (var config = mockStatic(NpcsCommonConfig.class);
            var kinds = mockStatic(TacticKind.class);
            var safety = mockStatic(NpcSafetyGoal.class))
        {
            config.when(NpcsCommonConfig::aiTickLod).thenReturn(true);
            config.when(NpcsCommonConfig::aiTickLodNearDistance).thenReturn(64);
            config.when(NpcsCommonConfig::aiTickLodFarDistance).thenReturn(128);
            config.when(NpcsCommonConfig::aiTickLodFarPeriod).thenReturn(4);
            kinds.when(() -> TacticKind.of(npc)).thenReturn(TacticKind.STANDARD);
            assertEquals(2, decisions(npc), "nobody to fight");
            when(npc.getTarget()).thenReturn(target);
            assertEquals(2, decisions(npc), "the enemy is out of reach");
            when(npc.isInRange(target, 6D)).thenReturn(true);
            assertEquals(8, decisions(npc), "blows keep their rate");
        }
    }

    private static int decisions(EntityNPCInterface npc)
    {
        int decisions = 0;
        for (int tick = 0; tick < 8; tick++)
        {
            npc.tickCount = tick;
            if (NpcTickLod.decides(npc))
                decisions++;
        }
        return decisions;
    }
}
