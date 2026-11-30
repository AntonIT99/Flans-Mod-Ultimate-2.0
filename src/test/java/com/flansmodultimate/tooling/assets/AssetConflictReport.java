package com.flansmodultimate.tooling.assets;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Developer tooling behind {@code gradlew assetConflictReport}: writes what the bundled-asset collision test
 * lets through, namely sounds that differ between modules and files that several modules ship identically.
 * It never fails; the collision test enforces the rules.
 * <p>
 * Arguments: the repository root and the Markdown report file.
 */
public final class AssetConflictReport
{
    private AssetConflictReport()
    {}

    public static void main(String[] args) throws IOException
    {
        if (args.length != 2)
            throw new IllegalArgumentException("Usage: AssetConflictReport <repository> <report file>");
        BundledAssets assets = BundledAssets.scan(Path.of(args[0]));
        Path report = Path.of(args[1]);
        if (report.getParent() != null)
            Files.createDirectories(report.getParent());
        Files.writeString(report, write(assets));
        System.out.println("Wrote the bundled asset conflict report to " + report.toAbsolutePath());
    }

    static String write(BundledAssets assets) throws IOException
    {
        List<String> lines = new ArrayList<>();
        lines.add("# Bundled asset conflict report");
        lines.add("");
        lines.add("Scanned " + assets.getTrees().size() + " asset trees: " + String.join(", ", assets.getTrees().stream().map(BundledAssets.Tree::label).toList()) + ".");
        lines.add("Default sound priority, highest first: " + String.join(", ", assets.soundPriorityOrder().stream().map(assets::modId).toList()) + ".");

        List<String> violations = assets.violations();
        lines.add("");
        lines.add("## Conflicts the collision test rejects");
        lines.add("");
        if (violations.isEmpty())
            lines.add("None.");
        else
            violations.forEach(violation -> lines.add("- " + violation));

        List<BundledAssets.Difference> sounds = assets.getDifferences().stream().filter(BundledAssets.Difference::allowed).toList();
        lines.add("");
        lines.add("## Sounds that differ between modules");
        lines.add("");
        lines.add("Sound priority decides which copy plays. \"Plays by default\" assumes the default priority order above.");
        section(lines, assets, "Sound files", sounds.stream().filter(difference -> difference.item().isFile()).toList());
        section(lines, assets, "Sound events (sounds.json)", sounds.stream().filter(difference -> difference.item().kind().endsWith("/sounds.json")).toList());
        section(lines, assets, "Sound lengths (sound-lengths.json)", sounds.stream().filter(difference -> difference.item().kind().endsWith("/sound-lengths.json")).toList());

        List<BundledAssets.Duplicate> duplicates = assets.getDuplicates().stream().sorted(Comparator.comparing((BundledAssets.Duplicate duplicate) -> -wasted(duplicate))
            .thenComparing(duplicate -> duplicate.item().name())).toList();
        long wasted = duplicates.stream().mapToLong(AssetConflictReport::wasted).sum();
        lines.add("");
        lines.add("## Identical files shipped by several modules");
        lines.add("");
        lines.add(duplicates.size() + " files, " + megabytes(wasted) + " in extra copies. Candidates for cleanup; they cause no conflict.");
        if (!duplicates.isEmpty())
        {
            lines.add("");
            lines.add("| File | Modules | Extra copies |");
            lines.add("| --- | --- | --- |");
            for (BundledAssets.Duplicate duplicate : duplicates)
                lines.add("| `" + duplicate.item().name() + "` | " + labels(duplicate.occurrences()) + " | " + megabytes(wasted(duplicate)) + " |");
        }
        lines.add("");
        return String.join("\n", lines);
    }

    private static void section(List<String> lines, BundledAssets assets, String title, List<BundledAssets.Difference> differences)
    {
        lines.add("");
        lines.add("### " + title + " (" + differences.size() + ")");
        if (differences.isEmpty())
            return;
        lines.add("");
        lines.add("| Sound | Plays by default | Overridden |");
        lines.add("| --- | --- | --- |");
        for (BundledAssets.Difference difference : differences)
        {
            BundledAssets.Occurrence winner = assets.defaultWinner(difference.occurrences());
            List<BundledAssets.Occurrence> overridden = difference.occurrences().stream().filter(occurrence -> !occurrence.value().equals(winner.value())).toList();
            List<BundledAssets.Occurrence> same = difference.occurrences().stream().filter(occurrence -> occurrence.value().equals(winner.value())).toList();
            lines.add("| `" + difference.item().name() + "` | " + labels(same) + " | " + labels(overridden) + " |");
        }
    }

    /** Bytes of every copy after the first. */
    private static long wasted(BundledAssets.Duplicate duplicate)
    {
        return duplicate.occurrences().stream().mapToLong(BundledAssets.Occurrence::size).sum() - duplicate.occurrences().get(0).size();
    }

    private static String labels(List<BundledAssets.Occurrence> occurrences)
    {
        return String.join(", ", occurrences.stream().map(occurrence -> occurrence.tree().label()).distinct().toList());
    }

    private static String megabytes(long bytes)
    {
        return String.format(Locale.ROOT, "%.2f MB", bytes / (1024.0 * 1024.0));
    }
}
