package com.flansmodultimate.client.tutorial;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** Where the card lies between the readouts at the left edge of the screen. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class TutorialPlacement
{
    static final float GAP = 2F;

    /**
     * Upper edge of a card: in the middle if that is free, else above the chat. Where it does not fit between both, it covers the
     * oldest lines of the chat, which is seldom full, and not the vehicle readout.
     *
     * @param above height taken at the top of the screen
     * @param below height taken at the bottom of the screen
     */
    static float top(int screenHeight, float height, float above, float below)
    {
        float top = Math.min((screenHeight - height) / 2F, screenHeight - below - GAP - height);
        top = Math.max(top, above + GAP);
        return Math.max(GAP, Math.min(top, screenHeight - height - GAP));
    }
}
