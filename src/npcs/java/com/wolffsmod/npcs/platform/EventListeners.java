package com.wolffsmod.npcs.platform;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.IEventBus;

/** Version boundary for asking a loader event bus whether anyone would receive an event. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class EventListeners
{
    /** @return whether the bus has a listener for the event's type or one of its parents; none is called */
    static boolean any(IEventBus bus, Event event)
    {
        boolean[] found = {false};
        bus.post(event, (listener, posted) -> found[0] = true);
        return found[0];
    }
}
