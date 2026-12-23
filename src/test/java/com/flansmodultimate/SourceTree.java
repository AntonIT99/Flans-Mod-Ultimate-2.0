package com.flansmodultimate;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.io.FileNotFoundException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/**
 * Finds repository sources for tests that read them. A file below {@code src/} is either shared by all Minecraft versions
 * or sits in the folder of one version, so a test that only looked below {@code src/} would silently skip the latter.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SourceTree
{
    /** Set by the build to {@code versions/<minecraft version>}. */
    private static final Path VERSION = Path.of(System.getProperty("fmu.versionDirectory"));

    /** The existing folders of a path such as {@code src/main/java}: the shared one, then this version's. */
    public static List<Path> roots(String path)
    {
        return Stream.of(Path.of(path), VERSION.resolve(path)).filter(Files::isDirectory).toList();
    }

    /** The one place where a file or folder such as {@code src/main/resources/pack.mcmeta} exists. */
    public static Path find(String path) throws FileNotFoundException
    {
        return Stream.of(Path.of(path), VERSION.resolve(path)).filter(Files::exists).findFirst().orElseThrow(() -> new FileNotFoundException(path));
    }

    /** The path below {@code src/} that a file has in either place, with forward slashes. */
    public static String logicalPath(Path file)
    {
        Path relative = file.startsWith(VERSION) ? VERSION.relativize(file) : file;
        return relative.toString().replace('\\', '/');
    }

    /** This version's own folder of a module folder such as {@code src/npcs}, which may not exist. */
    public static Path versionFolder(Path repository, Path module)
    {
        // A pack keeps its version folders inside its own repository.
        Path inModule = module.resolve("versions").resolve(VERSION.getFileName());
        return Files.isDirectory(inModule) ? inModule : repository.resolve(VERSION).resolve(repository.relativize(module));
    }
}
