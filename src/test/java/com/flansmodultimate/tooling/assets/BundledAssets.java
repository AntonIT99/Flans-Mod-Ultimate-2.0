package com.flansmodultimate.tooling.assets;

import com.flansmodultimate.SourceTree;
import com.flansmodultimate.util.PixelSignature;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.jetbrains.annotations.Nullable;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Scans the assets that ship in a game: each source set's shared {@code assets} tree and the optional
 * {@code flans_content/<pack>/assets} trees of its packs. They all share namespaces such as {@code flansmod},
 * so the scan finds the asset paths and merged keys they disagree on, and references to assets that only
 * another pack ships in its own tree.
 * <p>
 * Rules: differing files or merged keys ({@code sounds.json} events, {@code sound-lengths.json} entries and
 * {@code lang} keys) are conflicts, except sounds that differ between modules, which sound priority resolves.
 * Identical copies are allowed. Assets several packs use belong in the module's shared tree.
 */
public final class BundledAssets
{
    /** Source sets that never ship in a game. */
    private static final Set<String> EXCLUDED_SOURCE_SETS = Set.of("test", "npcGameTest");
    /** Enough to keep the disk busy without exhausting the test heap with decoded textures. */
    private static final int HASH_THREADS = 6;
    private static final String MAIN = "main";
    private static final String MAIN_MOD_ID = "flansmodultimate";
    private static final String FILE = "file";
    private static final String SOUNDS_JSON = "sounds.json";
    private static final String SOUND_LENGTHS_JSON = "sound-lengths.json";
    private static final String MUZZLE_MEASUREMENTS_JSON = "muzzle-measurements.json";
    private static final String ASSETS = "assets";
    private static final String CONTENT = "flans_content";
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    /** Definitions write None for no texture, sound or overlay. */
    private static final String NO_ASSET = "none";
    private static final Pattern MOD_ID = Pattern.compile("modId\\s*:\\s*['\"]([^'\"]+)['\"]");
    private static final Pattern LANG = Pattern.compile("lang/[^/]+\\.json");
    private static final Pattern ATLAS = Pattern.compile("atlases/[^/]+\\.json");
    /** Definition keys whose values name textures, sounds, models or animations. */
    private static final Pattern ASSET_KEY = Pattern.compile("sound|texture|icon|paintjob|overlay|skin|model|scope|gui|animation");
    private static final Pattern REFERENCE = Pattern.compile("(?:([a-z0-9_.-]+):)?([a-z0-9_./-]+)");
    private static final Set<String> NAMED_FOLDERS = Set.of("sounds", "textures", "models", "animations");
    private static final Set<String> NAME_EXTENSIONS = Set.of("png", "ogg", "obj", "json", "tcn", "mcmeta");

    private final List<Tree> trees = new ArrayList<>();
    private final List<Pack> packs = new ArrayList<>();
    private final Map<String, String> modIds = new HashMap<>();
    private final Set<String> packagedModules = new HashSet<>();
    /** Relative file paths of each tree, without its merged files. */
    private final Map<Tree, Set<String>> treeFiles = new LinkedHashMap<>();
    private final Map<Item, List<Occurrence>> items = new TreeMap<>();
    private final List<String> problems = new ArrayList<>();
    private final List<Difference> differences = new ArrayList<>();
    private final List<Duplicate> duplicates = new ArrayList<>();

    /** One shared or pack-local asset tree. */
    public record Tree(String module, @Nullable String pack, Path assets)
    {
        public String label()
        {
            return pack == null ? module : module + "/" + pack;
        }
    }

    /** A logical pack of a source set, with or without assets of its own. */
    private record Pack(String module, String id, Path root)
    {}

    /** An asset path such as {@code flansmod/sounds/x.ogg}, or a key of a merged file such as {@code flansmod/lang/en_us.json}. */
    public record Item(String kind, String name) implements Comparable<Item>
    {
        public boolean isFile()
        {
            return FILE.equals(kind);
        }

        public boolean isSound()
        {
            return isFile() ? name.matches("[^/]+/sounds/.+") : kind.endsWith("/" + SOUNDS_JSON) || kind.endsWith("/" + SOUND_LENGTHS_JSON);
        }

        public String display()
        {
            return isFile() ? name : kind + " > " + name;
        }

