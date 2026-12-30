package com.flansmodultimate.config;

/** Corner of the screen a part of the vehicle HUD is measured from. */
public enum EnumHudPosition
{
    /** Where the rest of the HUD leaves room. */
    AUTOMATIC,
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT;

    public boolean isLeft()
    {
        return this == TOP_LEFT || this == BOTTOM_LEFT;
    }

    public boolean isBottom()
    {
        return this == BOTTOM_LEFT || this == BOTTOM_RIGHT;
    }
}
