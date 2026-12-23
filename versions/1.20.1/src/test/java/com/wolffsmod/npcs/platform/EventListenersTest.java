package com.wolffsmod.npcs.platform;

import net.minecraftforge.eventbus.api.BusBuilder;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

class EventListenersTest
{
    public static class ParentEvent extends Event
    {}

    public static class TouchEvent extends ParentEvent
    {}

    public static class OtherEvent extends ParentEvent
    {}

    private final IEventBus bus = BusBuilder.builder().build();

    @Test
    void anEmptyBusHasNoListener()
    {
        assertFalse(EventListeners.any(bus, new TouchEvent()));
    }

    @Test
    void aListenerForAnotherEventDoesNotCount()
    {
        bus.addListener(EventPriority.NORMAL, false, OtherEvent.class, event ->
        {
        });
        assertFalse(EventListeners.any(bus, new TouchEvent()));
    }

    @Test
    void aLateListenerIsFoundWithoutBeingCalledAndLostOnceItLeaves()
    {
        assertFalse(EventListeners.any(bus, new TouchEvent()));
        AtomicInteger calls = new AtomicInteger();
        Consumer<TouchEvent> listener = event -> calls.incrementAndGet();
        bus.addListener(EventPriority.LOW, false, TouchEvent.class, listener);
        assertTrue(EventListeners.any(bus, new TouchEvent()));
        assertEquals(0, calls.get());
        bus.unregister(listener);
        assertFalse(EventListeners.any(bus, new TouchEvent()));
    }

    @Test
    void aListenerForAParentEventCounts()
    {
        bus.addListener(EventPriority.NORMAL, false, ParentEvent.class, event ->
        {
        });
        assertTrue(EventListeners.any(bus, new TouchEvent()));
    }
}