        @Override
        public int compareTo(Item other)
        {
            int kinds = kind.compareTo(other.kind);
            return kinds != 0 ? kinds : name.compareTo(other.name);
        }
    }

    /** One tree's copy of an item: a file digest or a canonical JSON value. */
    public record Occurrence(Tree tree, String value, long size)
    {}

    /** An item whose trees disagree. Allowed differences are sounds that only differ between modules. */
    public record Difference(Item item, List<Occurrence> occurrences, boolean allowed)
    {}

    /** A file that several modules ship byte for byte, or for a PNG pixel for pixel. */
    public record Duplicate(Item item, List<Occurrence> occurrences)
    {}

    private BundledAssets()
    {}

    public static BundledAssets scan(Path repository) throws IOException
    {
        BundledAssets assets = new BundledAssets();
        assets.discover(repository);
        Map<Item, List<Map.Entry<Tree, Path>>> files = new TreeMap<>();
        for (Tree tree : assets.trees)
            assets.read(tree, files);
        assets.hash(files);
        assets.compare();
        return assets;
    }

    public List<Tree> getTrees()
    {
        return Collections.unmodifiableList(trees);
    }

    /** Items the trees disagree on, allowed or not. */
    public List<Difference> getDifferences()
    {
        return Collections.unmodifiableList(differences);
    }

    /** Files that several modules ship byte for byte. */
    public List<Duplicate> getDuplicates()
    {
        return Collections.unmodifiableList(duplicates);
    }

    /** Conflicts that fail the build: disallowed differences, references to another pack's own assets and unreadable files. */
    public List<String> violations() throws IOException
    {
        List<String> violations = new ArrayList<>(problems);
        for (Difference difference : differences)
        {
            if (!difference.allowed())
                violations.add(difference.item().display() + " differs between " + labels(difference.occurrences()));
        }
        crossPackReferences(violations);
        return violations;
    }

    /** Modules in default sound priority: packaged modules by mod ID, then the main mod, then the rest. */
    public List<String> soundPriorityOrder()
    {
        Comparator<String> byModId = Comparator.comparing(modIds::get);
        List<String> order = new ArrayList<>(packagedModules.stream().filter(module -> !MAIN.equals(module)).sorted(byModId).toList());
        if (modIds.containsKey(MAIN))
            order.add(MAIN);
        modIds.keySet().stream().filter(module -> !order.contains(module)).sorted(byModId).forEach(order::add);
        return order;
    }

    /** The copy that plays by default: the first module in sound priority, its shared tree before its packs. */
    public Occurrence defaultWinner(List<Occurrence> occurrences)
    {
        List<String> order = soundPriorityOrder();
        return occurrences.stream().min(Comparator.comparingInt((Occurrence occurrence) -> order.indexOf(occurrence.tree().module())).thenComparing(occurrence -> occurrence.tree().pack() != null))
            .orElseThrow();
    }

    public String modId(String module)
    {
        return modIds.getOrDefault(module, module);
    }

    /**
     * Every folder below src/ with resources is a module; one without resources but with an fmu-module.gradle
     * holds several modules, one per subdirectory with resources, that share one repository.
     */
    private static List<Path> moduleDirectories(Path src) throws IOException
    {
        List<Path> modules = new ArrayList<>();
        try (Stream<Path> sets = Files.list(src))
        {
            for (Path set : sets.filter(Files::isDirectory).sorted().toList())
            {
                if (Files.isDirectory(set.resolve("resources")) || !Files.isRegularFile(set.resolve("fmu-module.gradle")))
                {
                    modules.add(set);
                    continue;
                }
                try (Stream<Path> children = Files.list(set))
                {
                    children.filter(child -> Files.isDirectory(child.resolve("resources"))).sorted().forEach(modules::add);
                }
            }
        }
        return modules;
    }

