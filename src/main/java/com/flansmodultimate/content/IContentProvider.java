package com.flansmodultimate.content;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.api.content.IContentPack;
import com.flansmodultimate.util.FileUtils;
import org.apache.commons.io.FilenameUtils;
import org.jetbrains.annotations.Nullable;

import java.nio.file.*;
import java.util.List;
import java.util.Locale;

/** Internal side of a content pack: where and how it is loaded. */
public interface IContentProvider extends IContentPack
{
    @Override
    String getName();

    /**
     * Label used where a provider represents shared module-wide resources, such as texture
     * conflict reporting. Normal content packs use their own display name.
     */
    default String getConflictDisplayName()
    {
        return getName();
    }

    @Override
    Path getPath();

    void update(String name, Path path);

    String getRunId();

    /**
     * Root containing legacy type folders and alias files.
     */
    default Path getContentRoot(@Nullable FileSystem fs)
    {
        if (isArchive())
            return fs != null ? fs.getPath("/") : getExtractedPath();
        return getPath();
    }

    /**
     * Immutable packaged providers already contain final assets and data and must never be rewritten.
     */
    default boolean isPreprocessed()
    {
        return false;
    }

    /**
     * A packaged module may share one merged asset tree across several logical content providers;
     * only one of them indexes it, while each indexes assets of its own.
     */
    default boolean shouldIndexAssetsForConflicts()
    {
        return true;
    }

    default Path getTempRoot()
    {
        if (!isArchive())
            throw new IllegalArgumentException("Content Pack is not an Archive");

        Path archive = getPath().toAbsolutePath().normalize();
        Path minecraftDir = archive.getParent().getParent();
        return minecraftDir.resolve(".flansmod-temp");
    }

    default Path getExtractedPath()
    {
        if (!isArchive())
            throw new IllegalArgumentException("Content Pack is not an Archive");

        String packBase = FilenameUtils.getBaseName(getName());
        return getTempRoot().resolve(packBase + "__" + getRunId());
    }

    default Path getAssetsPath()
    {
        return getAssetsPath(null);
    }

    default Path getAssetsPath(FileSystem fs)
    {
        if (isArchive())
        {
            return (fs != null) ? fs.getPath("/assets").resolve(FlansMod.FLANSMOD_ID) : getExtractedPath().resolve("assets").resolve(FlansMod.FLANSMOD_ID);
        }
        return getPath().resolve("assets").resolve(FlansMod.FLANSMOD_ID);
    }

    /**
     * Every asset tree of this provider in lookup order: the first tree holding a file supplies it.
     * Bundled packs list their module's shared assets before their own.
     */
    default List<Path> getAssetsPaths(@Nullable FileSystem fs)
    {
        return List.of(getAssetsPath(fs));
    }

    /**
     * Legacy texture folders used by duplicate detection. Preprocessed providers may override this
     * to point at their final {@code assets/flansmod/textures} directory.
     */
    default Path getTextureSourcePath(@Nullable FileSystem fs)
    {
        return getAssetsPath(fs);
    }

    default Path getDataPath()
    {
        return getDataPath(null);
    }

    default Path getDataPath(FileSystem fs)
    {
        if (isArchive())
        {
            return (fs != null) ? fs.getPath("/data").resolve(FlansMod.FLANSMOD_ID) : getExtractedPath().resolve("data").resolve(FlansMod.FLANSMOD_ID);
        }
        return getPath().resolve("data").resolve(FlansMod.FLANSMOD_ID);
    }

    /**
     * Identifies the class file tree this provider loads its model classes from. Providers sharing one tree,
     * such as several logical packs packaged in the same mod, also share their loaded model classes. Providers
     * with different trees stay isolated from each other and may use the same model class names.
     */
    default String getModelSourceId()
    {
        return getPath().toString();
    }

    default Path getModelPath(String modelFullClassName, @Nullable FileSystem fs)
    {
        if (isArchive() && fs != null)
        {
            return fs.getPath("/" + modelFullClassName.replace(".", "/") + FileUtils.CLASS_EXTENSION);
        }
        return getPath().resolve(modelFullClassName.replace(".", "/") + FileUtils.CLASS_EXTENSION);
    }

    /**
     * Whether this provider ships the named model class. Model class names come from content-pack
     * definitions, so a name no platform accepts as a path resolves to no class file here instead
     * of failing the caller with an {@link InvalidPathException}.
     */
    default boolean hasModelPath(String modelFullClassName, @Nullable FileSystem fs)
    {
        try
        {
            return Files.exists(getModelPath(modelFullClassName, fs));
        }
        catch (InvalidPathException e)
        {
            return false;
        }
    }

    boolean equals(Object obj);

    int hashCode();

    default boolean isArchive()
    {
        return isJarFile() || isZipFile();
    }

    default boolean isDirectory()
    {
        return Files.isDirectory(getPath());
    }

    default boolean isJarFile()
    {
        return getPath().toString().toLowerCase(Locale.ROOT).endsWith(FileUtils.JAR_EXTENSION);
    }

    default boolean isZipFile()
    {
        return getPath().toString().toLowerCase(Locale.ROOT).endsWith(FileUtils.ZIP_EXTENSION);
    }
}
