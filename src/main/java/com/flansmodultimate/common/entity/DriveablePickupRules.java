package com.flansmodultimate.common.entity;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiPredicate;

/** What other mods say about picking a placed driveable up as an item, such as one that is only lent. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DriveablePickupRules
{
    private static final List<BiPredicate<Entity, Player>> RULES = new CopyOnWriteArrayList<>();

    /** @param rule given the driveable and the player, whether the player may not pick it up */
    public static void refuse(BiPredicate<Entity, Player> rule)
    {
        RULES.add(rule);
    }

    static boolean refused(Driveable driveable, Player player)
    {
        return RULES.stream().anyMatch(rule -> rule.test(driveable, player));
    }
}