    private void discover(Path repository) throws IOException
    {
        for (Path set : moduleDirectories(repository.resolve("src")))
        {
            String module = set.getFileName().toString();
            Path resources = set.resolve("resources");
            if (EXCLUDED_SOURCE_SETS.contains(module) || !Files.isDirectory(resources))
                continue;
            Path versionFolder = SourceTree.versionFolder(repository, set);
            Path descriptor = set.resolve("fmu-module.gradle");
            modIds.put(module, readModId(Files.isRegularFile(descriptor) ? descriptor : versionFolder.resolve("fmu-module.gradle"), module));
            if (Files.isDirectory(resources.resolve(ASSETS)))
                addTree(new Tree(module, null, resources.resolve(ASSETS)));
            Path versionAssets = versionFolder.resolve("resources").resolve(ASSETS);
            if (Files.isDirectory(versionAssets))
                addTree(new Tree(module, null, versionAssets));
            Path content = resources.resolve(CONTENT);
            if (Files.isDirectory(content))
                discoverPacks(module, content);
        }
    }

    private void discoverPacks(String module, Path content) throws IOException
    {
        packagedModules.add(module);
        try (Stream<Path> children = Files.list(content))
        {
            for (Path root : children.filter(Files::isDirectory).sorted().toList())
            {
                Pack pack = new Pack(module, root.getFileName().toString().toLowerCase(Locale.ROOT), root);
                packs.add(pack);
                if (Files.isDirectory(root.resolve(ASSETS)))
                    addTree(new Tree(module, pack.id(), root.resolve(ASSETS)));
            }
        }
    }

    private void addTree(Tree tree)
    {
        trees.add(tree);
        treeFiles.put(tree, new TreeSet<>());
    }

    private static String readModId(Path descriptor, String module) throws IOException
    {
        if (MAIN.equals(module))
            return MAIN_MOD_ID;
        if (!Files.isRegularFile(descriptor))
            return module;
        Matcher matcher = MOD_ID.matcher(Files.readString(descriptor));
        return matcher.find() ? matcher.group(1) : module;
    }

    private void read(Tree tree, Map<Item, List<Map.Entry<Tree, Path>>> files) throws IOException
    {
        try (Stream<Path> walk = regularFiles(tree.assets()))
        {
            for (Path file : walk.sorted().toList())
            {
                String relative = tree.assets().relativize(file).toString().replace('\\', '/');
                int slash = relative.indexOf('/');
                if (slash < 0)
                    continue;
                String path = relative.substring(slash + 1);
                // The game appends the sources of every pack's atlas definition, so differing copies never conflict.
                if (ATLAS.matcher(path).matches())
                    continue;
                if (path.equals(SOUNDS_JSON) || path.equals(SOUND_LENGTHS_JSON) || path.equals(MUZZLE_MEASUREMENTS_JSON) || LANG.matcher(path).matches())
                    readMerged(tree, file, relative, mergedEntries(path));
                else
                {
                    treeFiles.get(tree).add(relative);
                    files.computeIfAbsent(new Item(FILE, relative), ignored -> new ArrayList<>()).add(Map.entry(tree, file));
                }
            }
        }
    }

    /** The directory listing already tells files from folders; asking for each of the tens of thousands of files again is slow. */
    private static Stream<Path> regularFiles(Path folder) throws IOException
    {
        return Files.find(folder, Integer.MAX_VALUE, (path, attributes) -> attributes.isRegularFile());
    }

    /** The object holding the entries of a merged file, where they do not sit at its root. */
    @Nullable
    private static String mergedEntries(String path)
    {
        if (path.equals(SOUND_LENGTHS_JSON))
            return "sounds";
        return path.equals(MUZZLE_MEASUREMENTS_JSON) ? "packs" : null;
    }

    /**
     * Merged files contribute one item per key: every module may ship one, and the game reads them all.
     * Sound lengths are keyed below their {@code sounds} object, bundled muzzle measurements below {@code packs}.
     */
    private void readMerged(Tree tree, Path file, String kind, @Nullable String entriesObject)
    {
        JsonElement root;
        try
        {
            root = JsonParser.parseString(stripBom(Files.readString(file, StandardCharsets.UTF_8)));
        }
        catch (IOException | RuntimeException e)
        {
            problems.add("Could not read " + tree.label() + " " + kind + ": " + e.getMessage());
            return;
        }
        JsonElement entries = entriesObject != null && root.isJsonObject() ? root.getAsJsonObject().get(entriesObject) : root;
        if (entries == null || !entries.isJsonObject())
        {
            problems.add(tree.label() + " " + kind + " is not a JSON object");
            return;
        }
        for (Map.Entry<String, JsonElement> entry : entries.getAsJsonObject().entrySet())
            items.computeIfAbsent(new Item(kind, entry.getKey()), ignored -> new ArrayList<>()).add(new Occurrence(tree, canonical(entry.getValue()), 0));
    }

