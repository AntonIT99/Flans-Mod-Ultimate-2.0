package com.flansmodultimate.common;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.config.ModCommonConfig;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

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
 * no damage type of their own.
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

    /** @return whether the damage is an ordinary attack by someone holding a configured hitscan weapon */
    public static boolean isHitscan(DamageSource source)
    {
        Entity attacker = source.getEntity();
        if (!(attacker instanceof LivingEntity living) || source.getDirectEntity() != attacker || source.is(DamageTypeTags.IS_EXPLOSION))
            return false;
        return isHitscanWeapon(living.getMainHandItem()) || isHitscanWeapon(living.getOffhandItem());
    }

    public static boolean isHitscanWeapon(ItemStack stack)
    {
        return !stack.isEmpty() && matches(ModCommonConfig.foreignHitscanWeapons(), BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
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

    /** Lock-on class of a foreign entity, with tags taking precedence over the name its mod gave it. */
    public static boolean isLockOnVehicle(EntityType<?> type, boolean namedVehicle)
    {
        return type.is(LOCK_ON_VEHICLES) || namedVehicle && !type.is(LOCK_ON_PLANES);
    }

    /** Lock-on class of a foreign entity, with tags taking precedence over the name its mod gave it. */
    public static boolean isLockOnPlane(EntityType<?> type, boolean namedPlane)
    {
        return type.is(LOCK_ON_PLANES) || namedPlane && !type.is(LOCK_ON_VEHICLES);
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
