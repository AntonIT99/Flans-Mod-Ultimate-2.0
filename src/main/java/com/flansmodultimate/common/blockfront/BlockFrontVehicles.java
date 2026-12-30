package com.flansmodultimate.common.blockfront;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;
import java.util.function.Function;

/**
 * Lets Flan's weapons reach the vehicles of BlockFront. These ignore ordinary damage and keep a health of their own,
 * which only that mod's own damage method lowers.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class BlockFrontVehicles
{
    /** Whether the entity is such a vehicle and can be damaged; false with any release the hooks were not made for. */
    public static boolean isVehicle(@Nullable Entity entity)
    {
        return BlockFrontHooks.isVehicle(entity);
    }

    /** @return the full health of the vehicle, or 0 when it is unknown */
    public static float maxHealth(Entity vehicle)
    {
        float health = ask(hooks -> hooks.maxHealth(vehicle)).orElse(0F);
        return Float.isFinite(health) ? Math.max(0F, health) : 0F;
    }

    /** @return where the segment first meets the vehicle: its precise shape where that mod has one, else its bounding box */
    public static Optional<Vec3> trace(Entity vehicle, Vec3 from, Vec3 to)
    {
        BlockFrontHooks hooks = BlockFrontHooks.get().orElse(null);
        if (hooks == null || !hooks.hasShape())
            return vehicle.getBoundingBox().clip(from, to);
        return ask(known -> known.trace(vehicle, from, to));
    }

    /** @return whether the vehicle took the damage, which is on the scale of its own health */
    public static boolean hurt(Entity vehicle, @Nullable Entity attacker, float damage)
    {
        if (vehicle.level().isClientSide || damage <= 0F || !Float.isFinite(damage))
            return false;
        return ask(hooks ->
        {
            hooks.damage(vehicle, attacker instanceof Player player ? player : null, damage);
            return true;
        }).orElse(false);
    }

    /** Asks the hooks, and switches them off when they fail. */
    static <T> Optional<T> ask(Function<BlockFrontHooks, T> question)
    {
        try
        {
            return BlockFrontHooks.get().map(question);
        }
        catch (BlockFrontHooks.HookException e)
        {
            BlockFrontHooks.disable(e);
            return Optional.empty();
        }
    }
}
