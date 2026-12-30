package com.flansmodultimate.common.blockfront;

import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.guns.ShootingHelper;
import com.flansmodultimate.common.raytracing.hits.DriveableHit;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.config.ForeignMappings;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.platform.PlatformEnvironment;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Lets the bullets of BlockFront meet Flan's driveables. That mod traces them on the shooter's client and looks for
 * living entities and its own vehicles only, so without this they fly through a driveable.
 *
 * <p>
 * Works in worlds the player hosts, never on a dedicated server: there that mod compares every reported hit with its
 * own trace to catch cheaters, and a hit it cannot follow must not reach it.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class BlockFrontRounds
{
    /** How far behind the reported point the driveable is searched for, in blocks, as it may have moved on since. */
    private static final double SEARCH_BEHIND = 4D;
    private static final double TICKS_PER_SECOND = 20D;

    /** A driveable on a bullet's way and the point where its hull is met. */
    public record Contact(Driveable driveable, Vec3 at)
    {}

    /** @return the first driveable the bullet meets on this stretch, or null when it flies on */
    @Nullable
    public static Contact contact(LivingEntity shooter, Vec3 from, Vec3 to)
    {
        Level level = shooter.level();
        if (from.distanceToSqr(to) < 1.0E-12D || level.isClientSide && PlatformEnvironment.currentServer() == null)
            return null;
        AABB around = new AABB(from, to).inflate(DriveableType.getMaxBulletDetectionRadius());
        List<Driveable> driveables = level.getEntitiesOfClass(Driveable.class, around, driveable -> !driveable.isRemoved() && driveable.getConfigType() != null && !driveable.isAboard(shooter));
        if (driveables.isEmpty() || BlockFrontVehicles.ask(BlockFrontHooks::areHitsVerified).orElse(true))
            return null;
        return driveables.stream().flatMap(driveable -> firstHit(driveable, from, to).stream()).map(hit -> new Contact(hit.getDriveable(), hit.getHitPosition()))
            .min(Comparator.comparingDouble(contact -> contact.at().distanceToSqr(from))).orElse(null);
    }

    /**
     * The contact as that mod reports its hits.
     *
     * @param lostPower what the bullet has lost on its way, on that mod's scale
     * @return the hit, or null when it cannot be reported
     */
    @Nullable
    public static Object report(Contact contact, LivingEntity shooter, float lostPower)
    {
        return BlockFrontVehicles.ask(hooks -> hooks.newHit(contact.driveable().getId(), lostPower, shooter.getDirection(), contact.at())).orElse(null);
    }

    /**
     * Resolves a reported hit on the server when it is on a driveable.
     *
     * @return whether it was on one, and that mod has nothing left to do with it
     */
    public static boolean resolve(Level level, LivingEntity shooter, Object hit, ItemStack gun)
    {
        if (level.isClientSide)
            return false;
        Entity struck = BlockFrontVehicles.ask(hooks -> level.getEntity(hooks.hitEntityId(hit))).orElse(null);
        if (!(struck instanceof Driveable driveable) || driveable.getConfigType() == null)
            return false;
        BlockFrontVehicles.ask(hooks -> hooks.hitPosition(hit)).ifPresent(at -> strike(level, shooter, driveable, at, gun));
        return true;
    }

    private static void strike(Level level, LivingEntity shooter, Driveable driveable, Vec3 at, ItemStack gun)
    {
        // A gun without a mapping has no known ballistics, so its bullets stop at the hull and leave no mark.
        ForeignMappings.WeaponProfile round = ModCommonConfig.modCompatibilityMappings() ? ForeignMappings.weapon(List.of(BuiltInRegistries.ITEM.getKey(gun.getItem()).toString())).orElse(null) : null;
        Vec3 eye = shooter.getEyePosition();
        double distance = eye.distanceTo(at);
        if (round == null || distance < 1.0E-6D)
            return;
        firstHit(driveable, eye, at.add(at.subtract(eye).scale(SEARCH_BEHIND / distance)))
            .ifPresent(hit -> driveable.hurtByForeignRound(hit, damageSource(level, shooter), round, ShootingHelper.getKineticDamage(round.massGrams(), round.velocityMs() / TICKS_PER_SECOND)));
    }

    private static Optional<DriveableHit> firstHit(Driveable driveable, Vec3 from, Vec3 to)
    {
        return driveable.attackFromBullet(from, to.subtract(from)).stream().filter(DriveableHit.class::isInstance).map(DriveableHit.class::cast).findFirst();
    }

    /** That mod's own kind of bullet damage where it has one. */
    private static DamageSource damageSource(Level level, LivingEntity shooter)
    {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(BlockFrontRelease.MOD_ID, "bullet");
        return level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolder(ResourceKey.create(Registries.DAMAGE_TYPE, id)).map(type -> new DamageSource(type, shooter))
            .orElseGet(() -> new DamageSource(level.damageSources().generic().typeHolder(), shooter));
    }
}
