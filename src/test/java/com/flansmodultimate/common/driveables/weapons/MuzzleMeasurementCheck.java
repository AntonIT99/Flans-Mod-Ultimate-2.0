package com.flansmodultimate.common.driveables.weapons;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Build tooling: fails a build whose bundled muzzle measurements no longer match the code that
 * measured them, before the content-pack jars are packaged.
 *
 * <p>
 * Run by {@code checkMuzzleMeasurements}, which every content-pack jar depends on. A module that
 * ships no measurements yet passes; one whose file was written by other measuring code the mod does not
 * confirm it for, or in an older format, fails and asks for {@code gradlew exportMuzzleMeasurements}. Definitions and model
 * sources are not checked here, because reading them needs the content loader: the game checks
 * those itself and measures again what has moved on, which costs time but is never wrong.
 * </p>
 *
 * <p>
 * Arguments: a module name and its resources directory, repeated.
 * </p>
 */
public final class MuzzleMeasurementCheck
{
    private static final String ASSETS = "assets/flansmod";

    private MuzzleMeasurementCheck()
    {}

    public static void main(String[] args) throws IOException
    {
        if (args.length == 0 || args.length % 2 != 0)
            throw new IllegalArgumentException("Usage: MuzzleMeasurementCheck <module> <resources directory> [<module> <resources directory>...]");
        Map<String, String> codeInputs = MuzzleMeasurementCache.codeInputs();
        MuzzleMeasurementConfirmations confirmations = MuzzleMeasurementConfirmations.shipped();
        List<String> stale = new ArrayList<>();
        int checked = 0;
        for (int index = 0; index < args.length; index += 2)
        {
            Path file = Paths.get(args[index + 1]).resolve(ASSETS).resolve(BundledMuzzleMeasurements.FILE_NAME);
            List<String> reasons = BundledMuzzleMeasurements.staleReasons(file, codeInputs, confirmations);
            for (String reason : reasons)
                stale.add(args[index] + ": " + reason);
            checked += reasons.isEmpty() ? 1 : 0;
        }
        if (stale.isEmpty())
        {
            System.out.printf("Checked the bundled muzzle measurements of %d module(s).%n", checked);
            return;
        }
        throw new IllegalStateException("The bundled muzzle measurements are out of date, so a first launch would measure every model again:"
            + System.lineSeparator() + "  " + String.join(System.lineSeparator() + "  ", stale)
            + System.lineSeparator() + "Run 'gradlew exportMuzzleMeasurements' to measure them once and store them again.");
    }
}
