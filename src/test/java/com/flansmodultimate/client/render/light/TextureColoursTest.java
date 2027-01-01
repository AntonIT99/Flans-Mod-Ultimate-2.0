package com.flansmodultimate.client.render.light;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TextureColoursTest
{
    @Test
    void colourfulPixelsOutweighGreyOnes()
    {
        float red = TextureColours.weight(new Vector3f(0.9F, 0.1F, 0.1F));
        float grey = TextureColours.weight(new Vector3f(0.6F, 0.6F, 0.6F));

        assertTrue(red > 20F * grey);
        assertEquals(0F, TextureColours.weight(new Vector3f()));
    }

    @Test
    void coloursAreScaledToFullBrightness()
    {
        assertEquals(new Vector3f(1F, 0.5F, 0F), TextureColours.normalise(new Vector3f(0.4F, 0.2F, 0F)));
        assertEquals(new Vector3f(1F), TextureColours.normalise(new Vector3f()));
    }
}
