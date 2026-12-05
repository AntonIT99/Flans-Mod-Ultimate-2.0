package com.flansmodultimate.common;

import com.flansmodultimate.common.entity.Bullet;
import com.flansmodultimate.common.guns.FiredShot;
import com.flansmodultimate.config.ModCommonConfig;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Lets Flan's rounds speak the language of other mods' vehicles and armour, by registry id alone so that none of
 * them has to be installed or compiled against.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ForeignTargets
{
    private static final String SUPERB_WARFARE = "superbwarfare";
    private static final ResourceLocation TACZ_BULLET_RESISTANCE = ResourceLocation.fromNamespaceAndPath("tacz", "tacz.bullet_resistance");
    private static final ResourceLocation SUPERB_WARFARE_BULLET_RESISTANCE = ResourceLocation.fromNamespaceAndPath(SUPERB_WARFARE, "bullet_resistance");
    /** Share of a bullet that full Superb Warfare bullet resistance stops, as for that mod's own gunfire. */
    static final float SUPERB_WARFARE_RESISTANCE_SHARE = 0.8F;

    /** How Superb Warfare's per-vehicle damage rules see a round. */
    @Getter
    @RequiredArgsConstructor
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
            this(ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(SUPERB_WARFARE, path)));
        }
    }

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

    /** The damage a round deals a non-living target with: another mod's own type where its vehicles tell rounds apart by it. */
    public static DamageSource damageSource(Level level, Entity target, FiredShot shot, @Nullable Bullet bullet, Vec3 hit)
    {
        if (target instanceof LivingEntity || !ModCommonConfig.superbWarfareVehicleDamageTypes()
            || !SUPERB_WARFARE.equals(BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).getNamespace()))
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
        AttributeInstance instance = attribute == null ? null : entity.getAttribute(attribute);
        return instance == null ? 0D : instance.getValue();
    }
}
