package com.flansmodultimate.common.entity.geometry;

import lombok.Setter;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.function.BiFunction;

/** Coordinates of the blocks supporting a stationary emplacement. Ordinary terrain uses the identity frame. */
public interface EmplacementFrame
{
    EmplacementFrame TERRAIN = new EmplacementFrame() {};

    final class Lookup
    {
        @Setter
        private static BiFunction<Level, BlockPos, EmplacementFrame> resolver = (level, pos) -> TERRAIN;

        @Setter
        private static BiFunction<LivingEntity, Vec3, Vec3> releaseVelocity = (entity, point) -> Vec3.ZERO;

        private Lookup() {}
    }

    static EmplacementFrame at(Level level, BlockPos pos)
    {
        return Lookup.resolver.apply(level, pos);
    }

    /** Where a point stands in the world when it is given in the grid of the block it lies in, as a block on a moving structure is. */
    static Vec3 worldPoint(Level level, Vec3 point)
    {
        return at(level, BlockPos.containing(point)).worldPosition(point);
    }

    static Vec3 releaseVelocity(LivingEntity thrower, Vec3 point)
    {
        return Lookup.releaseVelocity.apply(thrower, point);
    }

    @Nullable
    default Vec3 deckExit(LivingEntity passenger, Vec3 column, BlockPos support) { return null; }

    default java.util.UUID deckId() { return null; }

    default Vec3 worldPosition(Vec3 local) { return local; }
    default Vec3 localPosition(Vec3 world) { return world; }
    default Vec3 worldDirection(Vec3 local) { return local; }
    default Vec3 localDirection(Vec3 world) { return world; }
}
