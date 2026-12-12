package com.flansmod.client.model;

import com.flansmod.client.tmt.ModelRendererTurbo;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A driveable rests on the lowest point its model draws, so the measurement has to
 * read the frame the renderer draws: a legacy model mirrors itself in {@code flipAll}
 * as it is built, which leaves Y pointing up.
 */
class ModelGroundContactTest
{
    private static final int TEXTURE_X = 128;
    private static final int TEXTURE_Y = 64;

    @Test
    void theDeepestContactPartCarriesTheVehicle()
    {
        // The hull reaches 4 pixels below the origin and the wheel 12, as authored before the flip.
        assertEquals(12F, new TestVehicle(7F).groundContactDepth(), 1.0E-4F);
    }

    @Test
    void theBodyCarriesAVehicleWhoseWheelsStopShortOfIt()
    {
        // Nothing a model draws in place belongs underground, so a tucked-up wheel does not raise the hull.
        assertEquals(4F, new TestVehicle(-6F).groundContactDepth(), 1.0E-4F);
    }

    @Test
    void anEmptyModelIsNotMeasured()
    {
        assertTrue(Float.isNaN(new ModelVehicle().groundContactDepth()));
    }

    /** A hull and one wheel, authored and flipped the way legacy pack models are. */
    private static final class TestVehicle extends ModelVehicle
    {
        TestVehicle(float wheelCentreBelowOrigin)
        {
            bodyModel = new ModelRendererTurbo[]{new ModelRendererTurbo(this, 0, 0, TEXTURE_X, TEXTURE_Y)};
            bodyModel[0].addBox(-20F, -6F, -10F, 40, 10, 20);
            leftBackWheelModel = new ModelRendererTurbo[]{new ModelRendererTurbo(this, 0, 0, TEXTURE_X, TEXTURE_Y)};
            leftBackWheelModel[0].addBox(-5F, -5F, -5F, 10, 10, 10);
            leftBackWheelModel[0].setRotationPoint(-14F, wheelCentreBelowOrigin, 10F);
            flipAll();
        }
    }
}
