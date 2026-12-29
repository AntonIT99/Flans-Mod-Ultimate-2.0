package com.flansmodultimate.client.gui.centre;

import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ClassAttachmentsScreenTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void aPointForOneTakesTheNewAttachment()
    {
        assertEquals(List.of("signals"), ClassAttachmentsScreen.toggle(List.of(), false, "signals", 1));
        assertEquals(List.of("signals"), ClassAttachmentsScreen.toggle(List.of("infantry"), false, "signals", 1));
        assertEquals(List.of("signals"), ClassAttachmentsScreen.toggle(List.of("signals"), true, "signals", 1), "clicking it again keeps it, nothing has a row of its own");
    }

    @Test
    void aPointForMoreAddsAndTakesOff()
    {
        assertEquals(List.of("ribbon", "badge"), ClassAttachmentsScreen.toggle(List.of("ribbon"), false, "badge", 2));
        assertEquals(List.of("ribbon"), ClassAttachmentsScreen.toggle(List.of("ribbon", "badge"), true, "badge", 2));
        assertEquals(List.of("badge", "cross"), ClassAttachmentsScreen.toggle(List.of("ribbon", "badge"), true, "cross", 2), "the first one makes way");
        assertEquals(List.of("badge", "ribbon"), ClassAttachmentsScreen.toggle(List.of("ribbon", "badge"), false, "ribbon", 2), "a default that is clicked first becomes a choice");
    }
}
