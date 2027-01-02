package com.flansmodultimate.common.guns;

import com.flansmodultimate.common.FlanDamageSources;
import com.flansmodultimate.common.entity.Bullet;
import com.flansmodultimate.common.entity.IFlanEntity;
import com.flansmodultimate.common.item.ShootableItem;
import com.flansmodultimate.common.types.*;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.util.ModUtils;
import lombok.Getter;
import lombok.Setter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * Class for creating an object containing all necessary information about a fired shot
 */
public class FiredShot
{
    /** counter of fired shots from the magazine */
    @Getter
    private final int shot;
    /** The weapon used to fire the shot. Null on the client spawn-data path, where the gun is not transmitted. */
    @Getter @Nullable
    private final FireableGun fireableGun;
    /** The BulletType of the fired bullet */
    @Getter
    private final BulletType bulletType;
    /** Living Entity, if one can be associated with the shot. Can be the same as shooter */
    @Setter @Nullable
    private LivingEntity attacker;
    /** Entity which fired the shot. */
    @Setter @Nullable
    private Entity shooter;
    /** Addon-controlled platform whose live entity is not a Flan driveable. */
    @Nullable
    private final InfoType platformType;
    /** Where the shot left the weapon, once known; ranges for drag are measured from here. */
    @Getter @Setter @Nullable
    private Vec3 launchOrigin;
    /** Share of its damage the shot still does after it glanced off deflector shields */
    @Getter
    private float damageShare = 1F;
    /** Whether the shot glanced off a deflector shield and may now strike even who fired it */
    @Getter
    private boolean glanced;
    /** Whether the shield of a hull took all of the shot, which then spreads over it as light instead of bursting in fire and smoke */
    @Getter @Setter
    private boolean spentOnShield;
    /** Speed of the vehicle along the barrel in blocks per tick, which the round flies with on top of its own. Its damage knows nothing of it. */
    @Getter @Setter
    private double carrierSpeed;

    /** Constructor for living entities shooting with a gun item in hand */
    public FiredShot(GunType gunType, BulletType bulletType, @NotNull ItemStack gunStack, @NotNull ItemStack shootableStack, @Nullable ItemStack otherHandStack, @NotNull LivingEntity shooter)
    {
        this(withAmmunition(new FireableGun(gunType, gunStack, shooter, otherHandStack, ModUtils.getEnumMovement(shooter), !shooter.onGround()), bulletType), bulletType, shooter, shooter,
            ShootableItem.getRoundsFired(shootableStack));
        fireableGun.fireFromHand(shooter, gunStack);
    }

    /** Folds the round's weapon modifiers into the gun before the shot is composed. */
    private static FireableGun withAmmunition(FireableGun gun, ShootableType ammunition)
    {
        gun.applyAmmunition(ammunition);
        return gun;
    }

    /** General Constructor */
    public FiredShot(@Nullable FireableGun fireableGun, BulletType bulletType, @Nullable Entity shooter, @Nullable LivingEntity attacker, int shot)
    {
        this(fireableGun, bulletType, shooter, attacker, shot, null);
    }

    /** General shot with an explicit addon platform for fallback ammunition overrides. */
    public FiredShot(@Nullable FireableGun fireableGun, BulletType bulletType, @Nullable Entity shooter, @Nullable LivingEntity attacker, int shot, @Nullable InfoType platformType)
    {
        this.fireableGun = fireableGun;
        this.bulletType = bulletType;
        this.attacker = attacker;
        this.shooter = shooter;
        this.shot = shot;
        this.platformType = platformType;
    }

    /** @return this shot after it glanced off a deflector shield: still fired by the same shooter, but weaker */
    public FiredShot glancedOff(float share)
    {
        FiredShot ricochet = new FiredShot(fireableGun, bulletType, shooter, attacker, shot, platformType);
        ricochet.launchOrigin = launchOrigin;
        ricochet.damageShare = damageShare * share;
        ricochet.glanced = true;
        return ricochet;
    }

    /** The hand whose weapon the shot is seen to leave, or {@code null} when it comes from elsewhere: a mount, a blade or a shield it glanced off. */
    @Nullable
    public InteractionHand getFiringHand()
    {
        return fireableGun == null || glanced || fireableGun.isMeleeStrike() ? null : fireableGun.getFiringHand();
    }

