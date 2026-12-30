package com.flansmodultimate.common.entity;

import com.flansmodultimate.api.driveables.DriveableUse;
import com.flansmodultimate.api.driveables.DriveableUseRule;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/** What other mods say about who uses a driveable, and about how long an unused one stays. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DriveableUseRules
{
    private static final List<DriveableUseRule> RULES = new CopyOnWriteArrayList<>();
    private static final List<Predicate<Entity>> KEPT = new CopyOnWriteArrayList<>();
    private static final List<BiConsumer<Entity, Player>> PICKED_UP = new CopyOnWriteArrayList<>();

    public static void add(DriveableUseRule rule)
    {
        RULES.add(rule);
    }

    /** @param rule accepts the driveables that are not removed when nobody has used them for a while */
    public static void keepUnused(Predicate<Entity> rule)
    {
        KEPT.add(rule);
    }

    /** @param listener told of each driveable a player picked up, before it leaves the world */
    public static void onPickedUp(BiConsumer<Entity, Player> listener)
    {
        PICKED_UP.add(listener);
    }

    static DriveableUseRule.Answer ask(Driveable driveable, Player player, DriveableUse use)
    {
        return decide(RULES, driveable, player, use);
    }

    static DriveableUseRule.Answer decide(List<DriveableUseRule> rules, Entity driveable, Player player, DriveableUse use)
    {
        DriveableUseRule.Answer answer = DriveableUseRule.Answer.UNDECIDED;
        for (DriveableUseRule rule : rules)
        {
            DriveableUseRule.Answer next = rule.ask(driveable, player, use);
            if (next == DriveableUseRule.Answer.DENY)
                return next;
            if (next == DriveableUseRule.Answer.ALLOW)
                answer = next;
        }
        return answer;
    }

    static boolean isKept(Driveable driveable)
    {
        return KEPT.stream().anyMatch(rule -> rule.test(driveable));
    }

    static void pickedUp(Driveable driveable, Player player)
    {
        PICKED_UP.forEach(listener -> listener.accept(driveable, player));
    }
}
