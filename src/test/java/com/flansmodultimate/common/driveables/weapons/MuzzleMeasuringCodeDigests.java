package com.flansmodultimate.common.driveables.weapons;

import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Build tooling: records the digests of the compiled measuring code for the finished jar, whose own class files
 * may be remapped. Run by {@code generateMuzzleMeasuringCode} with the output file as its argument.
 */
public final class MuzzleMeasuringCodeDigests
{
    private MuzzleMeasuringCodeDigests()
    {}

    public static void main(String[] args) throws IOException
    {
        if (args.length != 1)
            throw new IllegalArgumentException("Usage: MuzzleMeasuringCodeDigests <output file>");
        Path file = Paths.get(args[0]);
        Files.createDirectories(file.getParent());
        Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(MuzzleMeasurementCache.compiledCodeInputs()), StandardCharsets.UTF_8);
    }
}
