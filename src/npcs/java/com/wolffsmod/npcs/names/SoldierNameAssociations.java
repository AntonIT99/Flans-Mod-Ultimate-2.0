package com.wolffsmod.npcs.names;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.wolffsmod.npcs.NpcsMod;
import com.wolffsmod.npcs.platform.NpcPlatform;
import com.wolffsmod.npcs.soldier.ContentNames;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;
import java.util.function.UnaryOperator;

/** Server-owned shortname associations, read at server startup from config/wolffsmodnpcs/soldier-names.json. */
public record SoldierNameAssociations(Map<String, String> teams, Map<String, String> classes, Map<String, String> teamGenders, Map<String, String> classGenders)
{
    private static final String DEFAULTS = "/data/wolffsmodnpcs/soldier-names.json";
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static SoldierNameAssociations current = new SoldierNameAssociations(Map.of(), Map.of());

    public SoldierNameAssociations(Map<String, String> teams, Map<String, String> classes)
    {
        this(teams, classes, Map.of(), Map.of());
    }

    public SoldierNameAssociations
    {
        teams = validate(teams);
        classes = validate(classes);
        teamGenders = validateGenders(teamGenders);
        classGenders = validateGenders(classGenders);
    }

    private static Map<String, String> validateGenders(Map<String, String> entries)
    {
        if (entries == null)
            return Map.of();
        entries.forEach((id, gender) ->
        {
            if (id.isBlank() || !id.equals(id.strip()) || gender == null || !List.of("male", "female", "mixed").contains(gender))
                throw new IllegalArgumentException("Invalid soldier name gender: " + id + " -> " + gender);
        });
        return normalize(entries);
    }

    /** Flan normalizes loaded shortnames to lowercase, while legacy source definitions often use mixed case. */
    private static Map<String, String> normalize(Map<String, String> entries)
    {
        Map<String, String> normalized = new HashMap<>();
        entries.forEach((id, value) ->
        {
            if (normalized.putIfAbsent(id.toLowerCase(Locale.ROOT), value) != null)
                throw new IllegalArgumentException("Duplicate soldier name association ID ignoring case: " + id);
        });
        return Map.copyOf(normalized);
    }

    /** Class gender overrides team gender independently of list inheritance; omitted values default to male. */
    public int gender(String team, String playerClass)
    {
        return switch (ContentNames.find(classGenders, playerClass, ContentNames::playerClass).or(() -> ContentNames.find(teamGenders, team, ContentNames::baseTeam)).orElse("male"))
        {
            case "female" -> 2;
            case "mixed" -> 0;
            default -> 1;
        };
    }

    private static Map<String, String> validate(Map<String, String> entries)
    {
        if (entries == null)
            return Map.of();
        entries.forEach((id, list) ->
        {
            if (id.isBlank() || !id.equals(id.strip()) || list == null || !list.isEmpty() && !SoldierNames.acceptsAssociation(list))
                throw new IllegalArgumentException("Invalid soldier name association: " + id + " -> " + list);
        });
        return normalize(entries);
    }

    /** A class entry wins even when empty; an empty entry disables inherited naming. IDs match without case sensitivity. */
    public OptionalInt find(String team, String playerClass)
    {
        String list = ContentNames.find(classes, playerClass, ContentNames::playerClass).or(() -> ContentNames.find(teams, team, ContentNames::baseTeam)).orElse("");
        return list.isEmpty() ? OptionalInt.empty() : OptionalInt.of(SoldierNames.generatorId(list));
    }

    public static SoldierNameAssociations current()
    {
        return current;
    }

    /** Reloaded for each integrated or dedicated server; malformed user data disables automatic naming and stays intact. */
    public static void load()
    {
        Path file = NpcPlatform.configDir().resolve(NpcsMod.MOD_ID).resolve("soldier-names.json");
        current = new SoldierNameAssociations(Map.of(), Map.of());
        try
        {
            current = read(file);
        }
        catch (IOException | RuntimeException exception)
        {
            NpcsMod.log.error("Cannot load soldier name associations from {}; automatic class naming is disabled", file, exception);
        }
    }

    /** Reads the file, created from the bundled defaults when missing, and adds the defaults it has no entry for yet. */
    static SoldierNameAssociations read(Path file) throws IOException
    {
        String defaults = defaults();
        if (!Files.exists(file))
        {
            Files.createDirectories(file.getParent());
            Files.writeString(file, defaults, StandardCharsets.UTF_8);
        }
        String text = Files.readString(file, StandardCharsets.UTF_8);
        SoldierNameAssociations configured = parse(text);
        JsonObject root = JSON.fromJson(text, JsonObject.class);
        if (!addMissing(root, JSON.fromJson(defaults, JsonObject.class), configured))
            return configured;
        String completed = JSON.toJson(root) + "\n";
        SoldierNameAssociations result = parse(completed);
        save(file, completed);
        return result;
    }

    private static String defaults() throws IOException
    {
        try (var stream = SoldierNameAssociations.class.getResourceAsStream(DEFAULTS))
        {
            if (stream == null)
                throw new IOException("Missing bundled soldier name associations: " + DEFAULTS);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static SoldierNameAssociations parse(String text)
    {
        SoldierNameAssociations result = JSON.fromJson(text, SoldierNameAssociations.class);
        if (result == null)
            throw new IllegalArgumentException("Soldier name associations must be a JSON object");
        return result;
    }

    private static boolean addMissing(JsonObject root, JsonObject defaults, SoldierNameAssociations configured)
    {
        boolean changed = addMissing(root, defaults, "teams", configured.teams, ContentNames::baseTeam);
        changed |= addMissing(root, defaults, "teamGenders", configured.teamGenders, ContentNames::baseTeam);
        changed |= addMissing(root, defaults, "classes", configured.classes, ContentNames::playerClass);
        changed |= addMissing(root, defaults, "classGenders", configured.classGenders, ContentNames::playerClass);
        return changed;
    }

    /** An entry under an old name of a team or class counts, as {@link #find} uses it; the new name would take precedence over it. */
    private static boolean addMissing(JsonObject root, JsonObject defaults, String section, Map<String, String> configured, UnaryOperator<String> currentName)
    {
        if (!(defaults.get(section) instanceof JsonObject entries))
            return false;
        JsonObject target = root.get(section) instanceof JsonObject existing ? existing : new JsonObject();
        boolean changed = false;
        for (Map.Entry<String, JsonElement> entry : entries.entrySet())
        {
            if (ContentNames.find(configured, entry.getKey(), currentName).isEmpty())
            {
                target.add(entry.getKey(), entry.getValue());
                changed = true;
            }
        }
        if (changed)
            root.add(section, target);
        return changed;
    }

    /** Keeps the previous file as a backup. The completed associations apply even if they cannot be written. */
    private static void save(Path file, String text)
    {
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        try
        {
            Files.writeString(temporary, text, StandardCharsets.UTF_8);
            Files.copy(file, file.resolveSibling(file.getFileName() + ".bak"), StandardCopyOption.REPLACE_EXISTING);
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            NpcsMod.log.info("Added new default entries to {}", file);
        }
        catch (IOException exception)
        {
            NpcsMod.log.warn("Cannot add new default entries to {}", file, exception);
        }
    }
}
