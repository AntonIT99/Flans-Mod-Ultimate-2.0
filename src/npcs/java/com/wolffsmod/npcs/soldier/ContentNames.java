package com.wolffsmod.npcs.soldier;

import com.flansmodultimate.api.FlansModApi;
import com.flansmodultimate.api.content.IContentType;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

/**
 * Brings the team and class names of saved settings up to date. A content pack may merge several definitions into one
 * with a choice of uniforms; the names of the old ones still resolve, but settings are compared and edited by the
 * current ones. A name that resolves to nothing, as while its pack is missing, stays as it is.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ContentNames
{
    /** @return the team's current short name, with the uniform set an old name stood for */
    public static String team(String name)
    {
        return name.isEmpty() ? name : FlansModApi.getTeam(name).map(IContentType::getShortName).orElse(name);
    }

    /** @return the team's current short name, without a uniform set */
    public static String baseTeam(String name)
    {
        return name.isEmpty() ? name : FlansModApi.getTeam(name).map(team -> team.getBase().getShortName()).orElse(name);
    }

    /** @return the class's current short name, without a uniform */
    public static String playerClass(String name)
    {
        return name.isEmpty() ? name : FlansModApi.getPlayerClass(name).map(IContentType::getShortName).orElse(name);
    }

    /**
     * Finds an entry by its name, or by the name of a definition merged into the one asked for since the entry was written.
     *
     * @param entries
     *            the entries by their names in lower case
     * @param currentName
     *            gives the current name for the name of an entry
     */
    public static Optional<String> find(Map<String, String> entries, String id, UnaryOperator<String> currentName)
    {
        String name = id.toLowerCase(Locale.ROOT);
        return Optional.ofNullable(entries.get(name)).or(() -> entries.keySet().stream().sorted().filter(old -> currentName.apply(old).equalsIgnoreCase(name)).findFirst().map(entries::get));
    }

    /** @return a pipe-separated list of classes under their current names, each named once */
    public static String playerClasses(String names)
    {
        return Arrays.stream(names.split("\\|")).map(String::strip).map(ContentNames::playerClass).filter(name -> !name.isEmpty()).distinct().collect(Collectors.joining("|"));
    }
}
