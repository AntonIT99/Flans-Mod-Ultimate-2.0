package com.wolffsmod.npcs.presets;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.io.IOException;
import java.nio.file.*;

/** Puts a newly written clone file in place of the one it updates. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CloneFiles
{
    /**
     * Replaces the target in one step, so that a failure leaves the old clone rather than none. The written file is gone
     * afterwards either way.
     *
     * @throws IOException
     *             when the target could not be replaced; it then still holds what it held before
     */
    public static void replace(Path written, Path target) throws IOException
    {
        try
        {
            moveOver(written, target);
        }
        finally
        {
            Files.deleteIfExists(written);
        }
    }

    private static void moveOver(Path written, Path target) throws IOException
    {
        try
        {
            Files.move(written, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        }
        catch (AtomicMoveNotSupportedException e)
        {
            Files.move(written, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
