package com.flansmodultimate.common.immersivevehicles;

import com.flansmodultimate.common.FlanDamageSources;
import com.flansmodultimate.common.ForeignHullHits;
import com.flansmodultimate.common.ForeignWeapons;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.config.ForeignMappings.WeaponProfile;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * Lets the bullets of Immersive Vehicles meet driveables, where that mod looks for living entities only.
 *
 * <p>
 * A player's bullet is traced on that player's client, which reports the damage and then the point of impact in two
 * separate messages. The damage therefore waits on the server until the point is known, as only both together tell
 * which part and which plate was struck.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ImmersiveBullets
{
    /** Damage of a bullet whose point of impact is not known yet. */
    private record Strike(Driveable driveable, float damage, boolean piercing, @Nullable Entity shooter)
    {}

    /** Where the bullet being traced on this thread meets the hulls in its way. */
    // Each contact is taken out as soon as the other mod asks for the bounds, so nothing stays behind on the thread.
    @SuppressWarnings("java:S5164")
    private static final ThreadLocal<Map<Entity, Vec3>> CONTACTS = ThreadLocal.withInitial(HashMap::new);
    /** Strikes by the gun they came from. */
    private static final Map<Object, Strike> STRIKES = Collections.synchronizedMap(new WeakHashMap<>());

    /**
     * Adds the driveables in the way of a bullet to the entities it can strike.
     *
     * @param world  the other mod's wrapped world
     * @param damage the damage of the bullet, whose box is centred on the start of its movement
     * @param motion the movement of this tick
     * @param struck wrapped entities, which the other mod chooses the nearest of
     */
    public static void addDriveables(Object world, Object damage, Object motion, List<Object> struck)
    {
        if (ImmersiveHooks.isDisabled())
            return;
        Map<Entity, Vec3> contacts = CONTACTS.get();
        contacts.clear();
        try
        {
            if (!(ImmersiveHooks.get(world, "world") instanceof Level level))
                return;
            Vec3 from = ImmersiveHooks.vector(ImmersiveHooks.get(ImmersiveHooks.get(damage, "box"), "globalCenter"));
            Vec3 to = from.add(ImmersiveHooks.vector(motion));
            Entity shooter = ImmersiveHooks.unwrap(ImmersiveHooks.get(damage, "entityResponsible"));
            AABB reach = new AABB(from, to).inflate(DriveableType.getMaxBulletDetectionRadius());
            for (Driveable driveable : level.getEntitiesOfClass(Driveable.class, reach, candidate -> isTarget(candidate, shooter)))
            {
                Vec3 contact = ForeignHullHits.clip(driveable, from, to);
                if (contact == null)
                    continue;
                struck.add(ImmersiveHooks.wrap(world, driveable));
                contacts.put(driveable, contact);
            }
        }
        catch (ImmersiveHooks.HookException e)
        {
            ImmersiveHooks.disable(e);
        }
    }

    private static boolean isTarget(Driveable driveable, @Nullable Entity shooter)
    {
        return !driveable.isRemoved() && driveable.getConfigType() != null && (shooter == null || !driveable.isAboard(shooter));
    }

    /** Shrinks the bounds of a driveable just traced to the point where the bullet meets its hull, once. */
    public static void narrowBounds(Object wrapper, Object bounds)
    {
        Map<Entity, Vec3> contacts = CONTACTS.get();
        if (contacts.isEmpty() || ImmersiveHooks.isDisabled())
            return;
        try
        {
            Entity entity = ImmersiveHooks.unwrap(wrapper);
            Vec3 contact = entity == null ? null : contacts.remove(entity);
            if (contact == null)
                return;
            Object center = ImmersiveHooks.get(bounds, "globalCenter");
            ImmersiveHooks.set(center, "x", contact.x);
            ImmersiveHooks.set(center, "y", contact.y);
            ImmersiveHooks.set(center, "z", contact.z);
            ImmersiveHooks.set(bounds, "widthRadius", 0D);
            ImmersiveHooks.set(bounds, "heightRadius", 0D);
            ImmersiveHooks.set(bounds, "depthRadius", 0D);
        }
        catch (ImmersiveHooks.HookException e)
        {
            ImmersiveHooks.disable(e);
        }
    }

    /**
     * Takes over the damage of a bullet to a driveable, which would otherwise count as a punch by the shooter.
     *
     * @return whether the other mod must not deal the damage itself
     */
    public static boolean hold(Object wrapper, Object damage)
    {
        if (ImmersiveHooks.isDisabled())
            return false;
        try
        {
            if (!(ImmersiveHooks.unwrap(wrapper) instanceof Driveable driveable))
                return false;
            Object gun = ImmersiveHooks.get(damage, "damgeSource");
            if (gun == null || ImmersiveHooks.flag(damage, "isExplosion"))
                return false;
            // Water cannons do no harm.
            if (!driveable.level().isClientSide && !ImmersiveHooks.flag(damage, "isWater"))
                STRIKES.put(gun, new Strike(driveable, (float) ImmersiveHooks.number(damage, "amount"), ImmersiveHooks.flag(damage, "ignoreArmor"),
                    ImmersiveHooks.unwrap(ImmersiveHooks.get(damage, "entityResponsible"))));
            return true;
        }
        catch (ImmersiveHooks.HookException e)
        {
            ImmersiveHooks.disable(e);
            return false;
        }
    }

    /**
     * Deals the damage held for a gun, now that the point of impact is known.
     *
     * @param orientation the orientation of the bullet, or null when the other mod does not tell; it then came straight from the gun
     */
    public static void land(@Nullable Object gun, int bulletNumber, Object position, @Nullable Object orientation)
    {
        Strike strike = gun == null ? null : STRIKES.remove(gun);
        if (strike == null || strike.driveable().isRemoved())
            return;
        try
        {
            Vec3 at = ImmersiveHooks.vector(position);
            Vec3 direction = orientation == null ? at.subtract(ImmersiveHooks.vector(ImmersiveHooks.get(gun, "position"))).normalize()
                : ImmersiveHooks.forward(orientation, position.getClass());
            DamageSource source = FlanDamageSources.createDamageSource(strike.driveable().level(), null, strike.shooter(), DamageTypes.MOB_PROJECTILE);
            strike.driveable().hurtByForeignShot(new ForeignWeapons.Shot(at, direction, strike.piercing()), source, strike.damage(), profile(gun, bulletNumber));
        }
        catch (ImmersiveHooks.HookException e)
        {
            ImmersiveHooks.disable(e);
        }
    }

    /** Resolve the projectile by number since the gun may already have loaded another type. */
    @Nullable
    private static WeaponProfile profile(Object gun, int bulletNumber)
    {
        Object world = ImmersiveHooks.get(gun, "world");
        Object bullet = ImmersiveHooks.invoke(world, "getBullet", new Class<?>[]{UUID.class, int.class}, ImmersiveHooks.get(gun, "uniqueUUID"), bulletNumber);
        if (bullet == null)
            return null;
        Object round = ImmersiveHooks.get(ImmersiveHooks.get(bullet, "definition"), "bullet");
        if (!ImmersiveHooks.has(round, "armorPenetration"))
            return null;
        double rated = ImmersiveHooks.number(round, "armorPenetration");
        boolean heat = ImmersiveHooks.flag(round, "isHeat");
        return profile(rated, heat, ImmersiveHooks.number(bullet, "velocity"), ImmersiveHooks.number(bullet, "initialVelocity"));
    }

    @Nullable
    static WeaponProfile profile(double rated, boolean heat, double velocity, double initialVelocity)
    {
        if (rated <= 0D || !heat && initialVelocity <= 0D)
            return null;
        float penetration = (float) (heat ? rated : rated * velocity / initialVelocity);
        // IV has already calculated the damage. Only supply the armor rating.
        return new WeaponProfile(0F, 0F, penetration, 0F, heat);
    }
}
