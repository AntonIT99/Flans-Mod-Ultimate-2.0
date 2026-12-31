package com.flansmodultimate.common.guns;

import com.flansmodultimate.common.entity.Bullet;
import com.flansmodultimate.common.entity.Grenade;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.common.item.CustomArmorItem;
import com.flansmodultimate.common.types.BulletType;
import com.flansmodultimate.common.types.DeflectorType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.PacketShieldDown;
import com.flansmodultimate.network.client.effects.PacketPlaySound;
import com.google.common.collect.MapMaker;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Map;

/**
 * Deflector shields of worn armour ({@link DeflectorType}). Shots up to a certain damage and fast grenades glance off according
 * to where they strike the round shield; whatever is stronger, slower or already inside passes. The server decides and tells
 * the clients.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DeflectorShields
{
    /** How far before the shield something is turned, so that it does not count as inside it */
    private static final double GAP = 0.05D;
    /** Share of its speed a grenade keeps */
    private static final double BOUNCE = 0.5D;
    /** Damage a grenade or thrown item counts as, which itself does none */
    private static final float THROWN_STRAIN = 10F;
    private static final double SOUND_RANGE = 48D;
    /** Ticks between two sounds of the same shield */
    private static final int SOUND_INTERVAL = 2;
    /** Ticks between reports of a broken shield, for clients that only just see its wearer */
    private static final int REPORT_INTERVAL = 20;

    /** The shields by wearer, compared by identity. Server side. */
    private static final Map<LivingEntity, Shield> SHIELDS = new MapMaker().weakKeys().makeMap();
    /** Until which game time the shields of wearers are down. Client side. */
    private static final Map<LivingEntity, Long> CLIENT_DOWN = new MapMaker().weakKeys().makeMap();

    private static final class Shield
    {
        private final ShieldStrain strain = new ShieldStrain();
        private DeflectorType type;
        private boolean raised;
        /** Whether its wearer switched it off, until they switch it on or take it off */
        private boolean off;

        private boolean isDown()
        {
            return off || strain.isBroken();
        }
        private long nextSound;
        private long nextReport;
    }

    /** A shot met a shield it glances off. */
    public record Meeting(LivingEntity wearer, Vec3 at, Vec3 direction, float damage)
    {
        /** Makes the shield pay for the shot and shows it. Server side. */
        public void strike(Vec3 incoming)
        {
            Shield shield = SHIELDS.get(wearer);
            if (shield != null)
                DeflectorShields.strike(wearer, shield, at, incoming, damage);
        }

        /** @return the share of its damage the shot keeps */
        public float damageShare()
        {
            Shield shield = SHIELDS.get(wearer);
            return shield == null ? 1F : shield.type.getDamageShare();
        }
    }

    /** Keeps the shield of a player or mob up to date and turns grenades and arrows away. Server side, every tick. */
    public static void tick(LivingEntity wearer)
    {
        ItemStack stack = wornShield(wearer);
        Shield shield = SHIELDS.get(wearer);
        if (stack.isEmpty() && shield == null)
            return;
        if (shield == null)
        {
            shield = new Shield();
            SHIELDS.put(wearer, shield);
        }
        if (!stack.isEmpty())
            shield.type = ((CustomArmorItem) stack.getItem()).getConfigType().getDeflector();

        long time = wearer.level().getGameTime();
        boolean returned = shield.strain.recover(shield.type, time);
        if (stack.isEmpty() && shield.off)
        {
            shield.off = false;
            returned = true;
        }
        if (shield.isDown())
        {
            if (time >= shield.nextReport)
                report(wearer, shield, time);
        }
        else if (returned)
            reportUp(wearer);

        shield.raised = !stack.isEmpty() && !(wearer.getVehicle() instanceof Seat) && !((CustomArmorItem) stack.getItem()).isInactive(stack, wearer);
        if (shield.raised)
            turnThrown(wearer, shield);
        else if (stack.isEmpty() && shield.strain.isRested())
            SHIELDS.remove(wearer);
    }

    /** Whether the entity wears a shield, be it up or not. */
    public static boolean wears(LivingEntity wearer)
    {
        return !wornShield(wearer).isEmpty();
    }

    /**
     * Switches the worn shield off, or on again. One that broke down stays down until it has recovered, which it also does while it is off.
     * Server side.
     *
     * @return whether it is switched on now
     */
    public static boolean toggle(LivingEntity wearer)
    {
        ItemStack stack = wornShield(wearer);
        if (stack.isEmpty())
            return false;
        Shield shield = SHIELDS.computeIfAbsent(wearer, entity -> new Shield());
        shield.type = ((CustomArmorItem) stack.getItem()).getConfigType().getDeflector();
        shield.off = !shield.off;
        if (shield.isDown())
            report(wearer, shield, wearer.level().getGameTime());
        else
            reportUp(wearer);
        return !shield.off;
    }

    /** @return the worn piece with a shield, whether it is up or not, or an empty stack */
    private static ItemStack wornShield(LivingEntity wearer)
    {
        for (ItemStack stack : wearer.getArmorSlots())
            if (hasShield(stack))
                return stack;
        return ItemStack.EMPTY;
    }

    private static boolean hasShield(ItemStack stack)
    {
        return stack.getItem() instanceof CustomArmorItem item && item.getConfigType().getDeflector() != null;
    }

    /** Whether the wearer's shield broke down and has not recovered yet, or is switched off. Either side. */
    public static boolean isDown(LivingEntity wearer)
    {
        if (wearer.level().isClientSide)
        {
            Long until = CLIENT_DOWN.get(wearer);
            return until != null && wearer.level().getGameTime() < until;
        }
        Shield shield = SHIELDS.get(wearer);
        return shield != null && shield.isDown();
    }

    /** Whether a client leaves hits on this entity to the server, which knows if they glance off its shield. */
    public static boolean mayDeflect(@Nullable Entity entity)
    {
        if (!(entity instanceof LivingEntity wearer) || wearer.getVehicle() instanceof Seat)
            return false;
        ItemStack stack = wornShield(wearer);
        return !stack.isEmpty() && !((CustomArmorItem) stack.getItem()).isInactive(stack, wearer);
    }

    /** @return the first shield the shot glances off on its way along the motion, or null. Server side. */
    @Nullable
    public static Meeting meet(Level level, FiredShot shot, @Nullable Bullet bullet, Vec3 from, Vec3 motion)
    {
        if (level.isClientSide || SHIELDS.isEmpty() || !glancesOff(shot))
            return null;
        Meeting first = null;
        double nearest = Double.MAX_VALUE;
        for (Map.Entry<LivingEntity, Shield> entry : SHIELDS.entrySet())
        {
            LivingEntity wearer = entry.getKey();
            Shield shield = entry.getValue();
            Vec3 centre = shield.type.centre(wearer.position());
            Vec3 at = wearer.level() == level && stops(wearer, shield, shot) ? entry(from, motion, centre, shield.type.getRadius()) : null;
            if (at == null || at.distanceToSqr(from) >= nearest)
                continue;
            float damage = ShootingHelper.getDamage(wearer, bullet, shot);
            if (damage <= shield.type.getDamage())
            {
                nearest = at.distanceToSqr(from);
                first = new Meeting(wearer, before(from, at), mirror(motion, at.subtract(centre)).normalize(), damage);
            }
        }
        return first;
    }

    /** Whether the shield is up, and not the shooter's own unless the shot comes back to it. */
    private static boolean stops(LivingEntity wearer, Shield shield, FiredShot shot)
    {
        return shield.raised && !shield.isDown() && wearer.isAlive() && (shot.isGlanced() || !shot.getOwnerEntities().contains(wearer));
    }

    /** Explosive rounds go off at what they strike instead of glancing off. */
    private static boolean glancesOff(FiredShot shot)
    {
        BulletType type = shot.getBulletType();
        return type.isDeflectable() && type.getExplosionStatsForShot(shot).explosionRadius() <= 0F;
    }

    private static void turnThrown(LivingEntity wearer, Shield shield)
    {
        Vec3 centre = shield.type.centre(wearer.position());
        double radius = shield.type.getRadius();
        // Leaves room for the way of a fast arrow in one tick
        double search = (radius + 4D) * 2D;
        for (Entity entity : wearer.level().getEntities(wearer, AABB.ofSize(centre, search, search, search), DeflectorShields::isTurned))
        {
            Vec3 motion = entity.getDeltaMovement();
            boolean passes = shield.strain.isBroken() || entity instanceof Grenade && motion.length() < shield.type.grenadeSpeedPerTick();
            Vec3 at = passes ? null : entry(entity.position(), motion, centre, radius);
            if (at == null)
                continue;
            Vec3 before = before(entity.position(), at);
            entity.setPos(before.x, before.y, before.z);
            entity.setDeltaMovement(mirror(motion, at.subtract(centre)).scale(BOUNCE));
            entity.hasImpulse = true;
            entity.hurtMarked = true;
            strike(wearer, shield, before, motion, THROWN_STRAIN);
        }
    }

    private static boolean isTurned(Entity entity)
    {
        if (entity instanceof Grenade grenade)
            return grenade.canBeTurned() && !grenade.getConfigType().isExplodeOnImpact() && !grenade.getConfigType().isDeployableBag();
        return entity instanceof AbstractArrow || entity instanceof ThrowableProjectile;
    }

    private static void strike(LivingEntity wearer, Shield shield, Vec3 at, Vec3 incoming, float damage)
    {
        long time = wearer.level().getGameTime();
        DeflectorType type = shield.type;
        type.getSparks().send(wearer.level(), at, incoming, at.subtract(type.centre(wearer.position())));
        if (shield.strain.take(damage, type, time))
        {
            report(wearer, shield, time);
            playSound(wearer, type.getBreakSound());
        }
        else if (time >= shield.nextSound)
        {
            shield.nextSound = time + SOUND_INTERVAL;
            playSound(wearer, type.getSound());
        }
    }

    private static void report(LivingEntity wearer, Shield shield, long time)
    {
        shield.nextReport = time + REPORT_INTERVAL;
        // Longer than until the next report, so that the shield does not flicker; its return is reported on its own
        PacketHandler.sendToTracking(new PacketShieldDown(wearer.getId(), REPORT_INTERVAL * 2), wearer);
    }

    private static void reportUp(LivingEntity wearer)
    {
        PacketHandler.sendToTracking(new PacketShieldDown(wearer.getId(), 0), wearer);
    }

    private static void playSound(LivingEntity wearer, String sound)
    {
        if (StringUtils.isNotBlank(sound))
            PacketPlaySound.sendSoundPacket(wearer, SOUND_RANGE, sound, true);
    }

    /** Applies what the server reported; client side. Zero ticks raise the shield again. */
    public static void applyClient(LivingEntity wearer, int ticks)
    {
        if (ticks <= 0)
            CLIENT_DOWN.remove(wearer);
        else
            CLIENT_DOWN.put(wearer, wearer.level().getGameTime() + ticks);
    }

    /** @return where the way from here along the motion comes into the sphere from outside, or null */
    @Nullable
    static Vec3 entry(Vec3 from, Vec3 motion, Vec3 centre, double radius)
    {
        Vec3 offset = from.subtract(centre);
        double outside = offset.lengthSqr() - radius * radius;
        double length = motion.lengthSqr();
        double approach = offset.dot(motion);
        double root = approach * approach - length * outside;
        if (outside <= 0D || length < 1.0E-8D || root < 0D)
            return null;
        double time = (-approach - Math.sqrt(root)) / length;
        return time < 0D || time > 1D ? null : from.add(motion.scale(time));
    }

    private static Vec3 before(Vec3 from, Vec3 at)
    {
        Vec3 way = at.subtract(from);
        double length = way.length();
        return length <= GAP ? from : from.add(way.scale((length - GAP) / length));
    }

    /** @return the motion after striking a surface with this normal: straight back from a square hit, slightly aside from a grazing one */
    static Vec3 mirror(Vec3 motion, Vec3 normal)
    {
        Vec3 outwards = normal.normalize();
        return motion.subtract(outwards.scale(2D * motion.dot(outwards)));
    }
}
