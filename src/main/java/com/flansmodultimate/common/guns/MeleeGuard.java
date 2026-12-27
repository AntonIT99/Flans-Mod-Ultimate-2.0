package com.flansmodultimate.common.guns;

import com.flansmodultimate.common.FlanDamageSources;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.types.GunType;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * What a melee block raised with {@link MeleeBlocking} does to a strike: a full block stops it, a partial one, such as a sword's,
 * takes {@code BlockDamageReduction} off its damage and knockback, and either parries it within {@code ParryTime} ticks of being raised. A parry
 * stops the strike and staggers the attacker, who is slowed and cannot strike for {@code ParryStaggerTime} ticks. Server side.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class MeleeGuard
{
    private static final double STAGGER_KNOCKBACK = 0.4D;
    private static final int STAGGER_SLOWNESS_AMPLIFIER = 2;

    private static final Map<LivingEntity, ParryWindow> parryWindows = new WeakHashMap<>();
    /** Attackers whose strike was parried and the game time they recover at */
    private static final Map<LivingEntity, Long> staggered = new WeakHashMap<>();
    /** The last strike each defender's guard held, for the knockback that follows it */
    private static final Map<LivingEntity, HeldStrike> heldStrikes = new WeakHashMap<>();

    /** A strike a guard held: the game time it landed at and the share of it that got through */
    private record HeldStrike(long time, float share)
    {}

    /** Opens the parry window of a guard that has just been raised, unless the last one was too recent. */
    static void onRaised(LivingEntity holder, GunType type)
    {
        ParryWindow window = ParryWindow.raise(parryWindows.get(holder), holder.level().getGameTime(), type.getParryTime());
        if (window != null)
            parryWindows.put(holder, window);
    }

    /** @return the weapon the holder has a block raised with, if any */
    @Nullable
    private static GunType raisedType(LivingEntity holder)
    {
        return MeleeBlocking.blockingHand(holder).map(hand -> holder.getItemInHand(hand).getItem() instanceof GunItem item ? item.getConfigType() : null).orElse(null);
    }

    /**
     * Whether the defender's raised block can hold a strike that comes from the front.
     *
     * @param melee
     *            whether the source is a melee hit; the short-lived projectile a {@code ShootMelee} gun-sword strikes with is not
     *            one, but a partial block holds it as well
     * @param strength
     *            strength of the hit, compared with {@code ShieldMaxBlockableMeleeDamage}
     */
    public static boolean holds(LivingEntity defender, DamageSource source, boolean melee, float strength)
    {
        GunType guard = raisedType(defender);
        return guard != null && strength <= guard.getShieldMaxBlockableMeleeDamage() && (melee || guard.isPartialBlock() && isGunSwordStrike(source));
    }

    /** @return whether this is the short-lived projectile a {@code ShootMelee} gun-sword strikes with */
    public static boolean isGunSwordStrike(DamageSource source)
    {
        return FlanDamageSources.isShootableDamage(source) && FlanDamageSources.getWeaponType(source).filter(GunType.class::isInstance).map(GunType.class::cast).filter(GunType::isShootMelee).isPresent();
    }

    /**
     * Records whether the defender's raised block holds the strike that is landing, which also decides its {@link #knockbackFactor}.
     *
     * @return the share of the strike's damage that gets through
     */
    public static float takeStrike(LivingEntity defender, boolean held)
    {
        GunType guard = held ? raisedType(defender) : null;
        if (guard == null)
        {
            heldStrikes.remove(defender);
            return 1F;
        }
        float share = 1F - guard.getBlockDamageReduction();
        heldStrikes.put(defender, new HeldStrike(defender.level().getGameTime(), share));
        return share;
    }

    /** @return the share of its knockback the entity takes: that of the damage while a strike its guard held is landing, else all of it */
    public static float knockbackFactor(LivingEntity entity)
    {
        HeldStrike strike = heldStrikes.get(entity);
        return strike == null || strike.time() != entity.level().getGameTime() ? 1F : strike.share();
    }

    /** @return whether the defender's block was raised recently enough to parry a strike it can hold */
    public static boolean isParrying(LivingEntity defender)
    {
        ParryWindow window = parryWindows.get(defender);
        return window != null && window.isOpen(defender.level().getGameTime()) && MeleeBlocking.isBlocking(defender);
    }

    /** Throws the attacker of a parried strike off balance. */
    public static void stagger(LivingEntity defender, LivingEntity attacker)
    {
        GunType guard = raisedType(defender);
        if (guard == null || guard.getParryStaggerTime() <= 0)
            return;
        int ticks = guard.getParryStaggerTime();
        staggered.put(attacker, attacker.level().getGameTime() + ticks);
        attacker.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, STAGGER_SLOWNESS_AMPLIFIER, false, false, true));
        attacker.knockback(STAGGER_KNOCKBACK, defender.getX() - attacker.getX(), defender.getZ() - attacker.getZ());
        attacker.hurtMarked = true;
    }

    /** @return whether the entity is still off balance from a parry and cannot strike */
    public static boolean isStaggered(LivingEntity entity)
    {
        Long until = staggered.get(entity);
        if (until == null)
            return false;
        if (entity.level().getGameTime() < until)
            return true;
        staggered.remove(entity);
        return false;
    }

    /**
     * Whether a main-hand weapon with a partial block leaves the block key to the off hand: to a vanilla shield, to anything
     * already in use there, or to a gun or a custom melee weapon that attacks with that key. A full block, such as a lightsaber's, does not.
     */
    public static boolean yieldsToOffHand(LivingEntity holder, GunType type, InteractionHand hand)
    {
        if (!type.isPartialBlock() || hand != InteractionHand.MAIN_HAND)
            return false;
        if (holder.isUsingItem())
            return true;
        ItemStack offHand = holder.getOffhandItem();
        if (offHand.getItem() instanceof GunItem item)
        {
            GunType other = item.getConfigType();
            return !other.isShield() && (other.getPrimaryFunction() == EnumFunction.SHOOT || other.getPrimaryFunction() == EnumFunction.CUSTOM_MELEE);
        }
        return offHand.getUseAnimation() == UseAnim.BLOCK;
    }
}
