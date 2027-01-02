package com.flansmodultimate.client.render.hud;

import com.flansmodultimate.config.EnumHudPosition;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VehicleHudLayoutTest
{
    private static final float SETTING = 0.75F;

    /** Screen pixels per font pixel. */
    private static double pixels(int width, int height, double guiScale, float setting)
    {
        return VehicleHudLayout.textScale(width, height, guiScale, setting) * guiScale;
    }

    @Test
    void theTextFollowsTheResolutionInStepsThatKeepItSharp()
    {
        assertEquals(1D, pixels(854, 480, 2D, SETTING), 1.0E-5D);
        assertEquals(1.5D, pixels(1280, 720, 3D, SETTING), 1.0E-5D);
        assertEquals(2D, pixels(1920, 1080, 4D, SETTING), 1.0E-5D);
        assertEquals(3D, pixels(2560, 1440, 5D, SETTING), 1.0E-5D);
        assertEquals(4D, pixels(3840, 2160, 8D, SETTING), 1.0E-5D);
    }

    @Test
    void theTextDoesNotFollowTheGuiScale()
    {
        assertEquals(2D, pixels(1920, 1080, 2D, SETTING), 1.0E-5D);
        assertEquals(2D, pixels(1920, 1080, 3D, SETTING), 1.0E-5D);
    }

    @Test
    void theTextNeverGetsSmallerThanTheFontAndFitsNarrowWindows()
    {
        assertEquals(1D, pixels(320, 240, 1D, 0.25F), 1.0E-5D);
        assertEquals(pixels(960, 540, 1D, SETTING), pixels(960, 1080, 1D, SETTING), 1.0E-5D);
        assertTrue(pixels(1920, 1080, 4D, 1.5F) > pixels(1920, 1080, 4D, SETTING));
    }

    @Test
    void keyHintsStayAWhileAndFadeAway()
    {
        assertEquals(1F, VehicleHudLayout.hintAlpha(0L));
        assertEquals(1F, VehicleHudLayout.hintAlpha(10_000L));
        assertEquals(0.5F, VehicleHudLayout.hintAlpha(10_500L), 1.0E-5F);
        assertEquals(0F, VehicleHudLayout.hintAlpha(60_000L));
    }

    @Test
    void theRightBlockOnlyMakesRoomForPopUpsThatCoverIt()
    {
        assertEquals(0F, VehicleHudLayout.toastBottom(0, 480, 270, 468F));
        assertEquals(64F, VehicleHudLayout.toastBottom(2, 480, 270, 468F));
        assertEquals(135F, VehicleHudLayout.toastBottom(5, 480, 270, 468F));
        assertEquals(0F, VehicleHudLayout.toastBottom(2, 480, 270, 300F));
    }

    @Test
    void itMovesThereSmoothlyAndArrives()
    {
        float first = VehicleHudLayout.ease(0F, 32F, 16L);
        assertTrue(first > 0F && first < 32F);
        assertEquals(32F, VehicleHudLayout.ease(first, 32F, 5_000L));
    }

    @Test
    void theBackgroundEndsWithTheTextButAvoidsTinySteps()
    {
        assertArrayEquals(new int[] {130, 50, 50, 90}, VehicleHudLayout.backgroundWidths(new int[] {130, 45, 50, 90}));
        assertArrayEquals(new int[] {60, 30}, VehicleHudLayout.backgroundWidths(new int[] {60, 30}));
        assertArrayEquals(new int[0], VehicleHudLayout.backgroundWidths(new int[0]));
    }

    @Test
    void lampsThatDoNotFitGoToTheNextRow()
    {
        assertArrayEquals(new int[] {0, 0, 1, 1}, VehicleHudLayout.rows(new int[] {40, 50, 30, 60}, 5, 100));
        assertArrayEquals(new int[] {0, 1, 2}, VehicleHudLayout.rows(new int[] {40, 150, 30}, 5, 100));
        assertArrayEquals(new int[0], VehicleHudLayout.rows(new int[0], 5, 100));
    }

    @Test
    void aPartOfTheHudKeepsItsDistanceFromTheChosenCornerAndStaysOnTheScreen()
    {
        assertEquals(new RadarLayout.Position(3F, 5F), VehicleHudLayout.corner(EnumHudPosition.TOP_LEFT, 3F, 5F, 42F, 50F, 427, 240));
        assertEquals(new RadarLayout.Position(382F, 5F), VehicleHudLayout.corner(EnumHudPosition.TOP_RIGHT, 3F, 5F, 42F, 50F, 427, 240));
        assertEquals(new RadarLayout.Position(3F, 185F), VehicleHudLayout.corner(EnumHudPosition.BOTTOM_LEFT, 3F, 5F, 42F, 50F, 427, 240));
        assertEquals(new RadarLayout.Position(382F, 185F), VehicleHudLayout.corner(EnumHudPosition.BOTTOM_RIGHT, 3F, 5F, 42F, 50F, 427, 240));
        assertEquals(new RadarLayout.Position(385F, 190F), VehicleHudLayout.corner(EnumHudPosition.TOP_LEFT, 500F, 500F, 42F, 50F, 427, 240));
    }

    @Test
    void aLongSideLineStartsFurtherLeftInsteadOfRunningOffTheScreen()
    {
        assertEquals(309, VehicleHudLayout.sideLineLeft(309, 60, 427));
        assertEquals(264, VehicleHudLayout.sideLineLeft(309, 160, 427));
        assertEquals(0, VehicleHudLayout.sideLineLeft(309, 500, 427));
    }

    @Test
    void theLinesBesideTheHotbarOnlyMakeWayForAGaugeInTheirPlace()
    {
        // Narrow window: above the gauge. Wide window: beside it.
        assertEquals(45F, VehicleHudLayout.sideLinesLift(new RadarLayout.Position(382F, 195F), 42F, 309F, 225F));
        assertEquals(0F, VehicleHudLayout.sideLinesLift(new RadarLayout.Position(595F, 315F), 42F, 416F, 345F));
        // The gauge in an upper corner, or the lines moved up there as well.
        assertEquals(0F, VehicleHudLayout.sideLinesLift(new RadarLayout.Position(382F, 3F), 42F, 309F, 225F));
        assertEquals(0F, VehicleHudLayout.sideLinesLift(new RadarLayout.Position(382F, 3F), 42F, 309F, 60F));
    }
}
