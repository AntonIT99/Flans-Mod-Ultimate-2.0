package com.flansmodultimate.content;

import com.flansmodultimate.util.DynamicReference;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class BundledTextureIndexTest
{
    @TempDir Path root;

    @BeforeEach
    void configure()
    {
        ContentFileCache.configure(root.resolve("cache"));
    }

    @AfterEach
    void reset()
    {
        ContentFileCache.configure(null);
    }

    @Test
    void readsTheNamesOfAReadOnlyTreeFromItsBundledIndex() throws Exception
    {
        BundledPack pack = new BundledPack("bundled", root.resolve("bundled"), true);
        png(pack, "uniform_1", 0xffff0000);
        bundle(pack);
        deleteTextures(pack);
        assertEquals("uniform", alias(pack, List.of(pack)));
    }

    @Test
    void readsEverySignatureSoACollisionNeedsNoTextures() throws Exception
    {
        BundledPack bundled = new BundledPack("bundled", root.resolve("bundled"), true);
        png(bundled, "uniform_1", 0xffff0000);
        bundle(bundled);
        deleteTextures(bundled);
        BundledPack flanFolder = new BundledPack("flan folder", root.resolve("flanFolder"), false);
        png(flanFolder, "uniform_1", 0xff0000ff);
        // The bundled signature is what tells the two apart, so the flan folder pack must give way.
        assertEquals("uniform_2", alias(flanFolder, List.of(bundled, flanFolder)));
    }

    @Test
    void ignoresAnIndexInAPackThatIsNotReadOnly() throws Exception
    {
        BundledPack pack = new BundledPack("flan folder", root.resolve("flanFolder"), false);
        png(pack, "uniform_1", 0xffff0000);
        bundle(pack);
        deleteTextures(pack);
        assertNull(alias(pack, List.of(pack)));
    }

    /** Writes the index the build bundles beside the textures of a tree. */
    private static void bundle(BundledPack pack) throws Exception
    {
        Files.writeString(pack.getAssetsPath().resolve(BundledTextureIndex.FILE_NAME), PackAssetIndex.bundle(pack.getAssetsPath()), StandardCharsets.UTF_8);
    }

    private static void deleteTextures(BundledPack pack) throws Exception
    {
        Path armor = pack.getTextureSourcePath(null).resolve("armor");
        try (var files = Files.list(armor))
        {
            for (Path file : files.toList())
                Files.delete(file);
        }
        Files.delete(armor);
        Files.delete(pack.getTextureSourcePath(null));
    }

    /** The name the texture group of {@code pack} is registered under, or null where none was read. */
    @Nullable
    private static String alias(BundledPack pack, List<IContentProvider> packs)
    {
        LegacyTextureAliases aliases = new LegacyTextureAliases();
        aliases.prepare(packs);
        for (IContentProvider provider : packs)
        {
            aliases.initialize(provider);
            aliases.findDuplicates(provider);
        }
        DynamicReference reference = aliases.getArmorTextureReferences().get(pack).get("uniform");
        return reference == null ? null : reference.get();
    }

    private static void png(BundledPack pack, String name, int color) throws Exception
    {
        Path file = pack.getTextureSourcePath(null).resolve("armor").resolve(name + ".png");
        Files.createDirectories(file.getParent());
        BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, color);
        ImageIO.write(image, "png", file.toFile());
    }

    /** A content tree laid out as a module's assets are, read-only or not. */
    private static final class BundledPack implements IContentProvider
    {
        private final String name;
        private final Path assets;
        private final boolean preprocessed;
        private final String runId = UUID.randomUUID().toString();

        private BundledPack(String name, Path path, boolean preprocessed)
        {
            this.name = name;
            this.assets = path.resolve("assets").resolve("flansmod");
            this.preprocessed = preprocessed;
        }

        @Override
        public String getName()
        {
            return name;
        }

        @Override
        public Path getPath()
        {
            return assets;
        }

        @Override
        public void update(String name, Path path)
        {
            throw new UnsupportedOperationException();
        }

        @Override
        public String getRunId()
        {
            return runId;
        }

        @Override
        public Path getAssetsPath(@Nullable FileSystem fs)
        {
            return assets;
        }

        @Override
        public Path getTextureSourcePath(@Nullable FileSystem fs)
        {
            return assets.resolve("textures");
        }

        @Override
        public boolean isPreprocessed()
        {
            return preprocessed;
        }

        @Override
        public boolean equals(Object other)
        {
            return this == other;
        }

        @Override
        public int hashCode()
        {
            return System.identityHashCode(this);
        }
    }
}
