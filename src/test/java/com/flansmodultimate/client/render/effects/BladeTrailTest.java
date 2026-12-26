package com.flansmodultimate.client.render.effects;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BladeTrailTest
{
    private static final long DURATION = 200L;

    @Test
    void onlyASwungBladeLeavesATrailThatFadesOut()
    {
        BladeTrail trail = new BladeTrail();
        add(trail, 0L, 0D, false);
        add(trail, 10L, 1D, false);
        assertTrue(trail.sections(10L, DURATION).isEmpty());

        add(trail, 20L, 2D, true);
        add(trail, 30L, 3D, true);
        List<BladeTrail.Section> sections = trail.sections(30L, DURATION);
        assertEquals(2, sections.size());
        assertEquals(0F, sections.get(1).age());
        assertEquals(3D, sections.get(1).tip().x);

        add(trail, 130L, 9D, false);
        List<BladeTrail.Section> fading = trail.sections(130L, DURATION);
        assertEquals(0.5F, fading.get(fading.size() - 1).age());
        assertEquals(3D, fading.get(fading.size() - 1).tip().x, "The trail stays where the swing ended");

        add(trail, 300L, 9D, false);
        assertTrue(trail.sections(300L, DURATION).isEmpty());
    }

    @Test
    void slowFramesGetPointsInBetweenOnASmoothCurve()
    {
        BladeTrail trail = new BladeTrail();
        for (int i = 0; i < 4; i++)
            add(trail, i * 48L, i, true);
        List<BladeTrail.Section> sections = trail.sections(144L, DURATION);
        assertEquals(13, sections.size());
        for (int i = 1; i < sections.size(); i++)
        {
            assertTrue(sections.get(i).age() < sections.get(i - 1).age());
            assertTrue(sections.get(i).tip().x > sections.get(i - 1).tip().x);
        }
        assertEquals(1.5D, sections.get(6).tip().x, 1.0E-5D);
    }

    @Test
    void aNewSwingOrViewStartsANewTrail()
    {
        BladeTrail trail = new BladeTrail();
        add(trail, 0L, 0D, true);
        add(trail, 10L, 1D, true);
        add(trail, 20L, 2D, false);
        add(trail, 30L, 5D, true);
        assertTrue(trail.sections(30L, DURATION).isEmpty());

        add(trail, 40L, 6D, true);
        assertFalse(trail.sections(40L, DURATION).isEmpty());
        trail.track(50L, Vec3.ZERO, Vec3.ZERO, true, true, DURATION);
        assertTrue(trail.sections(50L, DURATION).isEmpty());
    }

    @Test
    void aSecondDrawAtTheSameTimeReplacesTheFirst()
    {
        BladeTrail trail = new BladeTrail();
        add(trail, 0L, 0D, true);
        add(trail, 10L, 1D, true);
        add(trail, 10L, 2D, true);
        List<BladeTrail.Section> sections = trail.sections(10L, DURATION);
        assertEquals(2, sections.size());
        assertEquals(2D, sections.get(1).tip().x);
    }

    private static void add(BladeTrail trail, long millis, double x, boolean swinging)
    {
        trail.track(millis, new Vec3(x, 0D, 0D), new Vec3(x, 1D, 0D), swinging, false, DURATION);
    }
}
