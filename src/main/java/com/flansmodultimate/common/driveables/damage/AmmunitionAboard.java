package com.flansmodultimate.common.driveables.damage;

import com.flansmodultimate.common.explosions.ExplosionScaling;
import com.flansmodultimate.common.explosions.FlanExplosion;
import com.flansmodultimate.common.item.ShootableItem;
import com.flansmodultimate.common.types.DamageStats;
import com.flansmodultimate.common.types.ShootableType;
import com.flansmodultimate.config.CommonConfigSnapshot;
import com.flansmodultimate.config.ModCommonConfig;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * The rounds among the item stacks a machine carries.
 *
 * @param charges
 *            explosive rounds' worth: every shell, missile and bomb counts in full, and every round in a magazine or belt
 *            without a charge counts for a little
 * @param explosivesKg
 *            their explosives in kg TNT
 */
public record AmmunitionAboard(float charges, float explosivesKg)
{
    public static final AmmunitionAboard NONE = new AmmunitionAboard(0F, 0F);

    public static AmmunitionAboard of(Iterable<ItemStack> stacks)
    {
        float charges = 0F;
        float explosives = 0F;
        for (ItemStack stack : stacks)
        {
            if (stack.isEmpty() || !(stack.getItem() instanceof ShootableItem item) || item.getConfigType() == null)
                continue;
            ShootableType type = item.getConfigType();
            int rounds = Math.max(0, ShootableItem.getTotalRounds(stack));
            charges += WreckLoad.charges(rounds, type.getExplosiveMass() > 0F || type.getExplosionRadius() > 0F);
            explosives += AmmoDetonation.roundChargeKg(type.getExplosiveMass(), type.getExplosionRadius()) * rounds;
        }
        return new AmmunitionAboard(charges, explosives);
    }

    /** The explosives aboard go off at once. They break no blocks, which only a pack's own death explosion may. Server side. */
    public void detonate(Entity machine, @Nullable LivingEntity attacker, Vec3 centre)
    {
        explode(machine, attacker, centre, AmmoDetonation.burstChargeKg(explosivesKg));
    }

    /** As {@link #detonate}, for a magazine in which far more goes off together. */
    public void detonateMagazine(Entity machine, @Nullable LivingEntity attacker, Vec3 centre)
    {
        explode(machine, attacker, centre, AmmoDetonation.magazineChargeKg(explosivesKg));
    }

    // The explosion takes place in the constructor, as every one of Flan's does.
    @SuppressWarnings("java:S1848")
    private static void explode(Entity machine, @Nullable LivingEntity attacker, Vec3 centre, float chargeKg)
    {
        if (chargeKg <= 0F)
            return;
        CommonConfigSnapshot config = ModCommonConfig.get();
        DamageStats blast = new DamageStats();
        blast.setDamage(ExplosionScaling.blastDamage(config.newDamageSystemExplosiveDamageReference(), chargeKg));
        blast.calculate();
        FlanExplosion.Stats stats = new FlanExplosion.Stats(ExplosionScaling.craterRadius(config.newDamageSystemExplosiveRadiusReference(), chargeKg), 1F,
            ExplosionScaling.blastRadius(config.newDamageSystemBlastRadiusReference(), chargeKg), blast, 0F, 0F, new DamageStats(), chargeKg);
        new FlanExplosion(machine.level(), machine, attacker, centre.x, centre.y, centre.z, stats, false, true, false, 8, 4, false);
    }
}
