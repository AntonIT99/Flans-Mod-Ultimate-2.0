package com.flansmodultimate.config;

import lombok.Getter;

/** Largest side length the armor, vehicle, gun and flag textures of content packs keep; larger ones are halved until they fit. */
public enum EnumTextureSizeLimit
{
    /** Chosen from the graphics card's video memory. */
    AUTOMATIC(-1),
    UNLIMITED(0),
    PX_4096(4096),
    PX_2048(2048),
    PX_1024(1024),
    PX_512(512);

    /** Just below 8 and 4 GiB: drivers report a little less than the card has, and AMD only what is free. */
    private static final long PLENTY_OF_MEMORY_MIB = 7168;
    private static final long LITTLE_MEMORY_MIB = 3584;

    /** Maximum width and height in pixels, 0 for no limit, or -1 when it depends on the video memory. */
    @Getter
    private final int pixels;

    EnumTextureSizeLimit(int pixels)
    {
        this.pixels = pixels;
    }

    /** The limit in pixels, or 0 for none, that Automatic takes for this much video memory; 0 MiB when the driver does not report it. */
    public static int automaticPixels(long videoMemoryMebibytes)
    {
        if (videoMemoryMebibytes >= PLENTY_OF_MEMORY_MIB)
            return UNLIMITED.pixels;
        if (videoMemoryMebibytes <= 0 || videoMemoryMebibytes >= LITTLE_MEMORY_MIB)
            return PX_2048.pixels;
        return PX_1024.pixels;
    }
}
