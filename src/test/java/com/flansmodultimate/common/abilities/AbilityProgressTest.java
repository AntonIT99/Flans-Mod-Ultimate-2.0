package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.types.AbilityType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

/** Learning, slots, levels, points and saving of a player's abilities. */
class AbilityProgressTest
{
    private static final int SLOTS = 8;

    private final Map<String, AbilityType> known = new HashMap<>();
    private final AbilityProgress progress = new AbilityProgress();
    private MockedStatic<AbilityType> types;

    @BeforeEach
    void makeKnownTypesFindable()
    {
        types = Mockito.mockStatic(AbilityType.class);
        types.when(() -> AbilityType.get(any())).thenAnswer(call -> known.get(call.<String>getArgument(0)));
    }

    @AfterEach
    void releaseTypes()
    {
        types.close();
    }

    @Test
    void newAbilitiesFillTheFreeSlotsInOrder()
    {
        AbilityType push = type("push", AbilitySide.NEUTRAL);
        AbilityType heal = type("heal", AbilitySide.LIGHT);
        AbilityType pull = type("pull", AbilitySide.NEUTRAL);
        assertEquals(0, progress.learn(push, 2));
        assertEquals(1, progress.learn(heal, 2));
        assertEquals(-1, progress.learn(pull, 2));
        assertTrue(progress.knows(pull));
        assertEquals(1, progress.getLevel(pull));
        assertEquals(List.of(push, heal, pull), progress.getAbilities());
    }

    @Test
    void assigningSwapsTheTwoSlots()
    {
        AbilityType push = type("push", AbilitySide.NEUTRAL);
        AbilityType heal = type("heal", AbilitySide.LIGHT);
        progress.learn(push, SLOTS);
        progress.learn(heal, SLOTS);
        progress.assign(push, 1, SLOTS);
        assertSame(heal, progress.getSlot(0, SLOTS));
        assertSame(push, progress.getSlot(1, SLOTS));
        progress.assign(push, 5, SLOTS);
        assertNull(progress.getSlot(1, SLOTS));
        progress.assign(push, SLOTS, SLOTS);
        assertEquals(5, progress.slotOf(push));
    }

    @Test
    void theChosenLevelFollowsAnUpgradeOnlyFromTheTop()
    {
        AbilityType push = type("push", AbilitySide.NEUTRAL);
        progress.learn(push, SLOTS);
        progress.setLevel(push, 3);
        assertEquals(3, progress.getChosenLevel(push));
        progress.setChosenLevel(push, 2);
        progress.setLevel(push, 4);
        assertEquals(2, progress.getChosenLevel(push));
        progress.setLevel(push, 1);
        assertEquals(1, progress.getChosenLevel(push));
        progress.setLevel(push, 0);
        assertFalse(progress.knows(push));
        assertEquals(-1, progress.slotOf(push));
    }

    @Test
    void neutralUpgradesTakeFromBothPilesAndOthersFromTheirOwn()
    {
        AbilityType push = type("push", AbilitySide.NEUTRAL);
        AbilityType heal = type("heal", AbilitySide.LIGHT);
        progress.learn(push, SLOTS);
        progress.learn(heal, SLOTS);
        progress.addPoints(AbilitySide.LIGHT, 40D);
        progress.addPoints(AbilitySide.DARK, 30D);
        assertFalse(progress.canUpgrade(heal));
        assertTrue(progress.canUpgrade(push));
        progress.upgrade(push);
        assertEquals(2, progress.getLevel(push));
        assertEquals(0D, progress.getLightPoints());
        assertEquals(20D, progress.getDarkPoints());
        progress.upgrade(push);
        assertEquals(2, progress.getLevel(push));
    }

