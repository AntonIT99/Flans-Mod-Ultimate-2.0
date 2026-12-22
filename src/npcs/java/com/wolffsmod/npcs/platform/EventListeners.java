package com.wolffsmod.npcs.platform;

import com.wolffsmod.npcs.NpcsMod;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.neoforged.bus.ListenerList;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.IEventBus;

import java.lang.reflect.Method;

/** Version boundary for asking a loader event bus whether anyone would receive an event. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class EventListeners
{
    private static boolean unreadable;

    /**
     * NeoForge's bus has no public way to ask, so this reads its listener list, and answers yes when it cannot.
     *
     * @return whether the bus has a listener for the event's type or one of its parents; none is called
     */
    static boolean any(IEventBus bus, Event event)
    {
        if (unreadable)
            return true;
        try
        {
            return listeners(bus, event.getClass()).getListeners().length > 0;
        }
        catch (ReflectiveOperationException | RuntimeException exception)
        {
            unreadable = true;
            NpcsMod.log.warn("Cannot read event listeners; Custom NPCs keeps raising every collision event", exception);
            return true;
        }
    }

    @SuppressWarnings("java:S3011") // The bus is an open module and exposes its listeners no other way.
    private static ListenerList listeners(IEventBus bus, Class<?> type) throws ReflectiveOperationException
    {
        Method method = bus.getClass().getDeclaredMethod("getListenerList", Class.class);
        method.setAccessible(true);
        return (ListenerList) method.invoke(bus, type);
    }
}
