package com.wolffsmod.npcs.sim;

import com.wolffsmod.npcs.sim.NpcTuning.Despawn;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NpcDespawningTest
{
    private static final int RESPAWN_YES = 0;
    private static final int RESPAWN_NO = 3;

    @Test
    void byDefaultOnlyNpcsSetToRespawnNaturallyDespawnAsCustomNpcsHasIt()
    {
        assertEquals(Despawn.RESPAWN_SETTING, new NpcTuning().despawn());
        assertTrue(NpcDespawning.despawns(Despawn.RESPAWN_SETTING, NpcDespawning.NATURALLY, false));
        assertFalse(NpcDespawning.despawns(Despawn.RESPAWN_SETTING, RESPAWN_YES, false));
        assertFalse(NpcDespawning.despawns(Despawn.RESPAWN_SETTING, RESPAWN_NO, false));
    }

    @Test
    void theSettingOverridesTheRespawnSettingEitherWay()
    {
        assertTrue(NpcDespawning.despawns(Despawn.YES, RESPAWN_YES, false));
        assertTrue(NpcDespawning.despawns(Despawn.YES, RESPAWN_NO, false));
        assertFalse(NpcDespawning.despawns(Despawn.NO, NpcDespawning.NATURALLY, false));
    }

    @Test
    void aHiredFollowerOrOwnedCompanionNeverDespawns()
    {
        for (Despawn choice : Despawn.values())
            assertFalse(NpcDespawning.despawns(choice, NpcDespawning.NATURALLY, true), choice.name());
    }
}
