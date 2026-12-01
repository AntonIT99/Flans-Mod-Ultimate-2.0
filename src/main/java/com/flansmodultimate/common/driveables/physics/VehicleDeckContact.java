package com.flansmodultimate.common.driveables.physics;

import com.flansmodultimate.common.entity.Driveable;
import lombok.Getter;
import lombok.Setter;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import net.minecraft.world.phys.Vec3;

import java.util.function.BiConsumer;
import java.util.function.BiFunction;

/** Transfers supporting wheel contact to an optional moving-block physics provider. */
public final class VehicleDeckContact
{
    @Setter
    private static BiConsumer<Driveable, BlockPos> resolver = (vehicle, support) -> {};

    @Setter
    private static BiFunction<Driveable, BlockPos, Vec3> releaseMotion = (driveable, support) -> Vec3.ZERO;

    /** Weight of a driveable resting on the deck block, once per server tick. */
    @Setter
    private static BiConsumer<Driveable, BlockPos> load = (vehicle, support) -> {};

    /** Momentum a driveable gives up to the hull it ran into. */
    @Setter
    private static BiConsumer<Driveable, Strike> strikeReaction = (vehicle, strike) -> {};

    @FunctionalInterface
    public interface Touchdown
    {
        void land(Driveable vehicle, BlockPos support, Vec3 velocity);
    }

    /** A driveable whose wheels have just found a deck, with its velocity in blocks per tick. */
    @Setter
    private static Touchdown touchdown = (vehicle, support, velocity) -> {};

    @FunctionalInterface
    public interface Brace
    {
        void push(Driveable vehicle, BlockPos support, Vec3 velocityChange);
    }

    /** A deck device changed a driveable's velocity by this much, in blocks per tick; the deck takes the reaction. */
    @Setter
    private static Brace brace = (vehicle, support, velocityChange) -> {};

    /** {@code face} is the struck side of {@code block} in the hull's own grid; {@code closingSpeed} is in blocks per tick along it. */
    public record Strike(BlockPos block, Direction face, Vec3 worldPoint, double fraction, double closingSpeed) {}

    @FunctionalInterface
    public interface HullClipper
    {
        Strike clip(Driveable vehicle, Vec3 previous, Vec3 current, Vec3 motion);
    }

    @Setter
    @Getter
    private static HullClipper hullClipper;

    public static Vec3 release(Driveable driveable, BlockPos support)
    {
        return releaseMotion.apply(driveable, support);
    }

    private VehicleDeckContact() {}

    public static void apply(Driveable vehicle, BlockPos support)
    {
        resolver.accept(vehicle, support);
    }

    public static void load(Driveable vehicle, BlockPos support)
    {
        load.accept(vehicle, support);
    }

    public static void touchdown(Driveable vehicle, BlockPos support, Vec3 velocity)
    {
        touchdown.land(vehicle, support, velocity);
    }

    public static void brace(Driveable vehicle, BlockPos support, Vec3 velocityChange)
    {
        brace.push(vehicle, support, velocityChange);
    }

    public static void react(Driveable vehicle, Strike strike)
    {
        strikeReaction.accept(vehicle, strike);
    }
}