    /** Hashes only files that more than one tree ships, on several threads: thousands of textures have to be decoded. */
    private void hash(Map<Item, List<Map.Entry<Tree, Path>>> files) throws IOException
    {
        ExecutorService threads = Executors.newFixedThreadPool(Math.min(HASH_THREADS, Runtime.getRuntime().availableProcessors()));
        try
        {
            Map<Item, Future<List<Occurrence>>> hashes = new LinkedHashMap<>();
            for (Map.Entry<Item, List<Map.Entry<Tree, Path>>> item : files.entrySet())
            {
                if (item.getValue().size() > 1)
                    hashes.put(item.getKey(), threads.submit(() -> occurrences(item.getKey(), item.getValue())));
            }
            for (Map.Entry<Item, Future<List<Occurrence>>> hash : hashes.entrySet())
                items.put(hash.getKey(), hash.getValue().get());
        }
        catch (ExecutionException e)
        {
            throw new IOException("Could not hash the bundled assets", e.getCause());
        }
        catch (InterruptedException e)
        {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException("Interrupted while hashing the bundled assets");
        }
        finally
        {
            threads.shutdownNow();
        }
    }

    private static List<Occurrence> occurrences(Item item, List<Map.Entry<Tree, Path>> copies) throws IOException
    {
        List<Occurrence> occurrences = new ArrayList<>();
        for (Map.Entry<Tree, Path> copy : copies)
        {
            byte[] bytes = Files.readAllBytes(copy.getValue());
            occurrences.add(new Occurrence(copy.getKey(), HexFormat.of().formatHex(sha256().digest(bytes)), bytes.length));
        }
        boolean differs = occurrences.stream().map(Occurrence::value).distinct().count() > 1;
        return differs && item.name().endsWith(".png") ? pixelOccurrences(copies, occurrences) : occurrences;
    }

    /**
     * PNG copies whose bytes differ are compared by their pixels, as the game decodes them: a losslessly
     * recompressed copy is the same texture. A copy that cannot be decoded keeps its file digest.
     */
    private static List<Occurrence> pixelOccurrences(List<Map.Entry<Tree, Path>> copies, List<Occurrence> occurrences) throws IOException
    {
        List<Occurrence> result = new ArrayList<>();
        // Byte-identical copies are decoded once.
        Map<String, String> digests = new HashMap<>();
        for (int i = 0; i < copies.size(); i++)
        {
            Occurrence occurrence = occurrences.get(i);
            String value = digests.get(occurrence.value());
            if (value == null)
            {
                String pixels = pixelDigest(copies.get(i).getValue());
                value = pixels == null ? occurrence.value() : pixels;
                digests.put(occurrence.value(), value);
            }
            result.add(new Occurrence(occurrence.tree(), value, occurrence.size()));
        }
        return result;
    }

    /** The runtime's pixel signature, so the build check and the loader agree on which copies are the same. */
    @Nullable
    private static String pixelDigest(Path file) throws IOException
    {
        BufferedImage image = ImageIO.read(file.toFile());
        return image == null ? null : "pixels:" + PixelSignature.of(image);
    }

    private void compare()
    {
        for (Map.Entry<Item, List<Occurrence>> entry : items.entrySet())
        {
            List<Occurrence> occurrences = entry.getValue();
            if (occurrences.size() < 2)
                continue;
            Set<String> values = new HashSet<>();
            Map<String, Set<String>> moduleValues = new HashMap<>();
            for (Occurrence occurrence : occurrences)
            {
                values.add(occurrence.value());
                moduleValues.computeIfAbsent(occurrence.tree().module(), ignored -> new HashSet<>()).add(occurrence.value());
            }
            if (values.size() > 1)
            {
                boolean withinModule = moduleValues.values().stream().anyMatch(moduleValue -> moduleValue.size() > 1);
                differences.add(new Difference(entry.getKey(), List.copyOf(occurrences), entry.getKey().isSound() && !withinModule));
            }
            else if (entry.getKey().isFile() && moduleValues.size() > 1)
                duplicates.add(new Duplicate(entry.getKey(), List.copyOf(occurrences)));
        }
    }

