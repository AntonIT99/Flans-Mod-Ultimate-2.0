package com.flansmodultimate.common;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.common.driveables.armor.ResolvedArmorHit;
import com.flansmodultimate.common.driveables.armor.VehicleProjectileDamageResolver;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.config.ForeignMappings;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.platform.item.ItemStackData;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Recognises the bullets and projectiles of other mods without depending on any of them, so that driveables and
 * armour can answer them the way they answer Flan's own rounds.
 *
 * <p>
 * Three things mark a foreign shot: a damage type in {@link #BULLETS}, which other mods' bullet damage types are
 * listed in as optional entries; a vanilla {@link Projectile} that struck directly; and an ordinary attack by
 * someone holding a weapon named in the {@code foreignHitscanWeapons} config, for mods whose hitscan shots carry
 * no damage type of their own. BlockFront's guns, whose shots arrive as generic damage by the shooter in some
 * releases, need no config entry.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ForeignWeapons
{
    /** Bullet damage types of other mods. */
    public static final TagKey<DamageType> BULLETS = TagKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(FlansMod.MOD_ID, "foreign_bullets"));
    /** Entities of other mods that lock-on weapons treat as ground vehicles. */
    public static final TagKey<EntityType<?>> LOCK_ON_VEHICLES = TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(FlansMod.MOD_ID, "lock_on_vehicles"));
    /** Entities of other mods that lock-on weapons treat as aircraft. */
    public static final TagKey<EntityType<?>> LOCK_ON_PLANES = TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(FlansMod.MOD_ID, "lock_on_planes"));

    /** Guns that deal generic damage in their holder's name, which a blow with the same weapon does not. */
    private static final List<String> GENERIC_DAMAGE_GUNS = List.of("bf:gun_*");
    /** Item data key under which TACZ names the gun its single gun item stands for. */
    private static final String GUN_ID_TAG = "GunId";
    /** Joins a projectile id and the id of the vehicle its shooter rides into one mapping key. */
    public static final String VEHICLE_SEPARATOR = "@";
    private static final Method NO_GETTER = noGetter();
    private static final ClassValue<Method> AMMO_ID_GETTERS = new ClassValue<>()
    {
        @Override
        protected Method computeValue(Class<?> type)
        {
            // Only other mods' own projectiles; a vanilla or Flan class has no such getter to find.
            if (type.getName().startsWith("net.minecraft.") || type.getName().startsWith("com.flansmodultimate."))
                return NO_GETTER;
            try
            {
                Method method = type.getMethod("getAmmoId");
                return method.getParameterCount() == 0 ? method : NO_GETTER;
            }
            catch (NoSuchMethodException | SecurityException e)
            {
                return NO_GETTER;
            }
        }
    };

    /** Penetration credited to damage that bypasses armour, relative to ordinary damage. */
    static final float ARMOUR_PIERCING_FACTOR = 2F;

    /**
     * The flight line of a foreign shot.
     *
     * @param origin         a point the shot passed through before it struck
     * @param direction      unit vector along its flight
     * @param armourPiercing whether its damage bypasses armour on living targets
     */
    public record Shot(Vec3 origin, Vec3 direction, boolean armourPiercing)
    {}

    /** @return whether the damage is another mod's bullet, by damage type or by the weapon its attacker holds */
    public static boolean isBullet(DamageSource source)
    {
        return !isOwn(source) && (source.is(BULLETS) || isHitscan(source));
    }

    /** @return whether the damage is a bullet at all, Flan's own or another mod's */
    public static boolean isBulletOfAnyMod(DamageSource source)
    {
        return FlanDamageSources.isShootableDamage(source) || isBullet(source);
    }

    /** @return whether the damage is another mod's shot of any kind: a bullet, or a projectile that struck directly */
    public static boolean isRanged(DamageSource source)
    {
        if (isOwn(source) || source.is(DamageTypeTags.IS_EXPLOSION))
            return false;
        Entity direct = source.getDirectEntity();
        return source.is(BULLETS) || direct instanceof Projectile && direct != source.getEntity() || isHitscan(source);
    }

    /**
     * Whether another mod's shot was fired by someone sitting out of sight inside a driveable. Flan's own guns
     * cannot be fired from there, and other mods' guns cannot be stopped from firing, so their shots do no harm.
     */
    public static boolean isFiredFromHiddenSeat(DamageSource source)
    {
        Entity shooter = source.getEntity();
        return shooter != null && isRanged(source) && Driveable.isRiderHiddenByDriveable(shooter);
    }

    /** @return whether the damage is an ordinary attack by someone holding a configured hitscan weapon, or generic damage by someone holding a gun known to deal it */
    public static boolean isHitscan(DamageSource source)
    {
        Entity attacker = source.getEntity();
        if (!(attacker instanceof LivingEntity living) || source.getDirectEntity() != attacker || source.is(DamageTypeTags.IS_EXPLOSION))
            return false;
        return isHitscanWeapon(living.getMainHandItem()) || isHitscanWeapon(living.getOffhandItem()) || source.is(DamageTypes.GENERIC) && dealsGenericDamage(living.getMainHandItem());
    }

    public static boolean isHitscanWeapon(ItemStack stack)
    {
        return !stack.isEmpty() && matches(ModCommonConfig.foreignHitscanWeapons(), BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
    }

    private static boolean dealsGenericDamage(ItemStack stack)
    {
        return !stack.isEmpty() && matches(GENERIC_DAMAGE_GUNS, BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
    }

    /** Matches an id against patterns that are whole ids or, ending in {@code *}, prefixes. */
    static boolean matches(List<String> patterns, String id)
    {
        for (String raw : patterns)
        {
            String pattern = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
            if (pattern.isEmpty())
                continue;
            if (pattern.endsWith("*") ? id.startsWith(pattern.substring(0, pattern.length() - 1)) : id.equals(pattern))
                return true;
        }
        return false;
    }

    /**
     * Reconstructs where a foreign shot came from: along the flight of the projectile that struck, or along the
     * attacker's line of sight when there is none.
     */
    public static Optional<Shot> trace(DamageSource source)
    {
        boolean piercing = source.is(DamageTypeTags.BYPASSES_ARMOR);
        Entity direct = source.getDirectEntity();
        Entity attacker = source.getEntity();
        if (direct != null && direct != attacker)
        {
            Vec3 motion = direct.getDeltaMovement();
            if (motion.lengthSqr() > 1.0E-8D)
                return Optional.of(new Shot(direct.getBoundingBox().getCenter(), motion.normalize(), piercing));
        }
        if (attacker instanceof LivingEntity living)
            return Optional.of(new Shot(living.getEyePosition(), living.getLookAngle().normalize(), piercing));
        return Optional.empty();
    }

    /**
     * Names a foreign shot can be mapped by, most specific first: the ammunition its projectile reports, the
     * projectile as fired from the vehicle its shooter rides, the projectile itself, the gun named in the held item's data and the held item.
     */
    public static List<String> ids(DamageSource source)
    {
        List<String> ids = new ArrayList<>();
        Entity direct = source.getDirectEntity();
        Entity attacker = source.getEntity();
        if (direct != null && direct != attacker)
            addProjectileIds(ids, direct, attacker);
        if (attacker instanceof LivingEntity living && !living.getMainHandItem().isEmpty())
            addHeldIds(ids, living.getMainHandItem());
        return ids;
    }

    private static void addProjectileIds(List<String> ids, Entity projectile, @Nullable Entity attacker)
    {
        String ammo = reportedAmmo(projectile);
        if (ammo != null)
            ids.add(ammo);
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(projectile.getType()).toString();
        // Vehicle weapons share projectile types with hand-held guns, so the mount tells them apart.
        Entity mount = attacker == null ? null : attacker.getVehicle();
        if (mount != null && !isOwnEntity(mount))
            ids.add(id + VEHICLE_SEPARATOR + BuiltInRegistries.ENTITY_TYPE.getKey(mount.getType()));
        ids.add(id);
    }

    private static void addHeldIds(List<String> ids, ItemStack stack)
    {
        if (ItemStackData.has(stack) && ItemStackData.view(stack).contains(GUN_ID_TAG, net.minecraft.nbt.Tag.TAG_STRING))
            ids.add(ItemStackData.view(stack).getString(GUN_ID_TAG));
        ids.add(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
    }

    /** @return the category ballistics mapped to the weapon behind the damage, or null when it has none */
    @Nullable
    public static ForeignMappings.WeaponProfile profile(DamageSource source)
    {
        return ModCommonConfig.modCompatibilityMappings() ? ForeignMappings.weapon(ids(source)).orElse(null) : null;
    }

    /** What a foreign shot does to a driveable part: by its mapped ballistics, else by the damage it was dealt with. */
    public static float damageOnPart(@Nullable ForeignMappings.WeaponProfile weapon, float amount, ResolvedArmorHit armor, boolean armourPiercing, boolean normalizedHealth)
    {
        double multiplier = ModCommonConfig.foreignWeaponVehicleDamageMultiplier();
        if (weapon == null)
            return damageBehindArmor(amount, armor.effectiveArmorMm(), armourPiercing, ModCommonConfig.foreignWeaponPenetrationPerDamage(), multiplier);
        return mappedDamage(weapon, amount, armor, normalizedHealth, ModCommonConfig.heatDamageReference(), multiplier);
    }

    /**
     * Resolves a mapped weapon as a round of Flan's own: its penetration against the plate, then kinetic damage
     * from its mass and speed. Without a speed it keeps the damage the other mod dealt.
     */
    static float mappedDamage(ForeignMappings.WeaponProfile weapon, float amount, ResolvedArmorHit armor, boolean normalizedHealth, double heatDamageReference, double multiplier)
    {
        if (amount <= 0F || !Float.isFinite(amount))
            return 0F;
        float mass = weapon.velocityMs() > 0F ? weapon.massGrams() : 0F;
        VehicleProjectileDamageResolver.Result result = VehicleProjectileDamageResolver.resolve(normalizedHealth, mass, amount, weapon.velocityMs() / 20D, armor,
            weapon.penetrationMm() > 0F ? weapon.penetrationMm() : null, weapon.heat() ? weapon.explosiveKg() : 0F, heatDamageReference);
        return (float) Math.max(0D, result.damage() * multiplier);
    }

    /** TACZ bullets report their ammunition through a public getter; nothing else is known to. */
    @Nullable
    private static String reportedAmmo(Entity projectile)
    {
        Method getter = AMMO_ID_GETTERS.get(projectile.getClass());
        if (getter == NO_GETTER)
            return null;
        try
        {
            Object id = getter.invoke(projectile);
            return id == null ? null : id.toString();
        }
        catch (ReflectiveOperationException | RuntimeException e)
        {
            return null;
        }
    }

    /**
     * What a foreign shot does to a driveable part behind the given armour.
     *
     * @param amount            damage the other mod dealt
     * @param effectiveArmorMm  line-of-sight thickness of the plate struck, or 0 when the part is unarmoured
     * @param armourPiercing    whether the damage bypasses armour on living targets
     * @param penetrationPerDmg millimetres of penetration credited per point of damage
     * @param damageMultiplier  scale applied to damage that gets through
     * @return the damage to apply, or 0 when the plate stops the shot
     */
    public static float damageBehindArmor(float amount, float effectiveArmorMm, boolean armourPiercing, double penetrationPerDmg, double damageMultiplier)
    {
        if (amount <= 0F || !Float.isFinite(amount))
            return 0F;
        if (effectiveArmorMm > 0F && Float.isFinite(effectiveArmorMm))
        {
            double penetration = amount * penetrationPerDmg * (armourPiercing ? ARMOUR_PIERCING_FACTOR : 1F);
            if (penetration < effectiveArmorMm)
                return 0F;
        }
        return (float) Math.max(0D, amount * damageMultiplier);
    }

    /** Lock-on class of a foreign entity, with tags taking precedence over the type it reports or the name its mod gave it. */
    public static boolean isLockOnVehicle(EntityType<?> type, boolean likeVehicle)
    {
        return type.is(LOCK_ON_VEHICLES) || likeVehicle && !type.is(LOCK_ON_PLANES);
    }

    /** Lock-on class of a foreign entity, with tags taking precedence over the type it reports or the name its mod gave it. */
    public static boolean isLockOnPlane(EntityType<?> type, boolean likePlane)
    {
        return type.is(LOCK_ON_PLANES) || likePlane && !type.is(LOCK_ON_VEHICLES);
    }

    private static Method noGetter()
    {
        try
        {
            return Object.class.getMethod("hashCode");
        }
        catch (NoSuchMethodException e)
        {
            throw new IllegalStateException(e);
        }
    }

    /** Flan's own rounds, thrown weapons and vehicles resolve through the shooting pipeline instead. */
    private static boolean isOwn(DamageSource source)
    {
        if (FlanDamageSources.isShootableDamage(source) || source.is(FlanDamageSources.MELEE) || source.is(FlanDamageSources.EXPLOSION))
            return true;
        return isOwnEntity(source.getDirectEntity());
    }

    private static boolean isOwnEntity(@Nullable Entity entity)
    {
        return entity != null && FlansMod.MOD_ID.equals(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getNamespace());
    }
}
