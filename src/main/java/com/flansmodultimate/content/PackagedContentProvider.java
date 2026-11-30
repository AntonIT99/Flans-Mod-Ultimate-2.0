package com.flansmodultimate.content;

import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import java.nio.file.FileSystem;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Immutable logical content pack stored inside a normal Forge mod. Its assets are the module's shared
 * {@code assets/flansmod} tree and, optionally, a tree of its own below {@code flans_content/<pack>/assets/flansmod}.
 * The shared tree wins wherever both hold a file.
 */
@Getter
public final class PackagedContentProvider implements IContentProvider
{
    private final String name;
    private final String conflictDisplayName;
    private final String packId;
    private final Path path;
    private final Path developmentContentRoot;
    private final Path developmentAssetsRoot;
    private final Path developmentModelsRoot;
    private final String archiveContentRoot;
    private final String archiveAssetsRoot;
    private final String archiveModelsRoot;
    /** This pack's own assets, or null when it only uses the module's shared assets. */
    @Nullable
    private final Path developmentLocalAssetsRoot;
    @Nullable
    private final String archiveLocalAssetsRoot;
    private final boolean archiveBacked;
    /** Whether this provider indexes the module's shared assets; its own assets are always indexed. */
    private final boolean indexAssetsForConflicts;
    private final boolean official;
    private final String runId = UUID.randomUUID().toString();

    PackagedContentProvider(String name, String conflictDisplayName, String packId, Path path, Path developmentContentRoot, Path developmentAssetsRoot, Path developmentModelsRoot,
        String archiveContentRoot, String archiveAssetsRoot, String archiveModelsRoot, boolean archiveBacked, boolean indexAssetsForConflicts)
    {
        this(name, conflictDisplayName, packId, path, developmentContentRoot, developmentAssetsRoot, developmentModelsRoot, archiveContentRoot, archiveAssetsRoot,
            archiveModelsRoot, archiveBacked, indexAssetsForConflicts, false);
    }

    PackagedContentProvider(String name, String conflictDisplayName, String packId, Path path, Path developmentContentRoot, Path developmentAssetsRoot, Path developmentModelsRoot,
        String archiveContentRoot, String archiveAssetsRoot, String archiveModelsRoot, boolean archiveBacked, boolean indexAssetsForConflicts, boolean official)
    {
        this(name, conflictDisplayName, packId, path, developmentContentRoot, developmentAssetsRoot, developmentModelsRoot, archiveContentRoot, archiveAssetsRoot, archiveModelsRoot, null,
            null, archiveBacked, indexAssetsForConflicts, official);
    }

    @SuppressWarnings("java:S107") // Mirrors the development and archive locations of every root the provider reads.
    PackagedContentProvider(String name, String conflictDisplayName, String packId, Path path, Path developmentContentRoot, Path developmentAssetsRoot, Path developmentModelsRoot,
        String archiveContentRoot, String archiveAssetsRoot, String archiveModelsRoot, @Nullable Path developmentLocalAssetsRoot, @Nullable String archiveLocalAssetsRoot,
        boolean archiveBacked, boolean indexAssetsForConflicts, boolean official)
    {
        if ((developmentLocalAssetsRoot == null) != (archiveLocalAssetsRoot == null))
            throw new IllegalArgumentException("Pack-local assets need both a development and an archive root: " + packId);
        this.name = Objects.requireNonNull(name);
        this.conflictDisplayName = Objects.requireNonNull(conflictDisplayName);
        this.packId = Objects.requireNonNull(packId);
        this.path = path.toAbsolutePath().normalize();
        this.developmentContentRoot = Objects.requireNonNull(developmentContentRoot);
        this.developmentAssetsRoot = Objects.requireNonNull(developmentAssetsRoot);
        this.developmentModelsRoot = Objects.requireNonNull(developmentModelsRoot);
        this.archiveContentRoot = normalizeArchivePath(archiveContentRoot);
        this.archiveAssetsRoot = normalizeArchivePath(archiveAssetsRoot);
        this.archiveModelsRoot = normalizeArchivePath(archiveModelsRoot);
        this.developmentLocalAssetsRoot = developmentLocalAssetsRoot;
        this.archiveLocalAssetsRoot = archiveLocalAssetsRoot == null ? null : normalizeArchivePath(archiveLocalAssetsRoot);
        this.archiveBacked = archiveBacked;
        this.indexAssetsForConflicts = indexAssetsForConflicts;
        this.official = official;
    }

