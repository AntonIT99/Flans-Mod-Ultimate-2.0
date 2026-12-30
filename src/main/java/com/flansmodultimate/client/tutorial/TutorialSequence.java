package com.flansmodultimate.client.tutorial;

import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.EnumSet;
import java.util.Set;

/** Decides which hint is on screen: one at a time, each only until the player has seen it. */
public final class TutorialSequence
{
    /** How long a card stays at least once the player has done what it explains, so that it can be read. */
    static final int MIN_TICKS = 100;
    static final int MAX_TICKS = 300;
    /** How long a situation has to last before its card opens, so that scrolling through the hotbar opens none. */
    static final int SETTLE_TICKS = 10;

    private final Set<TutorialHint> seen = EnumSet.noneOf(TutorialHint.class);
    @Nullable
    private TutorialHint candidate;
    private int candidateTicks;
    @Getter
    @Nullable
    private TutorialHint current;
    @Getter
    private int shownTicks;

    public TutorialSequence(Collection<TutorialHint> alreadySeen)
    {
        seen.addAll(alreadySeen);
    }

    public boolean isSeen(TutorialHint hint)
    {
        return seen.contains(hint);
    }

    public boolean isComplete()
    {
        return seen.size() == TutorialHint.values().length;
    }

    public Set<TutorialHint> getSeen()
    {
        return Set.copyOf(seen);
    }

    /**
     * Advances by one tick.
     *
     * @param relevant the hints whose situation holds now
     * @param done     the hints whose advice the player has just followed
     * @return whether a hint counts as seen from now on
     */
    public boolean update(Set<TutorialHint> relevant, Set<TutorialHint> done)
    {
        if (current == null)
        {
            openNext(relevant);
            return false;
        }

        shownTicks++;
        boolean finished = done.contains(current);
        // A card whose situation passes before anyone could read it comes back another time.
        boolean read = shownTicks >= MIN_TICKS;
        boolean closing = shownTicks >= MAX_TICKS || read && (finished || isDisplaced(relevant)) || !finished && !relevant.contains(current);
        if (!closing)
            return false;

        if (read)
            seen.add(current);
        close();
        return read;
    }

    private boolean isDisplaced(Set<TutorialHint> relevant)
    {
        return current != null && !current.isUrgent() && relevant.stream().anyMatch(hint -> hint.isUrgent() && !isSeen(hint));
    }

    private void openNext(Set<TutorialHint> relevant)
    {
        TutorialHint next = relevant.stream().filter(hint -> !isSeen(hint)).min(TutorialHint::compareTo).orElse(null);
        if (next != candidate)
        {
            candidate = next;
            candidateTicks = 0;
        }
        if (next != null && ++candidateTicks >= SETTLE_TICKS)
        {
            close();
            current = next;
        }
    }

    /** Takes the card off the screen without counting its hint as seen. */
    public void close()
    {
        current = null;
        shownTicks = 0;
        candidate = null;
        candidateTicks = 0;
    }

    public void reset()
    {
        seen.clear();
        close();
    }
}