    /**
     * Model and blockstate JSON and asset-naming definition lines may only use assets of the shared trees
     * and of their own pack. A reference to an asset that only other packs of the same module ship in their own
     * trees fails, since that module's shared folder is where it belongs. Packs of other modules are not checked:
     * an asset only they ship is one this pack is missing, whatever another module happens to provide.
     */
    private void crossPackReferences(List<String> violations) throws IOException
    {
        List<Tree> localTrees = trees.stream().filter(tree -> tree.pack() != null).toList();
        if (localTrees.isEmpty())
            return;
        Set<String> sharedFiles = new HashSet<>();
        Set<String> sharedNames = new HashSet<>();
        for (Tree tree : trees)
        {
            if (tree.pack() == null)
            {
                sharedFiles.addAll(treeFiles.get(tree));
                sharedNames.addAll(names(treeFiles.get(tree)));
            }
        }
        for (Tree tree : trees)
        {
            for (String file : treeFiles.get(tree))
            {
                if (!isModelJson(file))
                    continue;
                for (String reference : jsonReferences(tree.assets().resolve(file), tree, file, violations))
                {
                    if (sharedFiles.contains(reference) || tree.pack() != null && treeFiles.get(tree).contains(reference))
                        continue;
                    List<Tree> owners = localTrees.stream().filter(owner -> owner != tree && owner.module().equals(tree.module()) && treeFiles.get(owner).contains(reference)).toList();
                    if (!owners.isEmpty())
                        violations.add(tree.label() + " " + file + " refers to " + reference + ", which only " + treeLabels(owners) + " ship in their own assets; move it to shared assets");
                }
            }
        }
        for (Pack pack : packs)
            violations.addAll(definitionReferences(pack, localTrees, sharedNames));
    }

