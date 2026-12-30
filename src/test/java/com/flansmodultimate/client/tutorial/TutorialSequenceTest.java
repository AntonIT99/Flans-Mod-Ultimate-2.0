package com.flansmodultimate.client.tutorial;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Which hint is on screen, for how long, and when it counts as seen. */
class TutorialSequenceTest
{
    private static final Set<TutorialHint> NONE = Set.of();
    private static final Set<TutorialHint> GUN = Set.of(TutorialHint.GUN_HELD);

    private final TutorialSequence sequence = new TutorialSequence(NONE);

    private boolean run(int ticks, Set<TutorialHint> relevant, Set<TutorialHint> done)
    {
        boolean seen = false;
        for (int i = 0; i < ticks; i++)
            seen |= sequence.update(relevant, done);
        return seen;
    }

    private void open(Set<TutorialHint> relevant)
    {
        run(TutorialSequence.SETTLE_TICKS, relevant, NONE);
    }

    @Test
    void scrollingPastAnItemOpensNoCard()
    {
        run(TutorialSequence.SETTLE_TICKS - 1, GUN, NONE);
        run(1, NONE, NONE);
        run(TutorialSequence.SETTLE_TICKS - 1, GUN, NONE);
        assertNull(sequence.getCurrent());
        run(1, GUN, NONE);
        assertEquals(TutorialHint.GUN_HELD, sequence.getCurrent());
    }

    @Test
    void theCardStaysUntilItHasBeenReadableEvenIfThePlayerIsQuicker()
    {
        open(GUN);
        assertFalse(run(TutorialSequence.MIN_TICKS - 1, GUN, GUN));
        assertEquals(TutorialHint.GUN_HELD, sequence.getCurrent());
        assertTrue(run(1, GUN, GUN));
        assertNull(sequence.getCurrent());
        assertTrue(sequence.isSeen(TutorialHint.GUN_HELD));
    }

    @Test
    void theCardGoesAfterAWhileAndNeverComesBack()
    {
        open(GUN);
        assertFalse(run(TutorialSequence.MAX_TICKS - 1, GUN, NONE));
        assertTrue(run(1, GUN, NONE));
        run(TutorialSequence.MAX_TICKS, GUN, NONE);
        assertNull(sequence.getCurrent());
    }

    @Test
    void aCardNobodyCouldReadComesBack()
    {
        open(GUN);
        assertFalse(run(5, NONE, NONE));
        assertNull(sequence.getCurrent());
        assertFalse(sequence.isSeen(TutorialHint.GUN_HELD));
        open(GUN);
        assertEquals(TutorialHint.GUN_HELD, sequence.getCurrent());
    }

    @Test
    void aCardThatWasReadableCountsAsSeenWhenItsSituationEnds()
    {
        open(GUN);
        run(TutorialSequence.MIN_TICKS, GUN, NONE);
        assertTrue(run(1, NONE, NONE));
        assertTrue(sequence.isSeen(TutorialHint.GUN_HELD));
    }

    @Test
    void oneCardAtATimeTheMostUrgentFirst()
    {
        Set<TutorialHint> both = Set.of(TutorialHint.GROUND_VEHICLE_ENTERED, TutorialHint.VEHICLE_STUCK);
        open(both);
        assertEquals(TutorialHint.VEHICLE_STUCK, sequence.getCurrent());
        run(TutorialSequence.MAX_TICKS, both, NONE);
        assertNull(sequence.getCurrent());
        open(both);
        assertEquals(TutorialHint.GROUND_VEHICLE_ENTERED, sequence.getCurrent());
    }

    @Test
    void anUrgentHintTakesThePlaceOfAReadCard()
    {
        Set<TutorialHint> entered = Set.of(TutorialHint.GROUND_VEHICLE_ENTERED);
        Set<TutorialHint> stuck = Set.of(TutorialHint.GROUND_VEHICLE_ENTERED, TutorialHint.VEHICLE_STUCK);
        open(entered);
        assertFalse(run(TutorialSequence.MIN_TICKS - 1, stuck, NONE));
        assertEquals(TutorialHint.GROUND_VEHICLE_ENTERED, sequence.getCurrent());
        assertTrue(run(1, stuck, NONE));
        open(stuck);
        assertEquals(TutorialHint.VEHICLE_STUCK, sequence.getCurrent());
    }

    @Test
    void anUrgentHintDoesNotReplaceAnotherOne()
    {
        open(Set.of(TutorialHint.VEHICLE_DAMAGED));
        run(TutorialSequence.MIN_TICKS, Set.of(TutorialHint.VEHICLE_DAMAGED, TutorialHint.VEHICLE_STUCK), NONE);
        assertEquals(TutorialHint.VEHICLE_DAMAGED, sequence.getCurrent());
    }

    @Test
    void hintsSeenEarlierStayAwayUntilTheyAreReset()
    {
        TutorialSequence later = new TutorialSequence(GUN);
        for (int i = 0; i < TutorialSequence.SETTLE_TICKS; i++)
            later.update(GUN, NONE);
        assertNull(later.getCurrent());
        later.reset();
        for (int i = 0; i < TutorialSequence.SETTLE_TICKS; i++)
            later.update(GUN, NONE);
        assertEquals(TutorialHint.GUN_HELD, later.getCurrent());
    }

    @Test
    void allHintsSeenCompleteTheTutorial()
    {
        assertFalse(sequence.isComplete());
        assertTrue(new TutorialSequence(Set.of(TutorialHint.values())).isComplete());
    }
}
