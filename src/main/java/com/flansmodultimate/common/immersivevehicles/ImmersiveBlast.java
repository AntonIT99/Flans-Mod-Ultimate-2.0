package com.flansmodultimate.common.immersivevehicles;

import com.flansmodultimate.common.explosions.DriveableBlast;
import com.flansmodultimate.common.explosions.ExplosionScaling;
import com.flansmodultimate.common.explosions.FlanExplosion;
import com.flansmodultimate.common.types.DamageStats;
import com.flansmodultimate.config.ModCommonConfig;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.server.level.ServerLevel;

/**
 * What an explosive bullet of Immersive Vehicles does to Flan's driveables. The other mod breaks the blocks, hurts its
 * own vehicles and living entities and shows the effects itself.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ImmersiveBlast
{
    /** Hurts the driveables in reach of an explosion of the other mod. */
    public static void detonate(Object explosion)
    {
        if (ImmersiveHooks.isDisabled())
            return;
        try
        {
            if (!(ImmersiveHooks.get(ImmersiveHooks.get(explosion, "world"), "world") instanceof ServerLevel level))
                return;
            FlanExplosion.Stats stats = stats(explosion);
            if (stats.blastRadius() > 0F)
                DriveableBlast.detonate(level, ImmersiveHooks.vector(ImmersiveHooks.get(explosion, "position")), null,
                    ImmersiveHooks.unwrap(ImmersiveHooks.get(explosion, "entityResponsible")), stats);
        }
        catch (ImmersiveHooks.HookException e)
        {
            ImmersiveHooks.disable(e);
        }
    }

    /** The other mod authors damage and radius but no charge, which armour is measured against: it follows from the radius. */
    private static FlanExplosion.Stats stats(Object explosion)
    {
        float radius = (float) ImmersiveHooks.number(explosion, "blastRadiusXZ");
        DamageStats blast = damage(explosion, (float) ModCommonConfig.foreignWeaponVehicleDamageMultiplier());
        float charge = ExplosionScaling.chargeForBlastRadius(radius, ModCommonConfig.get().newDamageSystemBlastRadiusReference());
        return new FlanExplosion.Stats(0F, 0F, radius, blast, 0F, 0F, new DamageStats(), charge);
    }

    static DamageStats damage(Object explosion, float multiplier)
    {
        float general = (float) ImmersiveHooks.number(explosion, "blastDamage");
        float vehicles = authored(explosion, "blastDamageVsVehicles", general);
        DamageStats blast = new DamageStats();
        blast.setDamage(general * multiplier);
        blast.setReadDamage(true);
        blast.setDamageVsVehicles(authored(explosion, "blastDamageVsGround", vehicles) * multiplier);
        blast.setReadDamageVsVehicles(true);
        blast.setDamageVsPlanes(authored(explosion, "blastDamageVsAircraft", vehicles) * multiplier);
        blast.setReadDamageVsPlanes(true);
        blast.calculate();
        return blast;
    }

    private static float authored(Object explosion, String field, float otherwise)
    {
        float value = (float) ImmersiveHooks.number(explosion, field);
        return value == 0F ? otherwise : value;
    }
}