    /**
     * The per-ammunition override that applies to this shot's ammunition, or
     * {@link AmmoOverride#EMPTY} when nothing declares one.
     *
     * <p>
     * The weapon that actually fired is asked first, because it is the weapon that declared the
     * ammunition. The platform carrying it is the fallback, so a driveable can still restate what a
     * shared round does out of its own mounts without the mounted gun having to know about it.
     */
    public AmmoOverride getAmmoOverride()
    {
        AmmoOverride override = declaredOverride(fireableGun == null ? null : fireableGun.getType());

        if (override == null)
            override = declaredOverride(platformType);

        if (override == null && shooter instanceof IFlanEntity<?> platform)
            override = declaredOverride(platform.getConfigType());

        return override == null ? AmmoOverride.EMPTY : override;
    }

    @Nullable
    private AmmoOverride declaredOverride(@Nullable InfoType weapon)
    {
        return weapon instanceof IAmmoOverrideUser user ? user.getAmmoOverrides().get(bulletType.getOriginalShortName()) : null;
    }

    /** Projectile mass in grams for this shot, after any per-weapon override. */
    public float getProjectileMass()
    {
        return getAmmoOverride().resolveMass(bulletType, shot);
    }

    /** Particle attached to the actual belt entry, resolved on the server before projectile spawn. */
    public String getTracerParticle()
    {
        return getAmmoOverride().resolveTracerParticle(bulletType, shot);
    }

    /**
     * Muzzle velocity in blocks per tick for this shot: the value the projectile is actually fired
     * with and the value its kinetic damage and penetration are derived from.
     *
     * <p>
     * Precedence, highest first: a per-ammunition override declared by the weapon or its platform,
     * the round selected from an {@code AddRound} belt, the ammunition's own {@code MuzzleVelocity},
     * and finally the velocity the weapon itself supplies. Whatever wins is then scaled by the
     * weapon's attachment multiplier.
     */
    public float getMuzzleVelocity()
    {
        return getMuzzleVelocity(true);
    }

    /** Speed in blocks per tick the projectile leaves with: its muzzle velocity and what the vehicle that fired it adds along the barrel. */
    public float getLaunchSpeed()
    {
        return ShotInheritance.launchSpeed(getMuzzleVelocity(), carrierSpeed);
    }

    /**
     * @param useDefaultFallback
     *            when false, zero is returned if neither the ammunition, the weapon nor an
     *            override declares a velocity, which marks the shot as an instant raytrace
     *            rather than a projectile entity
     */
    public float getMuzzleVelocity(boolean useDefaultFallback)
    {
        float resolved = getAmmoOverride().resolveBulletSpeed(bulletType, shot, weaponBulletSpeed(), useDefaultFallback);
        return resolved * (fireableGun == null ? 1F : fireableGun.getBulletSpeedMultiplier());
    }

    /** Speed-dependent air drag coefficient of this shot in inverse blocks, or 0; see {@link ProjectileDragModel}. Server side. */
    public double getQuadraticDrag(Level level)
    {
        return ProjectileDragModel.coefficient(bulletType, getProjectileMass(), getMuzzleVelocity(), ModCommonConfig.dragFactor(level));
    }

    /** Straight-line distance from where the shot was launched, or from its shooter when that is not known, to {@code point}. */
    public double rangeTo(Vec3 point)
    {
        if (launchOrigin != null)
            return launchOrigin.distanceTo(point);
        return getCausingEntity().map(entity -> entity.position().distanceTo(point)).orElse(0D);
    }

    /** Speed in blocks per tick the round keeps on reaching {@code point}, its muzzle velocity less air drag. Server side. */
    public float getImpactVelocity(Level level, Vec3 point)
    {
        return (float) (getMuzzleVelocity() * ProjectileDragModel.speedShare(getQuadraticDrag(level), rangeTo(point)));
    }

    /**
     * Penetration in millimetres on reaching {@code point}: the 100 m rating, scaled with the speed kept at that range by
     * {@code PenetrationVelocityExponent}. HEAT and HESH warheads do not depend on speed and keep their rating. Server side.
     */
    public float getPenetrationAt(Level level, Vec3 point)
    {
        float rated = getPenetrationAt100m();
        if (bulletType.isHeat() || bulletType.isHesh() || rated <= 0F)
            return rated;
        return (float) (rated * ProjectileDragModel.penetrationShare(getQuadraticDrag(level), rangeTo(point), bulletType.getPenetrationVelocityExponent()));
    }

