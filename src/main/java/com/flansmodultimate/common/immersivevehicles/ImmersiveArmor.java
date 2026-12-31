package com.flansmodultimate.common.immersivevehicles;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Collection;
import java.util.Iterator;
import java.util.function.BooleanSupplier;

/** IV receives a Minecraft projectile without an IV bullet. Carry its rating only across the synchronous hurt call. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ImmersiveArmor
{
    private record Round(double penetration, boolean heat) {}

    private static final ThreadLocal<Round> CURRENT = new ThreadLocal<>();

    public static boolean deliver(float penetration, boolean heat, BooleanSupplier hurt)
    {
        Round previous = CURRENT.get();
        CURRENT.set(new Round(penetration, heat));
        try
        {
            return hurt.getAsBoolean();
        }
        finally
        {
            if (previous == null)
                CURRENT.remove();
            else
                CURRENT.set(previous);
        }
    }

    /** IV supplies a mutable TreeMap values view in impact order. Leave the stopping box to IV, including its own health damage. */
    public static void penetrate(Object vehicle, Object damage, Collection<?> hits)
    {
        Round round = CURRENT.get();
        if (round == null || !(round.penetration() > 0D) || ImmersiveHooks.isDisabled())
            return;
        try
        {
            double remaining = round.penetration();
            Iterator<?> iterator = hits.iterator();
            while (iterator.hasNext())
            {
                Object box = ImmersiveHooks.get(iterator.next(), "box");
                Object group = ImmersiveHooks.get(box, "groupDef");
                if (group == null)
                    return;
                boolean health = ImmersiveHooks.number(group, "health") != 0D;
                double forwarding = ImmersiveHooks.number(group, "forwardsDamageMultiplier");
                double armor = ImmersiveHooks.number(group, "armorThickness");
                double heatArmor = ImmersiveHooks.number(group, "heatArmorThickness");
                if (armor == 0D && heatArmor == 0D)
                {
                    if (!health || forwarding > 0D)
                        return;
                    continue;
                }
                if (ImmersiveHooks.get(box, "definition") != null)
                    remaining -= round.heat() && heatArmor != 0D ? heatArmor : armor;
                if (remaining < 0D)
                    return;
                iterator.remove();
                double multiplier = ImmersiveHooks.number(group, "damageMultiplier");
                double factor = multiplier == 0D ? 1D : multiplier;
                if (health)
                    damagePlate(vehicle, box, damage, factor);
                if (forwarding > 0D)
                {
                    Object forwarded = ImmersiveHooks.copyDamage(damage, box, factor * forwarding);
                    ImmersiveHooks.invoke(vehicle, "attack", new Class<?>[]{damage.getClass()}, forwarded);
                    hits.clear();
                    return;
                }
            }
        }
        catch (ImmersiveHooks.HookException e)
        {
            ImmersiveHooks.disable(e);
        }
    }

    private static void damagePlate(Object vehicle, Object box, Object damage, double factor)
    {
        double amount = ImmersiveHooks.number(damage, "amount") * factor;
        ImmersiveHooks.invoke(vehicle, "damageCollisionBox", new Class<?>[]{box.getClass(), double.class}, box, amount);
    }
}
