package com.flansmodultimate.common.types;

import com.flansmodultimate.common.abilities.AbilityBehaviour;
import com.flansmodultimate.common.abilities.AbilityKind;
import com.flansmodultimate.common.abilities.AbilitySide;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.content.IContentProvider;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The keys of an ability definition and how its lists become one number per level. */
class AbilityTypeTest
{
    private static final IContentProvider PACK = new ContentPack("test", Path.of("build", "test-packs", "abilities"));

    @Test
    void everyLevelReadsItsOwnNumberAndTheLastOneCountsOn()
    {
        AbilityType type = ability("Behaviour Push", "Side Light", "Energy 8 11 14 17 20", "Range 8 10", "Angle 12 20 40 45 180", "Targets 1 4", "Cooldown 2.5");
        assertEquals(AbilityBehaviour.PUSH, type.getBehaviour());
        assertEquals(AbilitySide.LIGHT, type.getSide());
        assertEquals(8F, type.getEnergy(1));
        assertEquals(20F, type.getEnergy(5));
        assertEquals(10F, type.getRange(2));
        assertEquals(10F, type.getRange(5));
        assertEquals(180F, type.getAngle(5));
        assertEquals(4, type.getTargets(3));
        assertEquals(50, type.getCooldownTicks(4));
    }

    @Test
    void anEmptyDefinitionIsAUsableNeutralAbility()
    {
        AbilityType type = ability();
        assertEquals(AbilitySide.NEUTRAL, type.getSide());
        assertEquals(5, type.getMaxLevel());
        assertEquals(50, type.getUpgradeCost(1));
        assertEquals(1000, type.getUpgradeCost(4));
        assertFalse(type.turnsGrenades(5));
        assertNull(type.getUseSound(1));
    }

    @Test
    void aDeviceHasNeitherSideNorLevels()
    {
        AbilityType type = ability("Kind Device", "Behaviour Shield_Switch", "Side Dark", "SideName Sith", "MaxLevel 5");
        assertEquals(AbilityKind.DEVICE, type.getKind());
        assertEquals(AbilityBehaviour.SHIELD_SWITCH, type.getBehaviour());
        assertEquals(AbilitySide.NEUTRAL, type.getSide());
        assertEquals("", type.getSideName());
        assertEquals(1, type.getMaxLevel());
        assertEquals(AbilityKind.POWER, ability("Side Dark").getKind());
    }

    @Test
    void numbersOutsideTheLimitsAreBroughtBackIntoThem()
    {
        AbilityType type = ability("MaxLevel 9", "Range 9999", "Angle -5 400", "Energy -3");
        assertEquals(5, type.getMaxLevel());
        assertEquals(256F, type.getRange(1));
        assertEquals(1F, type.getAngle(1));
        assertEquals(180F, type.getAngle(2));
        assertEquals(0F, type.getEnergy(1));
    }

    @Test
    void chokeLightAndBarrierHaveTheirOwnNumbers()
    {
        AbilityType type = ability("Behaviour Barrier", "EnergyPerSecond 6 9", "Radius 2 5", "Hits 4 36", "ThrowFromLevel 2", "HoldTime 3 5", "Duration 4", "LiftHeight 1.5", "EnergyLoss 30");
        assertTrue(type.getBehaviour().isHeld());
        assertEquals(9F, type.getEnergy(2));
        assertEquals(5F, type.getRadius(2));
        assertEquals(36F, type.getHits(3));
        assertFalse(type.throwsAtEnd(1));
        assertTrue(type.throwsAtEnd(2));
        assertEquals(60, type.getHoldTicks(1));
        assertEquals(80, type.getDurationTicks(5));
        assertEquals(1.5F, type.getLiftHeight(1));
        assertEquals(30F, type.getEnergyLoss(1));
        assertFalse(ability().throwsAtEnd(5));
        assertEquals(0, ability().getHoldTicks(1));
    }

    @Test
    void stasisAndDrainHaveTheirOwnNumbers()
    {
        AbilityType stasis = ability("Behaviour Stasis", "Energy 20", "Duration 3 4", "FreezeFromLevel 2");
        assertFalse(stasis.getBehaviour().isHeld());
        assertFalse(stasis.freezes(1));
        assertTrue(stasis.freezes(2));
        assertFalse(ability().freezes(5));
        AbilityType drain = ability("Behaviour Drain", "EnergyPerSecond 8", "LifeShare 0.4 0.6");
        assertTrue(drain.getBehaviour().isHeld());
        assertEquals(0.6F, drain.getLifeShare(5));
        assertFalse(ability("Behaviour Saber_Throw").getBehaviour().isHeld());
    }

