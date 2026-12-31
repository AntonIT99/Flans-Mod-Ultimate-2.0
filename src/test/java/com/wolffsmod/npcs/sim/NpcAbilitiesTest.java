package com.wolffsmod.npcs.sim;

import com.flansmodultimate.api.equipment.AbilityProperties;
import com.flansmodultimate.api.equipment.AbilityProperties.Kind;
import com.flansmodultimate.api.teams.ClassAbility;
import com.flansmodultimate.common.abilities.AbilityBehaviour;
import com.wolffsmod.npcs.sim.NpcAbilities.Situation;
import noppes.npcs.entity.EntityNPCInterface;
import org.junit.jupiter.api.Test;

import net.minecraft.world.entity.LivingEntity;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

/** When an NPC uses which ability, and how it keeps those of its class. */
class NpcAbilitiesTest
{
    @Test
    void nobodyActsWithoutAnEnemyInSight()
    {
        Situation alone = new Situation(-1D, false, 0, false, true, 1F, true);
        Situation hidden = new Situation(12D, false, 0, true, true, 1F, true);
        for (Kind kind : Kind.values())
        {
            assertEquals(0F, urge(kind, alone), kind::name);
            assertEquals(0F, urge(kind, hidden), kind::name);
        }
    }

    @Test
    void distanceDecidesWhatServes()
    {
        Situation close = new Situation(3D, true, 1, false, true, 1F, false);
        Situation far = new Situation(12D, true, 0, true, true, 1F, false);
        assertTrue(urge(Kind.PUSH, close) > 0F);
        assertEquals(0F, urge(Kind.LIGHTNING, close));
        assertEquals(0F, urge(Kind.LEAP, close));
        assertEquals(0F, urge(Kind.PUSH, far));
        assertTrue(urge(Kind.LIGHTNING, far) > 0F);
        assertTrue(urge(Kind.LEAP, far) > 0F);
        assertTrue(urge(Kind.PULL, far) > urge(Kind.PULL, new Situation(12D, true, 0, false, true, 1F, false)));
    }

    @Test
    void aCrowdIsPushedBackAndAShooterStaysWhereItIs()
    {
        assertTrue(urge(Kind.PUSH, new Situation(3D, true, 4, false, true, 1F, false)) > urge(Kind.PUSH, new Situation(3D, true, 1, false, true, 1F, false)));
        Situation shooter = new Situation(12D, true, 0, true, false, 1F, false);
        assertEquals(0F, urge(Kind.LEAP, shooter));
        assertEquals(0F, urge(Kind.PULL, shooter));
    }

    @Test
    void theWoundedHealOnlyOutOfDanger()
    {
        assertEquals(1F, urge(Kind.HEAL, new Situation(-1D, false, 0, false, true, 0.3F, true)));
        assertEquals(1F, urge(Kind.HEAL, new Situation(20D, false, 0, false, true, 0.3F, true)));
        assertEquals(0F, urge(Kind.HEAL, new Situation(-1D, false, 0, false, true, 0.3F, false)));
        assertEquals(0F, urge(Kind.HEAL, new Situation(6D, true, 0, false, true, 0.3F, true)));
        assertEquals(0F, urge(Kind.HEAL, new Situation(-1D, false, 0, false, true, 0.9F, true)));
    }

    @Test
    void aBarrierIsForFireAndTheLightForThoseWhoFearIt()
    {
        Situation underFire = new Situation(15D, true, 0, true, true, 0.5F, false);
        assertTrue(urge(Kind.BARRIER, underFire) > urge(Kind.BARRIER, new Situation(15D, true, 0, true, true, 1F, true)));
        assertEquals(0F, urge(Kind.BARRIER, new Situation(15D, true, 0, false, true, 0.5F, false)));
        assertEquals(0F, urge(Kind.LIGHT, underFire));
        assertTrue(urge(Kind.LIGHT, new Situation(15D, true, 0, true, true, 1F, false, true, false, false)) > 0F);
        assertTrue(urge(Kind.CHOKE, underFire) > 0F);
        assertEquals(0F, urge(Kind.CHOKE, new Situation(3D, true, 6, false, true, 1F, false)));
    }

    @Test
    void aBladeIsThrownAtWhoIsOutOfItsReach()
    {
        assertTrue(urge(Kind.SABER_THROW, new Situation(9D, true, 0, true, true, 1F, false)) > 0F);
        assertEquals(0F, urge(Kind.SABER_THROW, new Situation(2D, true, 1, false, true, 1F, false)));
        assertEquals(0F, urge(Kind.SABER_THROW, new Situation(30D, true, 0, true, true, 1F, false)));
    }

    @Test
    void stasisIsForGroupsAndDrainForTheWounded()
    {
        assertTrue(urge(Kind.STASIS, new Situation(4D, true, 3, false, true, 1F, false)) > urge(Kind.STASIS, new Situation(4D, true, 1, false, true, 1F, false)));
        assertTrue(urge(Kind.DRAIN, new Situation(6D, true, 1, false, true, 0.4F, false)) > urge(Kind.DRAIN, new Situation(6D, true, 1, false, true, 1F, false)));
        assertEquals(0F, urge(Kind.DRAIN, new Situation(6D, false, 0, false, true, 0.4F, false)));
    }

