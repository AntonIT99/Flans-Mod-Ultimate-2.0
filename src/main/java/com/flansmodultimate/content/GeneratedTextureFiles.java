package com.flansmodultimate.content;

import com.flansmodultimate.util.DynamicReference;
import com.flansmodultimate.util.FileUtils;
import com.flansmodultimate.util.FlansLog;
import com.flansmodultimate.util.ResourceUtils;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import org.apache.commons.io.FilenameUtils;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Copies legacy PNGs and only removes destinations explicitly created and still owned by us. */
final class GeneratedTextureFiles
{
    private static final int VERSION = 2;
    private static final String MANIFEST = ".flansmod_generated_textures.json";
    private static final Gson GSON = new Gson();
    private record Copy(String source, ContentFileCache.Stamp input, ContentFileCache.Stamp output, boolean owned, String digest)
    {}
    private record Manifest(int version, Map<String, Copy> files)
    {}
    private record PlannedCopy(Path input, String source, String target, Path output, boolean owned)
    {}

    private GeneratedTextureFiles()
    {}

    static void copy(Path source, Path destination)
    {
        copy(source, destination, Map.of(), false);
    }

    static void copy(Path source, Path destination, Map<String, DynamicReference> aliases, boolean armor)
    {
        copy(source, destination, aliases, armor, ContentLoadingWorkers.sequential());
    }

    /** Targets are chosen in input order, so collisions resolve the same way with any number of workers. */
    static void copy(Path source, Path destination, Map<String, DynamicReference> aliases, boolean armor, ContentLoadingWorkers workers)
    {
        try
        {
            Manifest previous = read(destination);
            Set<String> ownedTargets = ownedTargets(destination, previous, workers);
            List<PlannedCopy> plans = planCopies(source, destination, aliases, armor, ownedTargets);
            for (Path directory : plans.stream().map(plan -> plan.output().getParent()).collect(Collectors.toSet()))
                Files.createDirectories(directory);

            Map<String, Copy> generated = new TreeMap<>();
            List<Copy> copies = workers.map(plans, GeneratedTextureFiles::perform);
            for (int i = 0; i < plans.size(); i++)
                generated.put(plans.get(i).target(), copies.get(i));

            for (String old : previous.files().keySet())
                if (!generated.containsKey(old) && ownedTargets.contains(old))
                    Files.deleteIfExists(destination.resolve(old));
            if (generated.isEmpty())
                Files.deleteIfExists(destination.resolve(MANIFEST));
            else
                ContentFileCache.writeJson(destination.resolve(MANIFEST), GSON.toJsonTree(new Manifest(VERSION, generated)));
        }
        catch (IOException | RuntimeException e)
        {
            FlansLog.log.error("Could not generate textures from '{}' to '{}': {}", source, destination, e.toString());
        }
    }

    private static List<PlannedCopy> planCopies(Path source, Path destination, Map<String, DynamicReference> aliases, boolean armor, Set<String> ownedTargets) throws IOException
    {
        List<PlannedCopy> plans = new ArrayList<>();
        Set<String> planned = new HashSet<>();
        for (Path input : sources(source))
        {
            String desired = targetName(sourceName(source, input), aliases, armor);
            String target = desired;
            for (int suffix = 1;; suffix++)
            {
                Path output = destination.resolve(target);
                boolean owned = ownedTargets.contains(target);
                if (!planned.contains(target) && (owned || !Files.exists(output) || !FileUtils.isDifferentFileContent(input, output, true)))
                {
                    plans.add(new PlannedCopy(input, sourceName(source, input), target, output, owned));
                    planned.add(target);
                    break;
                }
                target = FilenameUtils.getBaseName(desired) + "-" + suffix + FileUtils.PNG_EXTENSION;
            }
        }
        return plans;
    }

    static boolean needsUpdate(Path source, Path destination, Map<String, DynamicReference> aliases, boolean armor)
    {
        try
        {
            Manifest previous = read(destination);
            List<Path> inputs = sources(source);
            if (previous.version() != VERSION)
                return !inputs.isEmpty() || !previous.files().isEmpty();
            Map<String, Copy> bySource = new LinkedHashMap<>();
            previous.files().values().forEach(copy -> bySource.put(copy.source(), copy));
            if (bySource.size() != inputs.size())
                return true;
            for (Path input : inputs)
            {
                Copy copy = bySource.get(sourceName(source, input));
                if (copy == null || !ContentFileCache.stamp(input).equals(copy.input()))
                    return true;
            }
            for (Map.Entry<String, Copy> entry : previous.files().entrySet())
            {
                Path output = destination.resolve(entry.getKey());
                if (!Files.isRegularFile(output) || !ContentFileCache.stamp(output).equals(entry.getValue().output()))
                    return true;
                String desired = targetName(entry.getValue().source(), aliases, armor);
                String actual = entry.getKey();
                if (!actual.equals(desired) && !actual.startsWith(FilenameUtils.getBaseName(desired) + "-"))
                    return true;
            }
            return false;
        }
        catch (IOException | RuntimeException e)
        {
            return true;
        }
    }

