package com.flansmodultimate.client.gui;

import java.util.function.DoubleToIntFunction;

/**
 * How the class menu spreads over the window: the GUI scale it is drawn at, its columns, the rows a page has room for and
 * how much wider than its texture a column is.
 */
record ClassMenuLayout(double guiScale, int columns, int rowsPerPage, int extraWidth)
{
    /** Left border of the panel, which stays outside the part repeated to widen it. The right one is as wide. */
    static final int BORDER_WIDTH = 9;
    /** Width of the class button and the equipment slots in the panel texture. */
    static final int COLUMN_WIDTH = 256 - 2 * BORDER_WIDTH;
    static final int COLUMN_GAP = 4;
    static final int SCREEN_MARGIN = 8;
    static final int ROW_HEIGHT = 24;
    /** Height of the title bar and the lower border with eight free pixels above and below the panel. */
    private static final int FRAME_HEIGHT = 45;
    /** The menu gets no finer than this many lines per window height, and no dot of its text smaller than two pixels. */
    private static final int MAX_SCREEN_HEIGHT = 540;
    private static final int MIN_GUI_SCALE = 2;

    /**
     * Finds the largest scale, up to the one of the player, at which all classes fit on one page. If there is none, the
     * finest one shows as many as it can.
     *
     * @param allNames
     *            the extra width a column needs at a scale for all names to be readable
     * @param mostNames
     *            the same if a few long names may be shortened, which the finest scale accepts for another column
     * @param wantedExtraWidth the extra width at which all names have their full size
     */
    static ClassMenuLayout choose(int windowWidth, int windowHeight, double playerScale, int classes, DoubleToIntFunction allNames, DoubleToIntFunction mostNames, int wantedExtraWidth)
    {
        double finest = Math.min(playerScale, Math.max(MIN_GUI_SCALE, Math.ceil(windowHeight / (double) MAX_SCREEN_HEIGHT)));
        for (double scale = playerScale; scale > finest; scale--)
        {
            int rows = rows(windowHeight, scale, 0);
            if (classes <= rows * maxColumns(windowWidth, scale, allNames))
                return create(windowWidth, scale, columnsFor(classes, rows), rows, wantedExtraWidth);
        }
        int columns = maxColumns(windowWidth, finest, mostNames);
        int rows = rows(windowHeight, finest, 0);
        if (classes <= rows * columns)
            return create(windowWidth, finest, columnsFor(classes, rows), rows, wantedExtraWidth);
        return create(windowWidth, finest, columns, rows(windowHeight, finest, ROW_HEIGHT), wantedExtraWidth);
    }

    static int panelWidth(int columns, int extraWidth)
    {
        return 2 * BORDER_WIDTH + columns * (COLUMN_WIDTH + extraWidth) + (columns - 1) * COLUMN_GAP;
    }

    private static ClassMenuLayout create(int windowWidth, double scale, int columns, int rows, int wantedExtraWidth)
    {
        int free = (scaled(windowWidth, scale) - 2 * SCREEN_MARGIN - panelWidth(columns, 0)) / columns;
        return new ClassMenuLayout(scale, columns, rows, Math.max(0, Math.min(wantedExtraWidth, free)));
    }

    private static int maxColumns(int windowWidth, double scale, DoubleToIntFunction minExtraWidth)
    {
        int extraWidth = Math.max(0, minExtraWidth.applyAsInt(scale));
        int available = scaled(windowWidth, scale) - 2 * SCREEN_MARGIN;
        int columns = 1;
        while (panelWidth(columns + 1, extraWidth) <= available)
            columns++;
        return columns;
    }

    private static int columnsFor(int classes, int rows)
    {
        return Math.max(1, (classes + rows - 1) / rows);
    }

    /** The rows that fit below each other, with some height kept free for the page buttons. */
    private static int rows(int windowHeight, double scale, int reserved)
    {
        return Math.max(1, (scaled(windowHeight, scale) - FRAME_HEIGHT - reserved) / ROW_HEIGHT);
    }

    /** The size the game gives a screen at a scale. */
    private static int scaled(int pixels, double scale)
    {
        return (int) Math.ceil(pixels / scale);
    }
}
