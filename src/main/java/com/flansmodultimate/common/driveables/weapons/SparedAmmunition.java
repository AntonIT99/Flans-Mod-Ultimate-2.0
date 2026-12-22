package com.flansmodultimate.common.driveables.weapons;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/**
 * Who fires a driveable's weapons without using their ammunition up: a player in creative mode, and whoever a rule an
 * addon registered names. The rounds still have to be loaded; they are only not taken off the stack. Server thread.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SparedAmmunition
{
    private static final List<Predicate<LivingEntity>> RULES = new CopyOnWriteArrayList<>();

    /** While the mod loads. */
    public static void register(Predicate<LivingEntity> rule)
    {
        RULES.add(rule);
    }

    /** @return whether rounds fired for this user stay in the driveable; false for nobody */
    public static boolean spares(@Nullable Entity user)
    {
        if (user instanceof Player player && player.getAbilities().instabuild)
            return true;
        if (!(user instanceof LivingEntity living))
            return false;
        for (Predicate<LivingEntity> rule : RULES)
        {
            if (rule.test(living))
                return true;
        }
        return false;
    }
}
