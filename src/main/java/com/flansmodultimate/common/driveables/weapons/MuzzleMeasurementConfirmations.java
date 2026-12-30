package com.flansmodultimate.common.driveables.weapons;

import com.flansmodultimate.util.FlansLog;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * What the mod knows about measurements content packs already ship: that they still hold for the
 * current measuring code, categories and definitions, although they were recorded with others.
 *
 * <p>
 * Most changes of those inputs move no muzzle. Recording them in the pack would change, and so
 * release, a pack whose measurements are the same, so the mod keeps them instead. A confirmation
 * names one exact shipped entry by its digest and lists the inputs it was measured again with. It
 * replaces the recorded inputs of that entry and is verified just as strictly.
 * </p>
 */
final class MuzzleMeasurementConfirmations
{
    /** Name of the file, in the assets of the mod. */
    static final String FILE_NAME = "muzzle-confirmations.json";
    private static final String RESOURCE = "/assets/flansmodultimate/" + FILE_NAME;
    /** Raised whenever what is recorded, or how an entry is digested, changes. */
    private static final int FORMAT_VERSION = 1;
    private static final Gson GSON = new GsonBuilder().create();
    private static final Gson PRETTY_GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    /** The shipped entry by digest, and what its results were measured again with, beside the shared inputs. */
    private record Confirmation(String entry, Map<String, String> inputs, String trees)
    {}

    private record Stored(int version, Map<String, String> inputs, Map<String, Confirmation> packs)
    {}

    /** Inputs every confirmation of a run has in common. */
    private final Map<String, String> sharedInputs = new TreeMap<>();
    private final Map<String, Confirmation> packs = new TreeMap<>();

    /** The confirmations this mod ships; none when they are missing or unreadable, which only costs time. */
    static MuzzleMeasurementConfirmations shipped()
    {
        try (InputStream in = MuzzleMeasurementConfirmations.class.getResourceAsStream(RESOURCE))
        {
            if (in == null)
                return new MuzzleMeasurementConfirmations();
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8))
            {
                return read(reader);
            }
        }
        catch (IOException | RuntimeException e)
        {
            FlansLog.log.warn("Could not read the muzzle measurement confirmations: {}", e.toString());
            return new MuzzleMeasurementConfirmations();
        }
    }

    static MuzzleMeasurementConfirmations read(Reader reader)
    {
        MuzzleMeasurementConfirmations result = new MuzzleMeasurementConfirmations();
        Stored stored = GSON.fromJson(reader, Stored.class);
        if (stored == null || stored.version() != FORMAT_VERSION || stored.inputs() == null || stored.packs() == null)
            return result;
        result.sharedInputs.putAll(stored.inputs());
        stored.packs().forEach((name, confirmation) ->
        {
            if (confirmation != null && confirmation.entry() != null && confirmation.inputs() != null && confirmation.trees() != null)
                result.packs.put(name, confirmation);
        });
        return result;
    }

    /** These confirmations except the ones of the given packs, which are measured again. */
    MuzzleMeasurementConfirmations without(Set<String> measuredPacks)
    {
        MuzzleMeasurementConfirmations result = new MuzzleMeasurementConfirmations();
        result.packs.putAll(packs);
        result.packs.keySet().removeAll(measuredPacks);
        if (!result.packs.isEmpty())
            result.sharedInputs.putAll(sharedInputs);
        return result;
    }

    /**
     * Confirms {@code shipped} for the given inputs of a run that measured the same results.
     *
     * @return false when the confirmed packs share other inputs, which this run did not measure them with
     */
    boolean add(String pack, BundledMuzzleMeasurements.Bundle shipped, Map<String, String> inputs, String trees)
    {
        Map<String, String> own = new TreeMap<>();
        Map<String, String> shared = new TreeMap<>();
        inputs.forEach((key, value) -> (BundledMuzzleMeasurements.isShared(key) ? shared : own).put(key, value));
        if (!packs.isEmpty() && !shared.equals(sharedInputs))
            return false;
        sharedInputs.putAll(shared);
        packs.put(pack, new Confirmation(digest(shipped), own, trees));
        return true;
    }

    /** {@code shipped} with the inputs it is confirmed for, or null when the mod does not know this exact entry. */
    @Nullable
    BundledMuzzleMeasurements.Bundle confirmed(String pack, BundledMuzzleMeasurements.Bundle shipped)
    {
        Confirmation confirmation = packs.get(pack);
        if (confirmation == null || !confirmation.entry().equals(digest(shipped)))
            return null;
        Map<String, String> inputs = new TreeMap<>(sharedInputs);
        inputs.putAll(confirmation.inputs());
        return new BundledMuzzleMeasurements.Bundle(inputs, confirmation.trees(), shipped.results());
    }

    String toJson()
    {
        return PRETTY_GSON.toJson(new Stored(FORMAT_VERSION, sharedInputs, packs)) + "\n";
    }

    private static String digest(BundledMuzzleMeasurements.Bundle shipped)
    {
        MessageDigest digest = MuzzleMeasurementCache.newDigest();
        MuzzleMeasurementCache.update(digest, GSON.toJson(shipped));
        return MuzzleMeasurementCache.hex(digest);
    }
}
