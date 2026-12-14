package com.flansmodultimate.content;

import com.flansmodultimate.util.FlansLog;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/**
 * The legacy texture index of one bundled asset tree, shipped inside the jar that holds the
 * textures it describes.
 *
 * <p>
 * Indexing a tree reads and decodes every texture to sign its pixels, which costs most of the
 * time a first launch spends on content. A bundled pack is read-only and travels with its index,
 * so the index needs no fingerprint: assets and index cannot drift apart inside one jar. Trees
 * without one, and every pack of the flan folder, are indexed as before.
 * </p>
 *
 * <p>
 * Written by the {@code generate<module>TextureIndexes} tasks of the build, which run the same
 * indexing code as the game, so a module's jar always carries an index of the textures it ships.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class BundledTextureIndex
{
    static final String FILE_NAME = "texture-index.json";
    /** Raised whenever what is recorded, or how it is read, changes. */
    // 2: pixel signatures read from the raster instead of through the image's colour space.
    static final int FORMAT_VERSION = 2;
    private static final Gson GSON = new GsonBuilder().create();

    /** Texture names and pixel signatures by legacy folder, as {@link PackAssetIndex} records them. */
    private record Stored(int version, Map<String, Map<String, Map<String, String>>> legacy)
    {}

    /** The index bundled in {@code assets}, or null where there is none to read. */
    @Nullable
    static Map<String, Map<String, Map<String, String>>> read(Path assets)
    {
        Path file = assets.resolve(FILE_NAME);
        if (!Files.isRegularFile(file))
            return null;
        try
        {
            Stored stored = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), Stored.class);
            if (stored == null || stored.version() != FORMAT_VERSION || !PackAssetIndex.validLegacy(stored.legacy()))
            {
                FlansLog.log.debug("Ignoring the bundled texture index '{}': it was written in another format", file);
                return null;
            }
            return stored.legacy();
        }
        catch (IOException | RuntimeException e)
        {
            FlansLog.log.warn("Ignoring unreadable bundled texture index '{}': {}", file, e.toString());
            return null;
        }
    }

    /** The file content the build writes beside an asset tree. */
    static String toJson(Map<String, Map<String, Map<String, String>>> legacy)
    {
        return GSON.toJson(new Stored(FORMAT_VERSION, legacy));
    }
}
