package com.flansmodultimate.common.tracksrivets;

import com.flansmodultimate.common.explosions.DriveableBlast;
import com.flansmodultimate.common.explosions.ExplosionScaling;
import com.flansmodultimate.common.explosions.FlanExplosion;
import com.flansmodultimate.common.types.DamageStats;
import com.flansmodultimate.config.CommonConfigSnapshot;
import com.flansmodultimate.config.ModCommonConfig;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.concurrent.atomic.AtomicReference;

/** What a high-explosive burst of Tracks &amp; Rivets does to Flan's driveables. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TankShellBlast
{
    /** The other mod rates a 75 mm high-explosive shell, which holds about 0.7 kg TNT, at 4. */
    static final double KG_TNT_PER_STRENGTH = 0.17D;

    /** Explosive of the mine or grenade that is going off, in kg TNT, until its burst takes it. */
    private static final AtomicReference<Float> ANNOUNCED = new AtomicReference<>();

    /**
     * Notes the explosive of a mine or grenade whose burst follows. The strength of that burst only rates its splinters,
     * which says nothing about a mine: a Teller mine has eight times the explosive of a 75 mm shell.
     */
    public static void announce(Object charge)
    {
        double tnt = TracksRivetsHooks.tnt(charge);
        ANNOUNCED.set(Double.isFinite(tnt) && tnt > 0D ? (float) tnt : null);
    }

    /** Hurts the driveables in reach of a burst of the given strength on the other mod's scale. */
    public static void detonate(ServerLevel level, Vec3 at, @Nullable Entity direct, @Nullable Entity owner, double strength)
    {
        Float announced = ANNOUNCED.getAndSet(null);
        float charge = announced != null ? announced : chargeKg(strength);
        if (charge > 0F)
            DriveableBlast.detonate(level, at, direct, owner, stats(charge));
    }

    static float chargeKg(double strength)
    {
        return Double.isFinite(strength) && strength > 0D ? (float) (strength * KG_TNT_PER_STRENGTH) : 0F;
    }

    private static FlanExplosion.Stats stats(float charge)
    {
        CommonConfigSnapshot config = ModCommonConfig.get();
        DamageStats blast = new DamageStats();
        blast.setDamage(ExplosionScaling.blastDamage(config.newDamageSystemExplosiveDamageReference(), charge));
        blast.calculate();
        return new FlanExplosion.Stats(0F, 0F, ExplosionScaling.blastRadius(config.newDamageSystemBlastRadiusReference(), charge), blast, 0F, 0F, new DamageStats(), charge);
    }
}
