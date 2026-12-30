package com.flansmodultimate.common;

import com.flansmodultimate.common.blockfront.BlockFrontVehicles;
import com.flansmodultimate.common.driveables.armor.ExplosionVehicleDamageResolver;
import com.flansmodultimate.common.driveables.armor.VehicleHealthScaler;
import com.flansmodultimate.config.ForeignMappings;
import com.flansmodultimate.config.ModCommonConfig;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** What a Flan explosion does to a vehicle of another mod that takes no ordinary damage, by the armour it is mapped to. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ForeignBlast
{
    private static final Vec3 FROM_ABOVE = new Vec3(0D, -1D, 0D);

    /** @return the distance from the burst to the nearest side of the vehicle, 0 inside it */
    public static double distance(Entity vehicle, Vec3 center)
    {
        return nearest(vehicle.getBoundingBox(), center).distanceTo(center);
    }

    /**
     * Hurts a vehicle of BlockFront with a blast.
     *
     * @param attacker      who set the explosion off, or null
     * @param chargeKg      the charge in kg TNT equivalent
     * @param blast         damage of the pressure wave before armour
     * @param fragmentation damage of the fragments before armour
     * @return whether the vehicle was hurt; an unmapped one never is, as its armour is unknown
     */
    public static boolean hurt(Entity vehicle, @Nullable Entity attacker, Vec3 center, float chargeKg, float blast, float fragmentation)
    {
        ForeignMappings.VehicleProfile profile = ModCommonConfig.modCompatibilityMappings()
            ? ForeignMappings.vehicle(BuiltInRegistries.ENTITY_TYPE.getKey(vehicle.getType()).toString()).orElse(null) : null;
        if (profile == null)
            return false;
        float health = VehicleHealthScaler.resolveSingle(true, profile.massKg(), 0F, ModCommonConfig.realisticVehicleHealthScale()).health();
        if (health <= 0F || !Float.isFinite(health))
            return false;
        AABB box = vehicle.getBoundingBox();
        ExplosionVehicleDamageResolver.DamageChannels channels = ExplosionVehicleDamageResolver.resolve(plateMm(profile, box, vehicle.getYRot(), center), chargeKg > 0F ? chargeKg : null,
            distance(vehicle, center), blast, fragmentation, ModCommonConfig.armoredBlastResistanceKPaPerMm(), ModCommonConfig.minimumBlastDistanceMeters());
        return BlockFrontVehicles.hurt(vehicle, attacker, Mth.clamp(channels.totalDamage() / health, 0F, 1F) * BlockFrontVehicles.maxHealth(vehicle));
    }

    /** The authored thickness of the plate that faces the burst. */
    static float plateMm(ForeignMappings.VehicleProfile profile, AABB box, float yawDegrees, Vec3 center)
    {
        Vec3 struck = nearest(box, center);
        Vec3 towards = struck.subtract(center);
        // A burst inside the box has gone off on top of the hull, between it and the turret.
        Vec3 direction = towards.lengthSqr() < 1.0E-6D ? FROM_ABOVE : towards;
        // At a right angle the line of sight is the plate's own thickness.
        return ForeignTargets.armorHit(profile, direction, yawDegrees, 0D, ForeignTargets.onTurret(box.minY, box.getYsize(), struck.y)).effectiveArmorMm();
    }

    private static Vec3 nearest(AABB box, Vec3 point)
    {
        return new Vec3(Mth.clamp(point.x, box.minX, box.maxX), Mth.clamp(point.y, box.minY, box.maxY), Mth.clamp(point.z, box.minZ, box.maxZ));
    }
}
