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
 * addon registered names. The rounds still have to be loaded; they are only not taken off the stack. Whoever a rule for
 * issued rounds names also fires an empty weapon, with its default round. Server thread.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SparedAmmunition
{
    private static final List<Predicate<LivingEntity>> RULES = new CopyOnWriteArrayList<>();
    private static final List<Predicate<LivingEntity>> ISSUE_RULES = new CopyOnWriteArrayList<>();

    /** While the mod loads. */
    public static void register(Predicate<LivingEntity> rule)
    {
        RULES.add(rule);
    }

    /** While the mod loads. */
    public static void registerIssue(Predicate<LivingEntity> rule)
    {
        ISSUE_RULES.add(rule);
    }

    /** @return whether rounds fired for this user stay in the driveable; false for nobody */
    public static boolean spares(@Nullable Entity user)
    {
        if (user instanceof Player player && player.getAbilities().instabuild)
            return true;
        return matches(RULES, user) || issues(user);
    }

    /** @return whether an empty weapon fires its default round for this user, who then uses no ammunition up either; false for nobody */
    public static boolean issues(@Nullable Entity user)
    {
        return matches(ISSUE_RULES, user);
    }

    private static boolean matches(List<Predicate<LivingEntity>> rules, @Nullable Entity user)
    {
        if (!(user instanceof LivingEntity living))
            return false;
        for (Predicate<LivingEntity> rule : rules)
        {
            if (rule.test(living))
                return true;
        }
        return false;
    }
}
