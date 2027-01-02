package com.wolffsmod.npcs.teams;

import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import noppes.npcs.controllers.data.Faction;
import noppes.npcs.entity.EntityNPCInterface;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.world.entity.LivingEntity;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PeacefulFactionTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void onlyNpcsOfAPeacefulFactionArePeaceful()
    {
        assertTrue(PeacefulFaction.of(npc(true)));
        assertFalse(PeacefulFaction.of(npc(false)));
        assertFalse(PeacefulFaction.of(mock(LivingEntity.class)));
        assertFalse(PeacefulFaction.of(mock(EntityNPCInterface.class)), "an NPC without a faction");
    }

    @Test
    void aPeacefulNpcNeitherTakesNorIsTakenAsATarget()
    {
        EntityNPCInterface civilian = npc(true);
        EntityNPCInterface soldier = npc(false);
        LivingEntity zombie = mock(LivingEntity.class);
        assertTrue(PeacefulFaction.keepsApart(soldier, civilian));
        assertTrue(PeacefulFaction.keepsApart(zombie, civilian));
        assertTrue(PeacefulFaction.keepsApart(civilian, soldier));
        assertFalse(PeacefulFaction.keepsApart(soldier, npc(false)));
        assertFalse(PeacefulFaction.keepsApart(zombie, soldier));
    }

    private static EntityNPCInterface npc(boolean peaceful)
    {
        EntityNPCInterface npc = mock(EntityNPCInterface.class);
        npc.faction = mock(Faction.class, withSettings().extraInterfaces(PeacefulFaction.class));
        when(((PeacefulFaction) npc.faction).wolffsmodnpcsPeaceful()).thenReturn(peaceful);
        return npc;
    }
}