    @Override
    public void update(String name, Path path)
    {
        throw new UnsupportedOperationException("Packaged content providers are immutable");
    }

    @Override
    public boolean isPreprocessed()
    {
        return true;
    }

    @Override
    public boolean isOfficial()
    {
        return official;
    }

    @Override
    public String getConflictDisplayName()
    {
        return conflictDisplayName;
    }

    /** Production providers reopen the installed JAR; development providers use Forge's resolved directories. */
    @Override
    public boolean isArchive()
    {
        return archiveBacked;
    }

    @Override
    public boolean isDirectory()
    {
        return !archiveBacked;
    }

    @Override
    public boolean shouldIndexAssetsForConflicts()
    {
        return indexAssetsForConflicts || hasLocalAssets();
    }

    /** Whether this pack ships assets of its own below its {@code flans_content} folder. */
    public boolean hasLocalAssets()
    {
        return developmentLocalAssetsRoot != null;
    }

    @Override
    public Path getContentRoot(@Nullable FileSystem fs)
    {
        return archiveBacked ? requireArchiveFileSystem(fs).getPath(archiveContentRoot) : developmentContentRoot;
    }

    @Override
    public Path getAssetsPath(@Nullable FileSystem fs)
    {
        return archiveBacked ? requireArchiveFileSystem(fs).getPath(archiveAssetsRoot) : developmentAssetsRoot;
    }

    /** This pack's own assets, or null when it has none. */
    @Nullable
    public Path getLocalAssetsPath(@Nullable FileSystem fs)
    {
        if (!hasLocalAssets())
            return null;
        return archiveBacked ? requireArchiveFileSystem(fs).getPath(archiveLocalAssetsRoot) : developmentLocalAssetsRoot;
    }

    /** The module's shared assets first, so they win over this pack's own. */
    @Override
    public List<Path> getAssetsPaths(@Nullable FileSystem fs)
    {
        Path local = getLocalAssetsPath(fs);
        return local == null ? List.of(getAssetsPath(fs)) : List.of(getAssetsPath(fs), local);
    }

    /** The asset trees this provider indexes for name conflicts, in the order of {@link #getIndexedArchiveAssetsRoots()}. */
    List<Path> getIndexedAssetsPaths(@Nullable FileSystem fs)
    {
        List<Path> roots = new ArrayList<>(2);
        if (indexAssetsForConflicts)
            roots.add(getAssetsPath(fs));
        Path local = getLocalAssetsPath(fs);
        if (local != null)
            roots.add(local);
        return roots;
    }

    /** Archive paths of {@link #getIndexedAssetsPaths}, which identify cached indexes without opening the archive. */
    List<String> getIndexedArchiveAssetsRoots()
    {
        List<String> roots = new ArrayList<>(2);
        if (indexAssetsForConflicts)
            roots.add(archiveAssetsRoot);
        if (archiveLocalAssetsRoot != null)
            roots.add(archiveLocalAssetsRoot);
        return roots;
    }

    @Override
    public Path getTextureSourcePath(@Nullable FileSystem fs)
    {
        return getAssetsPath(fs).resolve("textures");
    }

    /** All logical packs packaged below the same models root share their model classes. */
    @Override
    public String getModelSourceId()
    {
        return path + "!" + (archiveBacked ? archiveModelsRoot : developmentModelsRoot);
    }

    @Override
    public Path getModelPath(String modelFullClassName, @Nullable FileSystem fs)
    {
        Path root = archiveBacked ? requireArchiveFileSystem(fs).getPath(archiveModelsRoot) : developmentModelsRoot;
        return root.resolve(modelFullClassName.replace('.', '/') + ".class");
    }

    @Override
    public boolean equals(Object obj)
    {
        return this == obj || obj instanceof PackagedContentProvider other && path.equals(other.path) && packId.equals(other.packId);
    }

    @Override
    public int hashCode()
    {
        return Objects.hash(path, packId);
    }

    @Override
    public String toString()
    {
        return name + " [" + packId + " in " + path + "]";
    }

    private static String normalizeArchivePath(String path)
    {
        return path.startsWith("/") ? path : "/" + path;
    }

    private FileSystem requireArchiveFileSystem(@Nullable FileSystem fs)
    {
        if (fs == null)
            throw new IllegalStateException("Production packaged provider requires an open JAR filesystem: " + this);
        return fs;
    }
}
