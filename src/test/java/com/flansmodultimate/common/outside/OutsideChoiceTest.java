package com.flansmodultimate.common.outside;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OutsideChoiceTest
{
    @Test
    void theNearestAreShownUpToTheLimit()
    {
        OutsideChoice<String> choice = new OutsideChoice<>(2, value -> false);
        choice.offer("far", 90D * 90D, 100D);
        choice.offer("near", 10D * 10D, 100D);
        choice.offer("middle", 50D * 50D, 100D);
        assertEquals(List.of("near", "middle"), choice.nearest());
    }

    @Test
    void nothingBeyondTheRangeAppears()
    {
        OutsideChoice<String> choice = new OutsideChoice<>(5, value -> false);
        choice.offer("outside", 101D * 101D, 100D);
        choice.offer("edge", 100D * 100D, 100D);
        assertEquals(List.of("edge"), choice.nearest());
    }

    @Test
    void whatShowsAlreadyStaysALittleLonger()
    {
        Set<String> shown = Set.of("shown");
        OutsideChoice<String> choice = new OutsideChoice<>(1, shown::contains);
        choice.offer("new", 100D * 100D, 120D);
        choice.offer("shown", 110D * 110D, 105D);
        assertEquals(List.of("shown"), choice.nearest());

        OutsideChoice<String> later = new OutsideChoice<>(1, shown::contains);
        later.offer("shown", 130D * 130D, 105D);
        assertEquals(List.of(), later.nearest());
    }

    @Test
    void aLimitOrRangeOfNoneShowsNothing()
    {
        OutsideChoice<String> none = new OutsideChoice<>(0, value -> true);
        none.offer("here", 0D, 100D);
        assertEquals(List.of(), none.nearest());

        OutsideChoice<String> blind = new OutsideChoice<>(5, value -> true);
        blind.offer("here", 0D, 0D);
        assertEquals(List.of(), blind.nearest());
    }
}