    @Test
    void whatStrengthensHasItsOwnNumbers()
    {
        AbilityType rage = ability("Behaviour Rage", "Duration 6 8", "SpeedBonus 0.1 0.2", "DamageBonus 0.2 0.5", "Resistance 0 5", "Weakness 0.3", "WeakTime 4 6", "UnstoppableFromLevel 2");
        assertFalse(rage.getBehaviour().isHeld());
        assertEquals(0.2F, rage.getSpeedBonus(5));
        assertEquals(0.5F, rage.getDamageBonus(2));
        assertEquals(0F, rage.getResistance(1));
        // Nobody is ever quite invulnerable.
        assertEquals(0.9F, rage.getResistance(2));
        assertEquals(120, rage.getWeakTicks(2));
        assertFalse(rage.isUnstoppable(1));
        assertTrue(rage.isUnstoppable(2));
        assertEquals(0, ability().getWeakTicks(1));
        assertTrue(ability("Behaviour Meditation", "WeakensFromLevel 3").weakens(3));
        assertFalse(ability("Behaviour Meditation").weakens(5));
        assertTrue(ability("Behaviour Scream", "BreaksHeldFromLevel 4").breaksHeld(4));
        assertTrue(ability("Behaviour Mind_Trick", "TurnsMindsFromLevel 4").turnsMinds(5));
        assertFalse(ability("Behaviour Mind_Trick", "TurnsMindsFromLevel 4").turnsMinds(3));
        assertTrue(ability("Behaviour Quake").getBehaviour().isHeld());
    }

    @Test
    void turningProjectilesIncludesGrenades()
    {
        AbilityType type = ability("TurnsGrenadesFromLevel 3", "TurnsProjectilesFromLevel 4");
        assertFalse(type.turnsGrenades(2));
        assertTrue(type.turnsGrenades(3));
        assertFalse(type.turnsProjectiles(3));
        assertTrue(type.turnsProjectiles(4));
        assertTrue(ability("TurnsProjectilesFromLevel 2").turnsGrenades(2));
    }

    @Test
    void onlyALeapStrikesWhereItLands()
    {
        AbilityType leap = ability("Behaviour Leap", "LandingFromLevel 4", "RoundUpgradeCosts 5 9", "Strength 1 2");
        assertFalse(leap.hasLanding(3));
        assertTrue(leap.hasLanding(4));
        assertTrue(leap.getLeapReach(2) > leap.getLeapReach(1));
        assertEquals(5, leap.getRoundUpgradeCost(1));
        assertEquals(9, leap.getRoundUpgradeCost(4));
        assertFalse(ability("Behaviour Leap").hasLanding(5));
        assertFalse(ability("Behaviour Push", "LandingFromLevel 1").hasLanding(5));
    }

    @Test
    void anAbilityThatEndsInAStormRunsLikeTheLevelBeforeUntilThen()
    {
        AbilityType type = ability("Behaviour Lightning", "EnergyPerSecond 6 8 11 15 16", "Damage 3 4 5 6 10", "StormFromLevel 5", "StormEnergy 20", "StormCooldown 60", "DisableTime 5", "Colour 1 2 3");
        assertTrue(type.getBehaviour().isHeld());
        assertEquals(16F, type.getEnergy(5));
        assertFalse(type.hasStorm(4));
        assertTrue(type.hasStorm(5));
        assertEquals(4, type.getStreamLevel(5));
        assertEquals(3, type.getStreamLevel(3));
        assertEquals(1200, type.getStormCooldownTicks());
        assertEquals(100, type.getDisableTicks());
        // The glow has the main colour unless it is given one of its own.
        assertEquals(0x010203, type.getGlowColour());
        assertEquals(0xFF0080, ability("GlowColour 255 0 128").getGlowColour());
        assertFalse(ability("Behaviour Heal").hasStorm(5));
    }

    @Test
    void aGraspTakesVehiclesOnlyWhereItIsGivenAWeight()
    {
        AbilityType type = ability("Behaviour Telekinesis", "VehicleMass 0 0 0 8 120", "ThrowFromLevel 2");
        assertTrue(type.getBehaviour().isHeld());
        assertEquals(0F, type.getVehicleMassKg(3));
        assertEquals(8000F, type.getVehicleMassKg(4));
        assertEquals(120000F, type.getVehicleMassKg(5));
        assertFalse(type.throwsAtEnd(1));
        assertTrue(type.throwsAtEnd(2));
        assertEquals(0F, ability("Behaviour Telekinesis").getVehicleMassKg(5));
    }

