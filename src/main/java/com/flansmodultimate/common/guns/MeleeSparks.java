package com.flansmodultimate.common.guns;

import com.flansmodultimate.common.item.GunItem;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Sparks of weapons with {@code MeleeSparks}, thrown off where they strike and where they stop or deflect something. Server side. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class MeleeSparks
{
    private static final double REACH = 8D;

    /** A melee hit landed or was stopped by a block. A weapon without sparks still strikes them from the one that blocks it. */
    public static void onHit(LivingEntity attacker, LivingEntity target, boolean blocked)
    {
        ImpactSparks sparks = of(attacker.getMainHandItem());
        if (!sparks.visible() && blocked)
            sparks = blocking(target);
        if (!sparks.visible())
            return;
        Vec3 eye = attacker.getEyePosition();
        Vec3 contact = contactPoint(eye, attacker.getLookAngle(), target.getBoundingBox());
        Vec3 outward = outward(eye, contact, attacker.getLookAngle());
        sparks.send(target.level(), contact, outward.reverse(), outward);
    }

    /** A raised block sent a projectile back from this point. */
    public static void onDeflect(LivingEntity defender, Vec3 position, Vec3 incoming)
    {
        blocking(defender).send(defender.level(), position, incoming, incoming.reverse());
    }

    private static ImpactSparks blocking(LivingEntity defender)
    {
        return MeleeBlocking.blockingHand(defender).map(hand -> of(defender.getItemInHand(hand))).orElse(ImpactSparks.DEFAULT);
    }

    private static ImpactSparks of(ItemStack stack)
    {
        return stack.getItem() instanceof GunItem item && !item.getConfigType().isPoweredOff(stack) ? item.getConfigType().getBladeEffects(stack).sparks() : ImpactSparks.DEFAULT;
    }

    /** Where the look meets the box, or the point of the box nearest to the eye when a swing sweeps past the crosshair. */
    static Vec3 contactPoint(Vec3 eye, Vec3 look, AABB box)
    {
        return box.clip(eye, eye.add(look.scale(REACH)))
            .orElseGet(() -> new Vec3(Mth.clamp(eye.x, box.minX, box.maxX), Mth.clamp(eye.y, box.minY, box.maxY), Mth.clamp(eye.z, box.minZ, box.maxZ)));
    }

    /** From the contact back towards the attacker. */
    static Vec3 outward(Vec3 eye, Vec3 contact, Vec3 look)
    {
        Vec3 back = eye.subtract(contact);
        return back.lengthSqr() < 1.0E-6D ? look.reverse() : back.normalize();
    }
}
