package com.flansmodultimate.client.gui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClassMenuLayoutTest
{
    private static final int WANTED = 90;

    private static ClassMenuLayout choose(int width, int height, double playerScale, int classes)
    {
        return ClassMenuLayout.choose(width, height, playerScale, classes, scale -> 40, scale -> 40, WANTED);
    }

    @Test
    void fewClassesKeepTheScaleOfThePlayer()
    {
        ClassMenuLayout layout = choose(1920, 1080, 4, 9);

        assertEquals(new ClassMenuLayout(4, 1, 9, WANTED), layout);
    }

    @Test
    void moreClassesGetOnlyAsFineAsNeeded()
    {
        ClassMenuLayout layout = choose(1920, 1080, 4, 26);

        assertEquals(3, layout.guiScale());
        assertEquals(2, layout.columns());
        assertEquals(13, layout.rowsPerPage());
    }

    @Test
    void mostTeamsFitOnOnePage()
    {
        ClassMenuLayout layout = choose(1920, 1080, 4, 60);

        assertEquals(2, layout.guiScale());
        assertTrue(layout.columns() * layout.rowsPerPage() >= 60);
    }

    @Test
    void tooManyClassesLeaveRoomForThePageButtons()
    {
        ClassMenuLayout layout = choose(1920, 1080, 4, 69);

        assertEquals(new ClassMenuLayout(2, 3, 19, 68), layout);
    }

    @Test
    void onlyTheFinestScaleShortensNamesForAnotherColumn()
    {
        assertEquals(2, ClassMenuLayout.choose(1920, 1080, 4, 26, scale -> 230, scale -> 40, 250).guiScale());
        assertEquals(2, ClassMenuLayout.choose(1920, 1080, 4, 38, scale -> 230, scale -> 200, 250).columns());
        assertEquals(1, ClassMenuLayout.choose(1920, 1080, 4, 38, scale -> 230, scale -> 230, 250).columns());
    }

    @Test
    void neverCoarserThanThePlayerWants()
    {
        assertEquals(1, choose(1920, 1080, 1, 5).guiScale());
        assertEquals(2, choose(1920, 1080, 2, 200).guiScale());
    }

    @Test
    void textStaysReadableOnLargeAndSmallWindows()
    {
        assertEquals(4, choose(3840, 2160, 8, 200).guiScale());
        assertEquals(3, choose(2560, 1440, 6, 200).guiScale());
        assertEquals(2, choose(854, 480, 2, 200).guiScale());
    }

    @Test
    void panelStaysInsideTheWindow()
    {
        for (int width = 640; width <= 3840; width += 107)
            for (int classes = 1; classes < 100; classes += 7)
            {
                ClassMenuLayout layout = choose(width, 1080, 4, classes);
                int screenWidth = (int) Math.ceil(width / layout.guiScale());
                assertTrue(layout.columns() == 1 || ClassMenuLayout.panelWidth(layout.columns(), layout.extraWidth()) <= screenWidth - 2 * ClassMenuLayout.SCREEN_MARGIN);
            }
    }
}