    @Test
    void anOpenHandCatchesLightningFromItsLevelOn()
    {
        AbilityType type = ability("Behaviour Tutaminis", "Hits 4 7 12 20 40", "EnergyPerHit 1 1 2 2 3", "LightningFromLevel 3");
        assertTrue(type.getBehaviour().isHeld());
        assertFalse(type.catchesLightning(2));
        assertTrue(type.catchesLightning(3));
        assertEquals(3F, type.getEnergyPerHit(5));
        assertFalse(ability("Behaviour Tutaminis").catchesLightning(5));
        assertFalse(ability("Behaviour Destruction").getBehaviour().isHeld());
    }

    @Test
    void imagesWalkAndFightFromTheirLevelsOn()
    {
        AbilityType type = ability("Behaviour Projection", "Targets 1 2 3 4 5", "MovesFromLevel 2", "FightsFromLevel 4");
        assertFalse(type.getBehaviour().isHeld());
        assertFalse(type.worksInMotion(1));
        assertTrue(type.worksInMotion(2));
        assertFalse(type.imagesFight(3));
        assertTrue(type.imagesFight(4));
        assertFalse(ability("Behaviour Projection").worksInMotion(5));
        assertFalse(ability("Behaviour Projection").imagesFight(5));
        assertFalse(ability("Behaviour Fear").getBehaviour().isHeld());
    }

    @Test
    void lessOfACloakIsSeenTheHigherItsLevel()
    {
        AbilityType type = ability("Behaviour Cloak", "Shimmer 0.5 0.4 0.3 0.2 0.1", "MovesFromLevel 3");
        assertTrue(type.getBehaviour().isHeld());
        assertEquals(0.5F, type.getShimmer(1));
        assertEquals(0.1F, type.getShimmer(5));
        assertFalse(type.worksInMotion(2));
        assertTrue(type.worksInMotion(3));
    }

    @Test
    void aMarkStaysLongerWithTheLevelAndAnArrivalStrikesFromItsLevelOn()
    {
        AbilityType type = ability("Behaviour Phase_Walk", "MarkTime 20 30 45 60 90", "LandingFromLevel 5", "Radius 5");
        assertFalse(type.getBehaviour().isHeld());
        assertEquals(400, type.getMarkTicks(1));
        assertEquals(1800, type.getMarkTicks(5));
        assertFalse(type.hasLanding(4));
        assertTrue(type.hasLanding(5));
    }

    @Test
    void aRescueQuenchesAndFreesFromItsLevelsOn()
    {
        AbilityType type = ability("Behaviour Rescue", "QuenchesFromLevel 2", "FreesFromLevel 4");
        assertFalse(type.quenches(1));
        assertTrue(type.quenches(2));
        assertFalse(type.frees(3));
        assertTrue(type.frees(4));
        assertFalse(ability("Behaviour Rescue").quenches(5));
        assertFalse(ability("Behaviour Rescue").frees(5));
    }

    @Test
    void rootsHoldAndASenseShowsMoreFromTheirLevelsOn()
    {
        AbilityType roots = ability("Behaviour Plant_Surge", "RootsFromLevel 3");
        assertFalse(roots.roots(2));
        assertTrue(roots.roots(3));
        AbilityType sense = ability("Behaviour Force_Sense", "NightSightFromLevel 2", "SeesHiddenFromLevel 3", "WarnsFromLevel 4", "PulseTime 2 2 2 2 1");
        assertFalse(sense.givesNightSight(1));
        assertTrue(sense.givesNightSight(2));
        assertFalse(sense.seesHidden(2));
        assertTrue(sense.seesHidden(3));
        assertFalse(sense.warns(3));
        assertTrue(sense.warns(4));
        assertEquals(40, sense.getPulseTicks(1));
        assertEquals(20, sense.getPulseTicks(5));
    }

    private static AbilityType ability(String... lines)
    {
        List<String> all = new ArrayList<>(List.of("ShortName abilityTest", "Name Ability Test"));
        all.addAll(List.of(lines));
        AbilityType type = new AbilityType();
        type.load(new TypeFile("abilityTest.txt", EnumType.ABILITY, PACK, all));
        return type;
    }
}
