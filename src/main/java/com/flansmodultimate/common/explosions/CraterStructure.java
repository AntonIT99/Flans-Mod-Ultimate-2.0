package com.flansmodultimate.common.explosions;

import com.flansmodultimate.common.entity.geometry.EmplacementFrame;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;

import java.util.Collection;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * A moving block structure within reach of a crater. Its blocks keep their own grid addresses,
 * {@code frame} places that grid in the world and {@code bounds} limits the addresses it owns.
 *
 * @param push receives the detonation point in the structure's grid and the blocks about to break
 */
public record CraterStructure(EmplacementFrame frame, BoundingBox bounds, BiConsumer<Vec3, Collection<BlockPos>> push)
{
    @FunctionalInterface
    public interface Lookup
    {
        List<CraterStructure> near(ServerLevel level, Vec3 center, float radius);
    }

    /** Whether a world point lies in a block this structure owns; {@code out} then holds that block. */
    boolean locate(double x, double y, double z, BlockPos.MutableBlockPos out)
    {
        Vec3 local = frame.localPosition(new Vec3(x, y, z));
        out.set(local.x, local.y, local.z);
        return bounds.isInside(out);
    }
}
