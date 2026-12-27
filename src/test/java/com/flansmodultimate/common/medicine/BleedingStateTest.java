package com.flansmodultimate.common.medicine;

import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.ToolType;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class BleedingStateTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void aLightWoundStopsByItselfAndTheBloodComesBack()
    {
        BleedingState state = new BleedingState();
        state.wound(2F, UUID.randomUUID());
        assertEquals(BleedingState.Severity.LIGHT, state.getSeverity());
        run(state, 240);
        assertEquals(BleedingState.Severity.NONE, state.getSeverity());
        assertTrue(state.getBlood() < BleedingState.FULL_BLOOD);
        run(state, 1200);
        assertTrue(state.isHealthy());
        assertNull(state.getAttacker(), "a healed wound credits nobody");
    }

    @Test
    void woundsGrowHeavyThenInternalAndNeedTheRightTreatment()
    {
        BleedingState state = new BleedingState();
        state.wound(6F, null);
        assertEquals(BleedingState.Severity.HEAVY, state.getSeverity());
        assertTrue(state.treat(tool("bandAid true")));
        assertEquals(BleedingState.Severity.HEAVY, state.getSeverity(), "a plaster only closes the light wounds");
        assertFalse(state.treat(tool("bandAid true")));
        assertTrue(state.treat(tool("superBandAid true")));
        assertEquals(BleedingState.Severity.NONE, state.getSeverity());

        state.wound(31F, null);
        assertEquals(BleedingState.Severity.INTERNAL, state.getSeverity());
        state.treat(tool("superBandAid true"));
        assertEquals(BleedingState.Severity.INTERNAL, state.getSeverity());
        assertTrue(state.treat(tool("surgery true")));
        assertEquals(BleedingState.Severity.NONE, state.getSeverity());
        assertEquals(99F, state.getBlood());
    }

    @Test
    void anInternalBleedingKillsAndRemembersWhoCausedIt()
    {
        UUID attacker = UUID.randomUUID();
        BleedingState state = new BleedingState();
        state.wound(40F, attacker);
        int ticks = 0;
        while (!state.isBledOut() && ticks < 20 * 600)
        {
            state.tick();
            ticks++;
        }
        assertTrue(state.isBledOut());
        assertTrue(ticks > 20 * 30, "there is time to find a medic");
        assertEquals(attacker, state.getAttacker());
        state.reset();
        assertTrue(state.isHealthy());
    }

    @Test
    void drawnBloodCanBeGivenBackButNeverBelowTheRecoveryLimit()
    {
        BleedingState state = new BleedingState();
        assertFalse(state.treat(tool("transfusion true", "HealAmount 20")), "nobody needs more than all their blood");
        assertTrue(state.draw(20));
        assertEquals(80F, state.getBlood());
        assertEquals(BleedingState.Severity.LIGHT, state.getSeverity());
        assertTrue(state.draw(20));
        assertFalse(state.draw(30));
        assertTrue(state.treat(tool("transfusion true", "HealAmount 20")));
        assertEquals(80F, state.getBlood());
    }

    @Test
    void harmlessRoundsOpenNoWoundAndTheClientShowsWhatItWasTold()
    {
        BleedingState state = new BleedingState();
        state.wound(0F, null);
        state.wound(Float.NaN, null);
        assertTrue(state.isHealthy());
        state.show(55F, BleedingState.Severity.HEAVY);
        assertEquals(55F, state.getBlood());
        assertEquals(BleedingState.Severity.HEAVY, state.getSeverity());
        state.show(BleedingState.FULL_BLOOD, BleedingState.Severity.NONE);
        assertTrue(state.isHealthy());
    }

    @Test
    void theNeedleNamesTheItemItFills()
    {
        ToolType needle = tool("needle true", "summonItem bloodtransfusion");
        assertTrue(needle.isMedical() && needle.isNeedle());
        assertEquals("bloodtransfusion", needle.getSummonItem().getItemName());
        assertFalse(tool("Heal true").isMedical());
    }

    private static void run(BleedingState state, int ticks)
    {
        for (int i = 0; i < ticks; i++)
            state.tick();
    }

    private static ToolType tool(String... lines)
    {
        ToolType type = new ToolType();
        type.load(new TypeFile("medicalTool", EnumType.TOOL, new ContentPack("test", Path.of("build", "test-packs", "test")), List.of(lines)));
        return type;
    }
}
