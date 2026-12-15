package com.flansmodultimate.content;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static com.flansmodultimate.content.ContentPackPaths.*;

/**
 * Build tooling: writes the legacy texture index that every bundled asset tree ships, so the game
 * reads the names and pixel signatures of read-only content instead of decoding every texture on a
 * first launch.
 *
 * <p>
 * Run by the {@code generate<module>TextureIndexes} tasks before a module's resources are packaged.
 * It indexes with the game's own code, which is what keeps a bundled index and the loader in step;
 * raise {@link BundledTextureIndex#FORMAT_VERSION} whenever that changes what is recorded.
 * </p>
 *
 * <p>
 * Arguments: the module's resources directory, the directory to write the generated resources to,
 * and a cache directory of its own, which lets a rerun reuse the signatures of unchanged textures.
 * </p>
 */
public final class TextureIndexGenerator
{
    private static final int EXPECTED_ARGUMENTS = 3;
    private static final String FOLDER_ASSETS = "assets";
    private static final String FOLDER_CONTENT = "flans_content";
    private static final String NAMESPACE = "flansmod";

    private TextureIndexGenerator()
    {}

    public static void main(String[] args) throws IOException
    {
        if (args.length != EXPECTED_ARGUMENTS)
            throw new IllegalArgumentException("Usage: TextureIndexGenerator <resources directory> <output directory> <cache directory>");
        Path resources = Paths.get(args[0]).toAbsolutePath().normalize();
        Path output = Paths.get(args[1]).toAbsolutePath().normalize();
        ContentFileCache.configure(Paths.get(args[2]));
        int written = 0;
        for (Path tree : assetTrees(resources))
        {
            if (!hasLegacyTextures(tree))
                continue;
            Path file = output.resolve(resources.relativize(tree)).resolve(BundledTextureIndex.FILE_NAME);
            Files.createDirectories(file.getParent());
            Files.writeString(file, PackAssetIndex.bundle(tree), StandardCharsets.UTF_8);
            written++;
        }
        System.out.printf("Indexed the legacy textures of %d asset tree(s) below %s%n", written, resources);
    }

    /** The module's shared assets and the assets of every pack that ships its own, as the game indexes them. */
    private static List<Path> assetTrees(Path resources) throws IOException
    {
        List<Path> trees = new ArrayList<>();
        trees.add(resources.resolve(FOLDER_ASSETS).resolve(NAMESPACE));
        Path packs = resources.resolve(FOLDER_CONTENT);
        if (Files.isDirectory(packs))
        {
            try (Stream<Path> paths = Files.list(packs))
            {
                paths.filter(Files::isDirectory).sorted().forEach(pack -> trees.add(pack.resolve(FOLDER_ASSETS).resolve(NAMESPACE)));
            }
        }
        return trees.stream().filter(Files::isDirectory).toList();
    }

    private static boolean hasLegacyTextures(Path tree)
    {
        Path textures = tree.resolve(FOLDER_TEXTURES);
        return Stream.of(FOLDER_TEXTURES_ARMOR, FOLDER_TEXTURES_GUI, FOLDER_TEXTURES_SKINS).map(textures::resolve).anyMatch(Files::isDirectory);
    }
}
