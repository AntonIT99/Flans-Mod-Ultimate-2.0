package com.flansmodultimate.common.physics;

import com.flansmodultimate.api.driveables.FlightEnvironment;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.world.level.Level;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DimensionPhysicsTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void anAddonAnswersBeforeAFallbackThatRegisteredEarlier()
    {
        // Registrations stay for the life of the JVM, so these answer for their own levels only.
        Level known = mock(Level.class);
        Level planet = mock(Level.class);
        FlightEnvironment orbit = FlightEnvironment.space(0D, 18D);
        FlightEnvironment light = new FlightEnvironment(0.17D, 1D, true, Double.NaN, 18D, 0D, 0.5D, 0D);
        DimensionPhysics.registerFallback(level -> level == known || level == planet ? light : null);
        DimensionPhysics.register(level -> level == known ? orbit : null);

        assertSame(orbit, DimensionPhysics.of(known));
        assertSame(light, DimensionPhysics.of(planet));
        assertSame(FlightEnvironment.DEFAULT, DimensionPhysics.of(mock(Level.class)));
    }
}
