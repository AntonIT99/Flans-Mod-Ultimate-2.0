package com.flansmodultimate.client.render.effects;

import com.flansmodultimate.common.types.BladeEffects;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BladeLightningTest
{
    private static final BladeEffects.Lightning LIGHTNING = new BladeEffects.Lightning(0.6F, 0.3F, 1F, 5, 1.4F);
    private static final float LENGTH = 6F;

    @Test
    void everyArcRunsAlongTheWholeBladeWithinItsReach()
    {
        for (float time = 0F; time < 200F; time += 0.7F)
        {
            List<BladeLightning.Bolt> arcs = BladeLightning.bolts(LIGHTNING, LENGTH, 7, time, false);
            assertEquals(5, arcs.size());
            for (BladeLightning.Bolt arc : arcs)
            {
                assertEquals(0F, arc.points().get(0).y, 1.0E-4F);
                assertEquals(LENGTH, arc.points().get(arc.points().size() - 1).y, 1.0E-4F);
                for (Vector3f point : arc.points())
                {
                    assertTrue(Math.hypot(point.x, point.z) <= LIGHTNING.size() + 1.0E-4F);
                    assertTrue(point.y >= 0F && point.y <= LENGTH + 1.0E-4F);
                }
                assertTrue(arc.strength() > 0.5F && arc.strength() <= 1F);
            }
        }
    }

    @Test
    void theArcsWritheWithoutJumping()
    {
        float step = 0.02F;
        for (float time = 0F; time < 60F; time += step)
        {
            List<BladeLightning.Bolt> now = BladeLightning.bolts(LIGHTNING, LENGTH, 7, time, false);
            List<BladeLightning.Bolt> next = BladeLightning.bolts(LIGHTNING, LENGTH, 7, time + step, false);
            for (int arc = 0; arc < now.size(); arc++)
                for (int i = 0; i < now.get(arc).points().size(); i++)
                    assertTrue(now.get(arc).points().get(i).distance(next.get(arc).points().get(i)) < 0.15F, "time " + time);
        }
        assertNotEquals(BladeLightning.bolts(LIGHTNING, LENGTH, 7, 0F, false), BladeLightning.bolts(LIGHTNING, LENGTH, 7, 5F, false));
    }

    @Test
    void theForksLeaveTheArcsOutwardsAndFadeOut()
    {
        for (float time = 0F; time < 100F; time += 0.9F)
        {
            List<BladeLightning.Bolt> bolts = BladeLightning.bolts(LIGHTNING, LENGTH, 7, time, true);
            assertEquals(10, bolts.size());
            for (int i = 0; i < bolts.size(); i += 2)
            {
                BladeLightning.Bolt fork = bolts.get(i + 1);
                assertTrue(bolts.get(i).points().contains(fork.points().get(0)));
                assertEquals(0F, fork.end());
                Vector3f last = fork.points().get(fork.points().size() - 1);
                assertTrue(last.isFinite());
                assertTrue(last.distance(fork.points().get(0)) < 2F * LIGHTNING.size());
            }
        }
    }

    @Test
    void theSameSeedAndTimeGiveTheSameLightning()
    {
        assertEquals(BladeLightning.bolts(LIGHTNING, LENGTH, 7, 12.3F, true), BladeLightning.bolts(LIGHTNING, LENGTH, 7, 12.3F, true));
        assertNotEquals(BladeLightning.bolts(LIGHTNING, LENGTH, 7, 12.3F, true), BladeLightning.bolts(LIGHTNING, LENGTH, 8, 12.3F, true));
        assertEquals(BladeLightning.time(1_000L), BladeLightning.time(3_601_000L));
    }
}
