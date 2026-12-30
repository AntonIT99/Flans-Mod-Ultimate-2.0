package com.flansmodultimate.common;

import com.flansmodultimate.common.blockfront.BlockFrontVehicles;
import com.flansmodultimate.common.driveables.armor.*;
import com.flansmodultimate.common.entity.Bullet;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.guns.FiredShot;
import com.flansmodultimate.config.ForeignMappings;
import com.flansmodultimate.config.ModCommonConfig;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Method;

/**
 * Lets Flan's rounds speak the language of other mods' vehicles and armour, by registry id and reflection alone so
 * that none of them has to be installed or compiled against.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ForeignTargets
{
    private static final String SUPERB_WARFARE = ForeignVehicles.SUPERB_WARFARE;
    private static final ResourceLocation TACZ_BULLET_RESISTANCE = ResourceLocation.fromNamespaceAndPath("tacz", "tacz.bullet_resistance");
    private static final ResourceLocation SUPERB_WARFARE_BULLET_RESISTANCE = ResourceLocation.fromNamespaceAndPath(SUPERB_WARFARE, "bullet_resistance");
    /** Share of a bullet that full Superb Warfare bullet resistance stops, as for that mod's own gunfire. */
    static final float SUPERB_WARFARE_RESISTANCE_SHARE = 0.8F;
    /** Share of a mapped vehicle's height above which a hit counts as on the turret. */
    static final double TURRET_HEIGHT_SHARE = 0.6D;
    private static final Method NO_GETTER = noGetter();
    /** Vehicles of other mods are not living entities, but those worth mapping still report a maximum health. */
    private static final ClassValue<Method> MAX_HEALTH_GETTERS = new ClassValue<>()
    {
        @Override
        protected Method computeValue(Class<?> type)
        {
            try
            {
                Method method = type.getMethod("getMaxHealth");
                Class<?> result = method.getReturnType();
                return method.getParameterCount() == 0 && (result == float.class || result == double.class || Number.class.isAssignableFrom(result)) ? method : NO_GETTER;
            }
            catch (NoSuchMethodException | SecurityException e)
            {
                return NO_GETTER;
            }
        }
    };

    /** How Superb Warfare's per-vehicle damage rules see a round. */
    @Getter
    public enum RoundClass
    {
        /** Ordinary gunfire: armoured vehicles ignore it. */
        SMALL_ARMS("gunfire"),
        /** Armour-bypassing gunfire: armoured vehicles take a share of it. */
        ARMOUR_PIERCING("gunfire_absolute"),
        /** A cannon shell's direct hit. */
        SHELL("projectile_hit");

        private final ResourceKey<DamageType> damageType;

        RoundClass(String path)
        {
            this.damageType = ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(SUPERB_WARFARE, path));
        }
    }

    /** The damage source and amount a round is delivered to a non-living target with. */
    public record Delivery(DamageSource source, float damage)
    {}

    /**
     * Sorts a round by what it penetrates on impact.
     *
     * @param penetrationMm  penetration in millimetres on impact, or 0 when the round has no rating
     * @param chemicalEnergy whether the round is HEAT or HESH, a shell however little it penetrates
     * @return the class, or null for an unrated round, which cannot be told apart
     */
    @Nullable
    public static RoundClass classify(float penetrationMm, boolean chemicalEnergy, double armourPiercingMm, double shellMm)
    {
        if (penetrationMm <= 0F || !Float.isFinite(penetrationMm))
            return null;
        if (penetrationMm < armourPiercingMm)
            return RoundClass.SMALL_ARMS;
        return chemicalEnergy || penetrationMm >= shellMm ? RoundClass.SHELL : RoundClass.ARMOUR_PIERCING;
    }

    /**
     * How a round reaches a non-living target of another mod. A vehicle mapped to a category is resolved by Flan's
     * own model against that category's armour, and loses the share of its health the category's vehicle would
     * lose. Any other target of Superb Warfare or its add-ons takes the round under that mod's damage types.
     */
    public static Delivery deliver(Level level, Entity target, FiredShot shot, @Nullable Bullet bullet, Vec3 hit, Vec3 motion, float damage)
    {
        if (target instanceof LivingEntity)
            return new Delivery(shot.getDamageSource(level, bullet), damage);
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).toString();
        ForeignMappings.VehicleProfile profile = ModCommonConfig.modCompatibilityMappings() ? ForeignMappings.vehicle(id).orElse(null) : null;
        float maxHealth = profile == null ? 0F : maxHealth(target);
        if (maxHealth > 0F && level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).containsKey(FlanDamageSources.SHOOTABLE_RESOLVED))
        {
            float share = healthShare(level, profile, target, shot, hit, motion, damage);
            if (share >= 0F)
                return new Delivery(shot.getDamageSource(level, bullet, FlanDamageSources.SHOOTABLE_RESOLVED), share * maxHealth);
        }
        // The health of these vehicles is on a scale of its own, so a round that cannot be resolved must not count at face value.
        return new Delivery(damageSource(level, target, shot, bullet, hit), BlockFrontVehicles.isVehicle(target) ? 0F : damage);
    }

    /** @return the share of the mapped vehicle's health the round takes, or a negative value when it cannot be resolved */
    private static float healthShare(Level level, ForeignMappings.VehicleProfile profile, Entity target, FiredShot shot, Vec3 hit, Vec3 motion, float damage)
    {
        float health = VehicleHealthScaler.resolveSingle(true, profile.massKg(), 0F, ModCommonConfig.realisticVehicleHealthScale()).health();
        if (health <= 0F || !Float.isFinite(health) || motion.lengthSqr() < 1.0E-12D)
            return -1F;
        boolean heat = shot.getBulletType().isHeat();
        ResolvedArmorHit armor = armorHit(profile, motion, target.getYRot(), ModCommonConfig.maxArmorImpactAngleDeg(), onTurret(target.getBoundingBox().minY, target.getBbHeight(), hit.y));
        float penetration = shot.getPenetrationAt(level, hit);
        VehicleProjectileDamageResolver.Result result = VehicleProjectileDamageResolver.resolve(true, shot.getProjectileMass(), damage, shot.getImpactVelocity(level, hit), armor,
            penetration > 0F && Float.isFinite(penetration) ? penetration : null, heat ? Driveable.shapedChargeKg(shot, shot.getBulletType()) : 0F, ModCommonConfig.heatDamageReference());
        return Math.min(1F, Math.max(0F, result.damage()) / health);
    }

    /**
     * The plate of a mapped vehicle that a round flying along {@code motion} meets, and its line-of-sight
     * thickness. The vehicle's hull and turret are taken to face where the entity looks.
     */
    static ResolvedArmorHit armorHit(ForeignMappings.VehicleProfile profile, Vec3 motion, float yawDegrees, double maxImpactAngleDeg, boolean onTurret)
    {
        Vec3 local = motion.normalize().yRot((float) Math.toRadians(yawDegrees));
        // Entities look along +Z in their own frame; armour facings take the front as -Z.
        Vec3 direction = new Vec3(-local.x, local.y, -local.z);
        EnumArmorFacing facing = EnumArmorFacing.fromOutwardNormal(direction.reverse());
        ArmorPlate plate = profile.plate(facing, onTurret);
        Vec3 normal = VehicleArmorResolver.virtualNormal(facing, plate.slopeDeg());
        double cosine = Mth.clamp(-direction.dot(normal), 0D, 1D);
        double angle = Math.min(Math.toDegrees(Math.acos(cosine)), maxImpactAngleDeg);
        float effective = plate.isArmoured() ? (float) (plate.thicknessMm() / Math.cos(Math.toRadians(angle))) : 0F;
        return new ResolvedArmorHit(null, facing, plate, normal, (float) angle, effective);
    }

    /** Other mods' vehicles expose no parts, so the upper part of the bounding box is taken for the turret. */
    static boolean onTurret(double minY, double height, double hitY)
    {
        return height > 0D && (hitY - minY) / height >= TURRET_HEIGHT_SHARE;
    }

    private static float maxHealth(Entity entity)
    {
        if (BlockFrontVehicles.isVehicle(entity))
            return BlockFrontVehicles.maxHealth(entity);
        Method getter = MAX_HEALTH_GETTERS.get(entity.getClass());
        if (getter == NO_GETTER)
            return 0F;
        try
        {
            float value = getter.invoke(entity) instanceof Number number ? number.floatValue() : 0F;
            return Float.isFinite(value) ? value : 0F;
        }
        catch (ReflectiveOperationException | RuntimeException e)
        {
            return 0F;
        }
    }

    /** The damage a round deals a non-living target with: another mod's own type where its vehicles tell rounds apart by it. */
    public static DamageSource damageSource(Level level, Entity target, FiredShot shot, @Nullable Bullet bullet, Vec3 hit)
    {
        if (target instanceof LivingEntity || !ModCommonConfig.superbWarfareVehicleDamageTypes() || !ForeignVehicles.isSuperbWarfare(target))
            return shot.getDamageSource(level, bullet);
        boolean chemicalEnergy = shot.getBulletType().isHeat() || shot.getBulletType().isHesh();
        RoundClass roundClass = classify(shot.getPenetrationAt(level, hit), chemicalEnergy, ModCommonConfig.superbWarfareArmorPiercingPenetration(), ModCommonConfig.superbWarfareShellPenetration());
        if (roundClass == null || !level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).containsKey(roundClass.getDamageType()))
            return shot.getDamageSource(level, bullet);
        return shot.getDamageSource(level, bullet, roundClass.getDamageType());
    }

    /** Applies the bullet resistance other mods' armour grants, as those mods apply it to their own bullets. */
    public static float resistBullet(LivingEntity entity, float amount)
    {
        return resisted(amount, attribute(entity, TACZ_BULLET_RESISTANCE), attribute(entity, SUPERB_WARFARE_BULLET_RESISTANCE));
    }

    static float resisted(float amount, double taczResistance, double superbWarfareResistance)
    {
        double tacz = clamp(taczResistance);
        double superbWarfare = clamp(superbWarfareResistance);
        return (float) (amount * (1D - tacz) * (1D - SUPERB_WARFARE_RESISTANCE_SHARE * superbWarfare));
    }

    private static double clamp(double value)
    {
        return Double.isFinite(value) ? Math.max(0D, Math.min(1D, value)) : 0D;
    }

    private static double attribute(LivingEntity entity, ResourceLocation id)
    {
        Attribute attribute = BuiltInRegistries.ATTRIBUTE.get(id);
        AttributeInstance instance = attribute == null ? null : entity.getAttribute(BuiltInRegistries.ATTRIBUTE.wrapAsHolder(attribute));
        return instance == null ? 0D : instance.getValue();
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
}