    @Test
    void whatStrengthensIsForTheFightAndSpeedForTheWayThere()
    {
        Situation far = new Situation(12D, true, 0, true, true, 1F, false);
        Situation close = new Situation(3D, true, 1, false, true, 1F, false);
        Situation many = new Situation(3D, true, 4, false, true, 1F, false);
        assertTrue(urge(Kind.SPEED, far) > 0F);
        assertEquals(0F, urge(Kind.SPEED, close));
        // Whoever shoots rather runs from an enemy that is close.
        assertTrue(urge(Kind.SPEED, new Situation(3D, true, 1, false, false, 1F, false)) > 0F);
        assertEquals(0F, urge(Kind.RAGE, far));
        assertTrue(urge(Kind.RAGE, many) > urge(Kind.RAGE, close));
        assertTrue(urge(Kind.QUAKE, many) > urge(Kind.QUAKE, close));
        assertEquals(0F, urge(Kind.QUAKE, far));
        assertTrue(urge(Kind.SCREAM, many) > urge(Kind.SCREAM, close));
        assertTrue(urge(Kind.MIND_TRICK, many) > urge(Kind.MIND_TRICK, close));
        assertTrue(urge(Kind.MEDITATION, far) > 0F);
    }

    @Test
    void everyBehaviourHasAKindForAddons()
    {
        for (AbilityBehaviour behaviour : AbilityBehaviour.values())
            assertDoesNotThrow(() -> Kind.valueOf(behaviour.name()));
    }

    @Test
    void theAbilitiesOfAClassAreKept()
    {
        List<ClassAbility> abilities = List.of(new ClassAbility("forcepull", 2), new ClassAbility("forcepush", 4));
        assertEquals(abilities, NpcAbilitySettings.decode(NpcAbilitySettings.encode(abilities)));
    }

    @Test
    void imagesAreForACrowdAndACloakForTheWayToAShooter()
    {
        assertTrue(urge(Kind.PROJECTION, new Situation(8D, true, 3, false, true, 1F, false)) > urge(Kind.PROJECTION, new Situation(8D, true, 1, false, true, 1F, false)));
        assertTrue(urge(Kind.CLOAK, new Situation(12D, true, 0, true, true, 1F, false)) > 0F);
        assertEquals(0F, urge(Kind.CLOAK, new Situation(3D, true, 1, false, true, 1F, false)));
        assertTrue(urge(Kind.FEAR, new Situation(4D, true, 4, false, true, 0.4F, false)) > 0F);
    }

    @Test
    void gunnersHideLessOftenThanThoseWithABladeUnlessTheyAreHurt()
    {
        float gunner = urge(Kind.CLOAK, new Situation(12D, true, 0, true, false, 1F, false));
        assertTrue(gunner > 0F);
        assertTrue(gunner < urge(Kind.CLOAK, new Situation(12D, true, 0, true, true, 1F, false)));
        assertTrue(gunner < urge(Kind.CLOAK, new Situation(12D, true, 0, true, false, 0.5F, false)));
        assertEquals(0F, urge(Kind.CLOAK, new Situation(3D, true, 1, true, false, 0.5F, false)));
    }

    @Test
    void nobodyLurksWithoutACloak()
    {
        assertFalse(NpcAbilities.lurks(mock(EntityNPCInterface.class), mock(LivingEntity.class)));
    }

    @Test
    void aMarkIsLeftInGoodHealthAndReturnedToInBadHealth()
    {
        assertTrue(urge(Kind.PHASE_WALK, new Situation(12D, true, 0, true, true, 1F, true)) > 0F);
        assertEquals(0F, urge(Kind.PHASE_WALK, new Situation(12D, true, 0, true, true, 0.3F, false)));
        assertEquals(0F, urge(Kind.PHASE_WALK, new Situation(12D, true, 0, true, true, 1F, false, false, true, false)));
        assertTrue(urge(Kind.PHASE_WALK, new Situation(3D, true, 2, false, true, 0.3F, false, false, true, false)) > 0F);
    }

    @Test
    void alliesInNeedAreBroughtOnlyToWhereItIsSafer()
    {
        assertTrue(urge(Kind.RESCUE, new Situation(12D, true, 0, true, true, 1F, false, false, false, true)) > 0F);
        assertEquals(0F, urge(Kind.RESCUE, new Situation(3D, true, 4, false, true, 1F, false, false, false, true)));
        assertEquals(0F, urge(Kind.RESCUE, new Situation(12D, true, 0, true, true, 1F, false)));
    }

    @Test
    void rootsAreForACrowdAndTheSenseForWhoIsNotSeen()
    {
        assertTrue(urge(Kind.PLANT_SURGE, new Situation(4D, true, 3, false, true, 1F, false)) > urge(Kind.PLANT_SURGE, new Situation(4D, true, 1, false, true, 1F, false)));
        assertTrue(urge(Kind.FORCE_SENSE, new Situation(-1D, false, 0, false, true, 1F, false)) > 0F);
        assertEquals(0F, urge(Kind.FORCE_SENSE, new Situation(6D, true, 1, false, true, 1F, false)));
    }

    private static float urge(Kind kind, Situation situation)
    {
        return NpcAbilities.urge(new AbilityProperties(kind, 3, kind == Kind.HEAL || kind == Kind.LIGHTNING || kind == Kind.CHOKE || kind == Kind.BARRIER || kind == Kind.QUAKE || kind == Kind.CLOAK, 16D, 40F, 4, 10F, 40), situation);
    }
}