    @Test
    void abilitiesOfAMissingPackAreKeptButNotShown()
    {
        AbilityType push = type("push", AbilitySide.NEUTRAL);
        AbilityType dark = type("dark", AbilitySide.DARK);
        progress.learn(push, SLOTS);
        progress.learn(dark, SLOTS);
        progress.setLevel(dark, 4);
        progress.setChosenLevel(dark, 2);
        known.remove("dark");

        AbilityProgress loaded = AbilityProgress.load(progress.save());
        assertEquals(List.of(push), loaded.getAbilities());
        assertNull(loaded.getSlot(1, SLOTS));
        assertEquals(0, loaded.getAlignment().darkLevels());

        known.put("dark", dark);
        AbilityProgress again = AbilityProgress.load(loaded.save());
        assertSame(dark, again.getSlot(1, SLOTS));
        assertEquals(4, again.getLevel(dark));
        assertEquals(2, again.getChosenLevel(dark));
    }

    @Test
    void aDeathThatCostsLevelsLeavesTheAbilitiesAndSlots()
    {
        AbilityType push = type("push", AbilitySide.NEUTRAL);
        progress.learn(push, SLOTS);
        progress.setLevel(push, 5);
        progress.addPoints(AbilitySide.DARK, 12D);
        progress.loseLevels();
        assertEquals(1, progress.getLevel(push));
        assertSame(push, progress.getSlot(0, SLOTS));
        assertEquals(0D, progress.getDarkPoints());
    }

    @Test
    void oneSideMakesTheOtherDearer()
    {
        assertEquals(1F, AbilityAlignment.NONE.costFactor(AbilitySide.LIGHT));
        AbilityAlignment mixed = new AbilityAlignment(3, 1);
        assertEquals(1.25F, mixed.costFactor(AbilitySide.LIGHT));
        assertEquals(1.75F, mixed.costFactor(AbilitySide.DARK));
        assertEquals(1F, mixed.costFactor(AbilitySide.NEUTRAL));
        assertEquals(1.5F, mixed.with(AbilitySide.DARK, 2).costFactor(AbilitySide.LIGHT));
    }

    @Test
    void anAbilityGrantedForARoundRisesByWhatItEarns()
    {
        AbilityType push = type("push", AbilitySide.NEUTRAL);
        when(push.getRoundUpgradeCost(anyInt())).thenReturn(10);
        progress.learn(push, SLOTS);
        assertFalse(progress.earnLevels(push, 6D));
        assertEquals(6D, progress.getEarned(push));
        assertTrue(progress.earnLevels(push, 6D));
        assertEquals(2, progress.getLevel(push));
        assertEquals(2D, progress.getEarned(push));
        assertTrue(progress.earnLevels(push, 500D));
        assertEquals(AbilityProgress.MAX_LEVEL, progress.getLevel(push));
        assertEquals(0D, progress.getEarned(push));
        assertFalse(progress.earnLevels(push, 500D));
    }

    @Test
    void theSlotsOfTheLastLifeAreKept()
    {
        AbilityType push = type("push", AbilitySide.NEUTRAL);
        AbilityType heal = type("heal", AbilitySide.LIGHT);
        AbilityType pull = type("pull", AbilitySide.NEUTRAL);
        progress.learn(push, SLOTS);
        progress.learn(heal, SLOTS);
        progress.clearSlot(1);
        progress.assign(push, 3, SLOTS);
        AbilityProgress next = new AbilityProgress();
        next.learn(push, SLOTS);
        next.learn(heal, SLOTS);
        next.learn(pull, SLOTS);
        next.arrangeLike(progress);
        assertSame(push, next.getSlot(3, SLOTS));
        // What was taken out of its slot stays out, and what is new takes a free one.
        assertSame(pull, next.getSlot(0, SLOTS));
        assertNull(next.getSlot(1, SLOTS));
    }

    private AbilityType type(String name, AbilitySide side)
    {
        AbilityType type = mock(AbilityType.class);
        when(type.getShortName()).thenReturn(name);
        when(type.getSide()).thenReturn(side);
        when(type.getMaxLevel()).thenReturn(AbilityProgress.MAX_LEVEL);
        when(type.getUpgradeCost(anyInt())).thenReturn(50);
        known.put(name, type);
        return type;
    }
}
