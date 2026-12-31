package com.flansmodultimate.client;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URI;
import java.nio.ByteBuffer;

import static org.junit.jupiter.api.Assertions.*;

class WebImagesTest
{
    @Test
    void redirectsMustNotLeaveTheSafeWay() throws IOException
    {
        URI from = URI.create("https://example.com/skins/a.png");
        assertEquals(URI.create("https://example.com/skins/b.png"), WebImages.redirect(from, "b.png"));
        assertEquals(URI.create("https://other.example.org/c.png"), WebImages.redirect(from, "https://other.example.org/c.png"));
        assertThrows(IOException.class, () -> WebImages.redirect(from, "http://example.com/skins/a.png"));
        assertThrows(IOException.class, () -> WebImages.redirect(from, "file:///etc/passwd"));
        assertThrows(IOException.class, () -> WebImages.redirect(from, "not an address"));
    }

    @Test
    void theSizeIsReadFromTheHeader()
    {
        ByteBuffer header = ByteBuffer.allocate(24).putLong(0x89504E470D0A1A0AL).putInt(13).putInt(0x49484452).putInt(64).putInt(32);
        assertEquals(new WebImages.Size(64, 32), WebImages.size(header.array()));
        assertNull(WebImages.size(new byte[24]));
        assertNull(WebImages.size(new byte[3]));
    }
}