    private static Copy perform(PlannedCopy plan)
    {
        try
        {
            Path input = plan.input();
            Path output = plan.output();
            boolean created = !Files.exists(output);
            if (created || (plan.owned() && FileUtils.isDifferentFileContent(input, output, true)))
                FileUtils.copyAsPng(input, output);
            boolean generated = created || plan.owned();
            return new Copy(plan.source(), ContentFileCache.stamp(input), ContentFileCache.stamp(output), generated, generated ? ContentFileCache.digest(output) : null);
        }
        catch (IOException e)
        {
            throw new UncheckedIOException(e);
        }
    }

    private static Set<String> ownedTargets(Path destination, Manifest manifest, ContentLoadingWorkers workers)
    {
        List<Map.Entry<String, Copy>> entries = List.copyOf(manifest.files().entrySet());
        List<Boolean> owned = workers.map(entries, entry -> stillOwned(destination.resolve(entry.getKey()), entry.getValue()));
        Set<String> targets = new HashSet<>();
        for (int i = 0; i < entries.size(); i++)
            if (Boolean.TRUE.equals(owned.get(i)))
                targets.add(entries.get(i).getKey());
        return targets;
    }

    private static boolean stillOwned(Path output, Copy copy)
    {
        try
        {
            return copy != null && copy.owned() && Files.isRegularFile(output) && copy.digest() != null && ContentFileCache.digest(output).equals(copy.digest());
        }
        catch (IOException e)
        {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * The textures of a legacy folder. Definitions may name one in a subfolder ({@code Texture tanks/tiger}); those come
     * after the folder's own files, which therefore keep their name if both end up with the same one.
     */
    static List<Path> sources(Path directory) throws IOException
    {
        if (!Files.isDirectory(directory))
            return List.of();
        try (Stream<Path> files = Files.walk(directory))
        {
            return files.filter(file -> file.toString().toLowerCase(Locale.ROOT).endsWith(FileUtils.PNG_EXTENSION)).filter(Files::isRegularFile)
                .filter(file -> !FileUtils.isMacOsMetadataPath(sourceName(directory, file))).sorted(Comparator.comparing((Path file) -> isNested(directory, file)).thenComparing(Comparator.naturalOrder()))
                .toList();
        }
    }

    /** Whether a pack keeps textures in subfolders of its legacy folders; also true if that cannot be read. */
    static boolean hasNestedSources(IContentProvider provider)
    {
        FileSystem fs = FileUtils.createFileSystem(provider);
        try
        {
            Path assets = provider.getAssetsPath(fs);
            Path textures = assets.resolve(ContentPackPaths.FOLDER_TEXTURES);
            for (Path directory : List.of(assets.resolve(ContentPackPaths.FOLDER_TEXTURES_SKINS), assets.resolve(ContentPackPaths.FOLDER_TEXTURES_ARMOR),
                assets.resolve(ContentPackPaths.FOLDER_TEXTURES_GUI), textures.resolve(ContentPackPaths.FOLDER_TEXTURES_ITEMS), textures.resolve(ContentPackPaths.FOLDER_TEXTURES_BLOCKS)))
            {
                List<Path> sources = sources(directory);
                // Files in subfolders come last.
                if (!sources.isEmpty() && isNested(directory, sources.get(sources.size() - 1)))
                    return true;
            }
            return false;
        }
        catch (IOException | RuntimeException e)
        {
            FlansLog.log.warn("Could not look for textures in subfolders of '{}': {}", provider.getName(), e.toString());
            return true;
        }
        finally
        {
            FileUtils.closeFileSystem(fs, provider);
        }
    }

    static boolean isNested(Path directory, Path file)
    {
        return !directory.equals(file.getParent());
    }

    /** The path below the legacy folder, as a definition writes it. */
    static String sourceName(Path directory, Path file)
    {
        return directory.relativize(file).toString().replace('\\', '/');
    }

    private static String targetName(String source, Map<String, DynamicReference> aliases, boolean armor)
    {
        // Sanitizing drops the folder separators here as it does in the name a definition gives.
        String base = FilenameUtils.removeExtension(source);
        String name = armor ? LegacyTextureAliases.getArmorTextureBaseName(base) : base;
        String layer = armor ? base.substring(name.length()) : "";
        String sanitized = ResourceUtils.sanitize(name);
        DynamicReference alias = aliases.get(sanitized);
        return (alias == null ? sanitized : alias.get()) + layer + FileUtils.PNG_EXTENSION;
    }

    private static Manifest read(Path directory)
    {
        Path file = directory.resolve(MANIFEST);
        if (!Files.isRegularFile(file))
            return new Manifest(VERSION, Map.of());
        try
        {
            JsonElement json = JsonParser.parseString(Files.readString(file));
            // Old lists did not reliably distinguish authored files from generated files. Preserve them.
            if (json.isJsonArray())
                return new Manifest(1, Map.of());
            Manifest manifest = GSON.fromJson(json, Manifest.class);
            if (manifest != null && manifest.version() == VERSION && manifest.files() != null)
            {
                for (String name : manifest.files().keySet())
                    if (Path.of(name).isAbsolute() || !Path.of(name).getFileName().toString().equals(name) || name.equals(".") || name.equals(".."))
                        return new Manifest(1, Map.of());
                return manifest;
            }
        }
        catch (IOException | RuntimeException e)
        {
            FlansLog.log.warn("Ignoring invalid generated texture manifest '{}': {}", file, e.toString());
        }
        return new Manifest(1, Map.of());
    }
}