    private List<String> definitionReferences(Pack pack, List<Tree> localTrees, Set<String> sharedNames) throws IOException
    {
        Tree own = localTrees.stream().filter(tree -> tree.module().equals(pack.module()) && pack.id().equals(tree.pack())).findFirst().orElse(null);
        Set<String> ownNames = own == null ? Set.of() : names(treeFiles.get(own));
        Map<Tree, Set<String>> foreignNames = new LinkedHashMap<>();
        for (Tree tree : localTrees)
        {
            if (tree != own && tree.module().equals(pack.module()))
                foreignNames.put(tree, names(treeFiles.get(tree)));
        }
        List<String> violations = new ArrayList<>();
        try (Stream<Path> walk = regularFiles(pack.root()))
        {
            for (Path file : walk.filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".txt"))
                .filter(path -> !path.startsWith(pack.root().resolve(ASSETS)) && !path.startsWith(pack.root().resolve("data"))).sorted().toList())
            {
                List<String> lines = new String(Files.readAllBytes(file), StandardCharsets.UTF_8).lines().toList();
                for (int line = 0; line < lines.size(); line++)
                {
                    String[] tokens = WHITESPACE.split(lines.get(line).strip());
                    if (tokens.length < 2 || tokens[0].startsWith("//") || !ASSET_KEY.matcher(tokens[0].toLowerCase(Locale.ROOT)).find())
                        continue;
                    String key = tokens[0].toLowerCase(Locale.ROOT);
                    // Paintjob <icon> <texture> and AdvPaintjob <name> <icon> <texture> are followed by dye names and counts.
                    int first = "advpaintjob".equals(key) ? 2 : 1;
                    int last = switch (key)
                    {
                        case "paintjob" -> Math.min(2, tokens.length - 1);
                        case "advpaintjob" -> Math.min(3, tokens.length - 1);
                        default -> tokens.length - 1;
                    };
                    for (int i = first; i <= last; i++)
                    {
                        String name = assetName(tokens[i]);
                        if (name.isEmpty() || NO_ASSET.equals(name) || sharedNames.contains(name) || ownNames.contains(name))
                            continue;
                        List<Tree> owners = foreignNames.entrySet().stream().filter(entry -> entry.getValue().contains(name)).map(Map.Entry::getKey).toList();
                        if (!owners.isEmpty())
                            violations.add(pack.module() + "/" + pack.id() + " " + pack.root().relativize(file).toString().replace('\\', '/') + ":" + (line + 1) + " names '" + tokens[i]
                                + "', which only " + treeLabels(owners) + " ship in their own assets; move it to shared assets");
                    }
                }
            }
        }
        return violations;
    }

    private static List<String> jsonReferences(Path file, Tree tree, String relative, List<String> violations)
    {
        Set<String> references = new TreeSet<>();
        try
        {
            references(JsonParser.parseString(stripBom(Files.readString(file, StandardCharsets.UTF_8))), references);
        }
        catch (IOException | RuntimeException e)
        {
            violations.add("Could not read " + tree.label() + " " + relative + ": " + e.getMessage());
        }
        return List.copyOf(references);
    }

    private static void references(JsonElement element, Set<String> out)
    {
        if (element.isJsonArray())
        {
            for (JsonElement child : element.getAsJsonArray())
                references(child, out);
            return;
        }
        if (!element.isJsonObject())
            return;
        for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet())
        {
            JsonElement value = entry.getValue();
            if (entry.getKey().equals("textures") && value.isJsonObject())
            {
                for (Map.Entry<String, JsonElement> texture : value.getAsJsonObject().entrySet())
                {
                    if (texture.getValue().isJsonPrimitive())
                        reference(texture.getValue().getAsString(), "textures", ".png", out);
                }
            }
            else if ((entry.getKey().equals("parent") || entry.getKey().equals("model")) && value.isJsonPrimitive())
                reference(value.getAsString(), "models", ".json", out);
            else
                references(value, out);
        }
    }

    private static void reference(String raw, String folder, String extension, Set<String> out)
    {
        Matcher matcher = REFERENCE.matcher(raw);
        if (raw.startsWith("#") || raw.startsWith("builtin/") || !matcher.matches())
            return;
        out.add((matcher.group(1) == null ? "minecraft" : matcher.group(1)) + "/" + folder + "/" + matcher.group(2) + extension);
    }

    private static boolean isModelJson(String relative)
    {
        String[] parts = relative.split("/");
        return parts.length > 2 && relative.endsWith(".json") && (parts[1].equals("models") || parts[1].equals("blockstates"));
    }

    /** Names that definitions use for textures, sounds, OBJ models and animations: lower-case file stems. */
    private static Set<String> names(Set<String> files)
    {
        Set<String> names = new HashSet<>();
        for (String file : files)
        {
            String[] parts = file.split("/");
            if (parts.length > 2 && NAMED_FOLDERS.contains(parts[1]) && !(parts[1].equals("models") && file.endsWith(".json")))
                names.add(assetName(parts[parts.length - 1]));
        }
        return names;
    }

    private static String assetName(String token)
    {
        String name = token.toLowerCase(Locale.ROOT).replace("\"", "");
        name = name.substring(name.lastIndexOf('/') + 1);
        int dot = name.lastIndexOf('.');
        return dot > 0 && NAME_EXTENSIONS.contains(name.substring(dot + 1)) ? name.substring(0, dot) : name;
    }

    private static String canonical(JsonElement element)
    {
        return sorted(element).toString();
    }

    private static JsonElement sorted(JsonElement element)
    {
        if (element.isJsonArray())
        {
            JsonArray array = new JsonArray();
            element.getAsJsonArray().forEach(child -> array.add(sorted(child)));
            return array;
        }
        if (!element.isJsonObject())
            return element;
        JsonObject object = new JsonObject();
        new TreeMap<>(element.getAsJsonObject().asMap()).forEach((key, value) -> object.add(key, sorted(value)));
        return object;
    }

    private static String stripBom(String text)
    {
        return text.startsWith("﻿") ? text.substring(1) : text;
    }

    private static MessageDigest sha256()
    {
        try
        {
            return MessageDigest.getInstance("SHA-256");
        }
        catch (NoSuchAlgorithmException e)
        {
            throw new IllegalStateException(e);
        }
    }

    private static String labels(List<Occurrence> occurrences)
    {
        return treeLabels(occurrences.stream().map(Occurrence::tree).toList());
    }

    private static String treeLabels(List<Tree> trees)
    {
        return String.join(", ", trees.stream().map(Tree::label).distinct().toList());
    }
}
