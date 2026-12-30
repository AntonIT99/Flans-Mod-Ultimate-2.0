package com.wolffsmod.npcs.client;

import com.flansmodultimate.api.species.FlansSpecies;
import com.flansmodultimate.api.species.PlayableSpecies;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import noppes.npcs.client.gui.model.GuiCreationScreenInterface;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class FlanSpeciesBrowserTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void speciesOpenTheirSkinsAndDroidsTheirArmor()
    {
        GuiCreationScreenInterface screen = mock(GuiCreationScreenInterface.class);
        try (MockedStatic<FlansSpecies> species = mockStatic(FlansSpecies.class, CALLS_REAL_METHODS))
        {
            species.when(FlansSpecies::getAll).thenReturn(List.of(new PlayableSpecies("zabrak", Component.literal("Zabrak"), false, List.of("zabrak/red", "zabrak/yellow")),
                new PlayableSpecies("wookiee", Component.literal("Wookiee"), false, List.of("wookiee")), new PlayableSpecies("droid", Component.literal("Droid"), true, List.of("droid/b1"))));
            species.when(() -> FlansSpecies.getLookName(anyString())).thenAnswer(call -> Component.literal(call.getArgument(0)));
            species.when(() -> FlansSpecies.getDisplayName(anyString())).thenAnswer(call -> Component.literal(call.getArgument(0)));
            species.when(() -> FlansSpecies.get(any())).thenReturn("zabrak/yellow");
            FlanSpeciesBrowser browser = new FlanSpeciesBrowser();
            assertEquals(List.of("human", "Droid", "Wookiee", "Zabrak"), browser.labels());
            assertEquals(3, browser.selectedRow(screen));
            assertEquals(Optional.of("human"), browser.open(0));
            assertEquals(Optional.of("wookiee"), browser.open(2));
            assertTrue(browser.open(4).isEmpty());

            assertTrue(browser.open(1).isEmpty());
            assertEquals(List.of("droid/b1"), browser.labels());
            assertEquals(-1, browser.selectedRow(screen));
            assertEquals(Optional.of("droid/b1"), browser.open(0));
            assertTrue(browser.back());

            assertTrue(browser.open(3).isEmpty());
            assertEquals(1, browser.selectedRow(screen));
            assertEquals(Optional.of("zabrak/yellow"), browser.open(1));
            assertTrue(browser.open(2).isEmpty());
            assertTrue(browser.back());
            assertFalse(browser.back());
        }
    }
}
