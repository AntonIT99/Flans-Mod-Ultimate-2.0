package com.flansmodultimate.common.types;

import com.flansmodultimate.common.abilities.AbilityBehaviour;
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

    private static AbilityType ability(String... lines)
    {
        List<String> all = new ArrayList<>(List.of("ShortName abilityTest", "Name Ability Test"));
        all.addAll(List.of(lines));
        AbilityType type = new AbilityType();
        type.load(new TypeFile("abilityTest.txt", EnumType.ABILITY, PACK, all));
        return type;
    }
}