    /** Bursting charge in kg TNT equivalent for this shot, after any per-weapon override. */
    public float getExplosiveMass()
    {
        return getAmmoOverride().resolveExplosiveMass(bulletType, shot);
    }

    /** Penetration in millimetres at 100 m for this shot, after any per-weapon override. */
    public float getPenetrationAt100m()
    {
        return getAmmoOverride().resolvePenetrationAt100m(bulletType, shot);
    }

    /**
     * Penetrating power for this shot. Mirrors {@link BulletType#getPenetratingPower(int, float)}
     * but derives the kinetic value from the overridden mass and velocity, so a weapon that
     * restates a shared round's ballistics also restates how far it punches through.
     */
    public float getPenetratingPower()
    {
        if (!bulletType.isPenetrates())
            return bulletType.getPenetratingPower(shot, weaponBulletSpeed());
        float mass = getProjectileMass();
        if (mass <= 0F)
            return bulletType.getPenetratingPower(shot, weaponBulletSpeed());
        return ShootingHelper.getKineticPenetratingPower(mass, getMuzzleVelocity());
    }

    /** The velocity the firing weapon contributes, or zero when the gun is unknown. */
    private float weaponBulletSpeed()
    {
        return fireableGun == null ? 0F : fireableGun.getBulletSpeed();
    }

    /** Spread pattern of the firing weapon, or a plain circle when the weapon is unknown. */
    public EnumSpreadPattern getSpreadPattern()
    {
        return fireableGun == null ? EnumSpreadPattern.CIRCLE : fireableGun.getSpreadPattern();
    }

    public float getSpread()
    {
        if (fireableGun == null)
            return bulletType.getBulletSpread();

        float spread = -1F;

        // A round that dictates its own spread bypasses the weapon's, so its
        // SpreadMultiplier is applied here instead of through the weapon.
        if (fireableGun.getType() instanceof GunType gunType && gunType.isAllowSpreadByBullet())
            spread = bulletType.getBulletSpread() * bulletType.getSpreadMultiplier();

        if (spread <= 0F)
            spread = fireableGun.getSpread();

        return spread;
    }

    /**
     * @return the matching DamageSource for the shot
     */
    public DamageSource getDamageSource(Level level, @Nullable Bullet bullet)
    {
        return getDamageSource(false, level, bullet);
    }

    /** @return the matching DamageSource for the shot, delivered by an entity other than its own bullet or shooter */
    public DamageSource getDamageSourceBy(Level level, Entity direct)
    {
        return FlanDamageSources.createDamageSource(level, direct, attacker, FlanDamageSources.SHOOTABLE, fireableGun != null ? fireableGun.getType() : bulletType, bulletType.isSwordEnergy());
    }

    /** @return this shot's DamageSource under another damage type, which the level's registry must hold */
    public DamageSource getDamageSource(Level level, @Nullable Bullet bullet, net.minecraft.resources.ResourceKey<net.minecraft.world.damagesource.DamageType> type)
    {
        return FlanDamageSources.createDamageSource(level, (bullet != null) ? bullet : shooter, attacker, type, fireableGun != null ? fireableGun.getType() : bulletType, bulletType.isSwordEnergy());
    }

    /**
     * @return the matching DamageSource for the shot with the additional 'headshot' information
     */
    public DamageSource getDamageSource(boolean headshot, Level level, @Nullable Bullet bullet)
    {
        return FlanDamageSources.createDamageSource(level, (bullet != null) ? bullet : shooter, attacker, headshot ? FlanDamageSources.HEADSHOT : FlanDamageSources.SHOOTABLE,
            fireableGun != null ? fireableGun.getType() : bulletType, bulletType.isSwordEnergy());
    }

    public Optional<ServerPlayer> getPlayerAttacker()
    {
        return Optional.ofNullable(attacker).filter(ServerPlayer.class::isInstance).map(ServerPlayer.class::cast);
    }

    public Optional<LivingEntity> getAttacker()
    {
        return Optional.ofNullable(attacker);
    }

    public Optional<Entity> getCausingEntity()
    {
        return Optional.ofNullable(shooter);
    }

    public List<Entity> getOwnerEntities()
    {
        List<Entity> entities = new ArrayList<>();
        if (shooter != null)
            entities.add(shooter);
        if (attacker != null)
            entities.add(attacker);
        return entities;
    }
}
