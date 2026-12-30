package com.flansmodultimate.client.tutorial;

import com.flansmodultimate.util.FlansLog;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** The file with the hints the player has seen, one per line. It belongs to the game, not to a world, so nobody is taught twice. */
public record TutorialProgress(Path file)
{
    public Set<TutorialHint> load()
    {
        Set<TutorialHint> seen = EnumSet.noneOf(TutorialHint.class);
        if (!Files.isRegularFile(file))
            return seen;
        try
        {
            List<String> lines = Files.readAllLines(file).stream().map(String::trim).toList();
            Arrays.stream(TutorialHint.values()).filter(hint -> lines.contains(hint.id())).forEach(seen::add);
        }
        catch (IOException e)
        {
            FlansLog.log.warn("Could not read the tutorial hints already seen from {}: {}", file, e.toString());
        }
        return seen;
    }

    public void save(Set<TutorialHint> seen)
    {
        try
        {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Files.write(file, seen.stream().sorted().map(TutorialHint::id).toList());
        }
        catch (IOException e)
        {
            FlansLog.log.warn("Could not save the tutorial hints already seen to {}: {}", file, e.toString());
        }
    }
}
