package com.flansmodultimate;

import com.flansmodultimate.common.driveables.physics.VehicleDeckContact;
import com.flansmodultimate.common.entity.geometry.EmplacementFrame;
import com.flansmodultimate.common.explosions.ExplosionCrater;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The shared code asks loader-neutral hooks about moving structures. Only the optional Sable module may install anything
 * behind them, so a version without that module treats every block as ordinary terrain.
 */
class MovingStructureHooksTest
{
    private static final List<Path> SHARED_ROOTS = Stream.of("src/main/java", "src/npcs/java").flatMap(root -> SourceTree.roots(root).stream()).toList();
    private static final Pattern INSTALLATION = Pattern
        .compile("\\b(?:VehicleDeckContact|Raytracer|ExplosionCrater|MovingBlockImpulse|EmplacementFrame\\s*\\.\\s*Lookup)\\s*(?:\\.|::)\\s*set[A-Z]\\w*");

    @BeforeAll
    static void initializeMinecraft() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void sharedCodeInstallsNothingBehindTheHooks() throws IOException
    {
        assertTrue(INSTALLATION.matcher("EmplacementFrame.Lookup.setResolver(SableEmplacementFrame::at);").find());
        assertTrue(INSTALLATION.matcher("Raytracer.setMovingBlockClipper(SableShotClipper::nearest);").find());
        List<String> installations = new ArrayList<>();
        for (Path root : SHARED_ROOTS)
        {
            assertTrue(Files.isDirectory(root), root + " is missing");
            try (Stream<Path> files = Files.walk(root))
            {
                for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList())
                {
                    if (INSTALLATION.matcher(Files.readString(file)).find())
                        installations.add(file.toString());
                }
            }
        }
        assertEquals(List.of(), installations);
    }

    @Test
    void withoutTheSableModuleEveryBlockIsOrdinaryTerrain()
    {
        // The defaults never look at the level.
        EmplacementFrame frame = EmplacementFrame.at(null, BlockPos.ZERO);

        assertSame(EmplacementFrame.TERRAIN, frame);
        assertNull(frame.deckId());
        assertNull(VehicleDeckContact.getHullClipper());
        assertFalse(ExplosionCrater.structuresNear(null, Vec3.ZERO, 8F).iterator().hasNext());
    }
}
