package com.flansmodultimate.common.guns;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ViewRecoilTest
{
    @ParameterizedTest
    @ValueSource(floats = {-2F, 0.4F, 2F})
    void sidewaysKickReturnsToTheAim(float kick)
    {
        ViewRecoil recoil = new ViewRecoil();
        recoil.setYaw(kick);

        float yaw = 0F;
        float peak = 0F;
        for (int tick = 0; tick < 100; tick++)
        {
            ViewRecoil.Step step = recoil.update(0.8F, true);
            yaw += step.yawReturn() - step.yawKick();
            peak = Math.max(peak, Math.abs(yaw));
        }

        assertTrue(peak > Math.abs(kick), "the shot has to move the view");
        assertEquals(0F, yaw, 1E-3F);
    }

    @Test
    void bothAxesMoveAlike()
    {
        ViewRecoil recoil = new ViewRecoil();
        recoil.setPitch(3F);
        recoil.setYaw(3F);
        for (int tick = 0; tick < 20; tick++)
        {
            ViewRecoil.Step step = recoil.update(0.7F, true);
            assertEquals(step.pitchKick(), step.yawKick(), 1E-6F);
            assertEquals(step.pitchReturn(), step.yawReturn(), 1E-6F);
        }
    }

    @Test
    void theViewStaysUpWhilePitchDoesNotReturn()
    {
        ViewRecoil recoil = new ViewRecoil();
        recoil.setPitch(2F);
        assertEquals(0F, recoil.update(0.8F, false).pitchReturn());
        assertTrue(recoil.update(0.8F, true).pitchReturn() > 0F);
    }
}
