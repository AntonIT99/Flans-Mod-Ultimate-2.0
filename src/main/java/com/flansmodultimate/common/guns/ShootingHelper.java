package com.flansmodultimate.common.guns;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.FlansModSounds;
import com.flansmodultimate.api.parts.IFlanPartTarget;
import com.flansmodultimate.common.FlanParticles;
import com.flansmodultimate.common.ForeignTargets;
import com.flansmodultimate.common.abilities.AbilityBarrier;
import com.flansmodultimate.common.abilities.BarrierShells;
import com.flansmodultimate.common.blockfront.BlockFrontVehicles;
import com.flansmodultimate.common.driveables.DriveablePart;
import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.driveables.EnumWeaponType;
import com.flansmodultimate.common.driveables.armor.ResolvedVehicleArmor;
import com.flansmodultimate.common.driveables.damage.VehicleProjectileImpact;
import com.flansmodultimate.common.driveables.parts.PartBody;
import com.flansmodultimate.common.entity.*;
import com.flansmodultimate.common.explosions.FlanExplosion;
import com.flansmodultimate.common.guns.handler.ShootingHandler;
import com.flansmodultimate.common.guns.penetration.PenetrableBlock;
import com.flansmodultimate.common.guns.penetration.PenetrationLoss;
import com.flansmodultimate.common.immersivevehicles.ImmersiveArmor;
import com.flansmodultimate.common.immersivevehicles.ImmersiveVehicles;
import com.flansmodultimate.common.item.ShootableItem;
import com.flansmodultimate.common.medicine.Bleeding;
import com.flansmodultimate.common.raytracing.LagCompensation;
import com.flansmodultimate.common.raytracing.MovingBlockImpulse;
import com.flansmodultimate.common.raytracing.Raytracer;
import com.flansmodultimate.common.raytracing.hits.*;
import com.flansmodultimate.common.tracksrivets.TankHits;
import com.flansmodultimate.common.types.*;
import com.flansmodultimate.common.world.ProtectedBlocks;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.hooks.ClientHooks;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.effects.*;
import com.flansmodultimate.network.client.gun.PacketHitMarker;
import com.flansmodultimate.platform.entity.EffectPlatform;
import com.flansmodultimate.platform.entity.EntityPlatform;
import com.flansmodultimate.util.ModUtils;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.*;

/**
 * Class containing a bunch of shooting related functions
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ShootingHelper
{
    public static final float ANGULAR_SPREAD_FACTOR = 0.0025F;
    /** Preserves the established infantry-damage baseline while larger projectiles scale geometrically. */
    public static final double KINETIC_DAMAGE_REFERENCE_MASS_GRAMS = 9D;
    /** How often one instant shot may glance off deflector shields */
    private static final int MAX_GLANCES = 4;

    /** Call this to fire bullets or grenades from a living entity holding a gun item (Server side) */
    public static void fireGun(@NotNull Level level, @NotNull LivingEntity shooter, @NotNull GunType gunType, @NotNull ShootableType shootableType, @NotNull ItemStack gunStack,
        @NotNull ItemStack shootableStack, @Nullable ItemStack otherHandStack, @NotNull ShootingHandler handler)
    {
        fireGun(level, shooter, gunType, shootableType, gunStack, shootableStack, otherHandStack, 1F, handler);
    }

    /**
     * As above, for a weapon whose shot leaves with only a share of its velocity, and of its damage unless that follows from the velocity anyway.
     *
     * @param power
     *            that share, such as how far a bow is drawn
     */
    @SuppressWarnings("java:S107") // The overload above with the one number it leaves out
    public static void fireGun(@NotNull Level level, @NotNull LivingEntity shooter, @NotNull GunType gunType, @NotNull ShootableType shootableType, @NotNull ItemStack gunStack,
        @NotNull ItemStack shootableStack, @Nullable ItemStack otherHandStack, float power, @NotNull ShootingHandler handler)
    {
        FireableGun fireableGun = new FireableGun(gunType, gunStack, shooter, otherHandStack, ModUtils.getEnumMovement(shooter), !shooter.onGround());
        fireableGun.multiplySpeed(power);
        fireableGun.multiplyDamage(power);
        fireableGun.fireFromHand(shooter, gunStack);

        fireWeapon(level, fireableGun, shootableType, gunType.getNumBullets(gunStack, shootableType), shooter.getEyePosition(0.0F), shooter.getLookAngle(), shooter, shooter,
            ShootableItem.getRoundsFired(shootableStack), handler);
    }

    /** Call this to fire bullets or grenades from a living entity controlling a deployed gun (Server side) */
    public static void fireGun(@NotNull Level level, @Nullable LivingEntity shooter, @NotNull DeployedGun deployedGun, @NotNull ShootableType shootableType, @NotNull ItemStack shootableStack,
        @NotNull ShootingHandler handler)
    {
        GunType gunType = deployedGun.getConfigType();

        fireWeapon(level, new FireableGun(gunType), shootableType, gunType.getNumBullets(null, shootableType), deployedGun.getShootingOrigin(), deployedGun.getShootingDirection(), deployedGun,
            shooter, ShootableItem.getRoundsFired(shootableStack), handler);
    }

    /**
     * Call this to fire bullets or grenades from any other weapon (Server side).
     *
     * <p>
     * This is the shared entry point: it decides how many projectiles leave the barrel and hands
     * each of them to {@link ShootableFactory}, so a mounted gun or a weapon bank fires exactly what
     * the same weapon fires in a player's hands.
     *
     * @param shot
     *            position in the magazine, which selects the round of a belt
     */
    public static void fireWeapon(@NotNull Level level, @NotNull FireableGun fireableGun, @NotNull ShootableType shootableType, int numShots, Vec3 shootingOrigin, Vec3 shootingDirection,
        @Nullable Entity shooter, @Nullable LivingEntity attacker, int shot, @NotNull ShootingHandler handler)
    {
        numShots = Math.max(1, numShots);
        // The one place a weapon and its ammunition meet on this path, so the
        // round's weapon modifiers are folded in here rather than at every caller.
        fireableGun.applyAmmunition(shootableType);

        if (shootableType instanceof BulletType bulletType)
        {
            fireBullets(level, new FiredShot(fireableGun, bulletType, shooter, attacker, shot), numShots, shootingOrigin, shootingDirection);
        }
        else
        {
            for (int i = 0; i < numShots; i++)
                level.addFreshEntity(ShootableFactory.createShootable(level, fireableGun, shootableType, shootingOrigin, shootingDirection, shooter, attacker, shot));
        }

        handler.onShoot();
    }

    /**
     * Releases ordnance without velocity relative to its carrier. Unlike an
     * ordinary shot, a bomb is always an entity and inherits the carrier's world
     * velocity before its configured gravity starts changing its motion.
     */
    public static void dropWeapon(@NotNull Level level, @NotNull FireableGun fireableGun, @NotNull ShootableType shootableType, int numShots, Vec3 origin, Vec3 direction, @Nullable Entity shooter,
        @Nullable LivingEntity attacker, int shot, @NotNull ShootingHandler handler)
    {
        numShots = Math.max(1, numShots);
        fireableGun.applyAmmunition(shootableType);
        Vec3 releaseVelocity = shooter == null ? Vec3.ZERO : shooter.getDeltaMovement();
        for (int i = 0; i < numShots; i++)
        {
            Shootable bomb = ShootableFactory.createShootable(level, fireableGun, shootableType, origin, direction, shooter, attacker, shot);
            bomb.setDeltaMovement(releaseVelocity);
            level.addFreshEntity(bomb);
        }
        handler.onShoot();
    }

    /** Call this to fire bullets from a shot that is already resolved (Server side) */
    public static void fireGun(@NotNull Level level, @NotNull FiredShot firedShot, int numBullets, Vec3 shootingOrigin, Vec3 shootingDirection, @NotNull ShootingHandler handler)
    {
        fireBullets(level, firedShot, Math.max(1, numBullets), shootingOrigin, shootingDirection);
        handler.onShoot();
    }

    /**
     * Spawns one shot per projectile the weapon fires at once.
     *
     * <p>
     * A weapon is hitscan only when nothing in the chain declares a muzzle velocity: not the
     * ammunition, not a per-ammunition override and not the weapon itself. Anything with a velocity
     * flies as a {@link Bullet} entity at that velocity. Depth charges always need a projectile to sink;
     * with no authored velocity they use the normal projectile fallback.
     */
    private static void fireBullets(@NotNull Level level, @NotNull FiredShot firedShot, int numBullets, Vec3 shootingOrigin, Vec3 shootingDirection)
    {
        boolean instant = !firedShot.getBulletType().isDepthCharge() && firedShot.getMuzzleVelocity(false) <= 0F;

        if (firedShot.getLaunchOrigin() == null)
            firedShot.setLaunchOrigin(shootingOrigin);
        firedShot.setCarrierSpeed(firedShot.getCausingEntity().map(shooter -> ShotInheritance.carrierSpeed(shooter, shootingDirection)).orElse(0D));
        for (int i = 0; i < numBullets; i++)
        {
            if (instant)
                createShot(level, firedShot, shootingOrigin, shootingDirection);
            else
                level.addFreshEntity(ShootableFactory.createBullet(level, firedShot, shootingOrigin, shootingDirection));
        }
        if (!level.isClientSide)
            firedShot.getCausingEntity().ifPresent(shooter -> MovingBlockImpulse.recoil(shooter, shootingOrigin, firedShot, shootingDirection, numBullets));
    }

    public record HitData(float penetratingPower, float lastHitPenAmount, boolean lastHitHeadshot, Set<DriveablePart> resolvedDriveableParts)
    {
        public HitData(float penetratingPower, float lastHitPenAmount, boolean lastHitHeadshot)
        {
            this(penetratingPower, lastHitPenAmount, lastHitHeadshot, new HashSet<>());
        }
    }

    public static HitData onHit(Level level, FiredShot shot, BulletHit bulletHit, Vec3 hit, Vec3 shootingMotion, HitData hitData, @Nullable Bullet bullet)
    {
        float penetratingPower = hitData.penetratingPower();
        float lastHitPenAmount = hitData.lastHitPenAmount();
        boolean lastHitHeadshot = hitData.lastHitHeadshot();
        boolean showHitMarker = false;

        BulletType bulletType = shot.getBulletType();
        Optional<ServerPlayer> playerOwner = shot.getPlayerAttacker();
        LivingEntity owner = shot.getAttacker().orElse(null);

        if (bulletHit instanceof DriveableHit driveableHit)
        {
            if (bulletType.isEntityHitSoundEnable() && !level.isClientSide)
                PacketPlaySound.sendSoundPacket(hit, bulletType.getHitSoundRange(), level.dimension(), bulletType.getHitSound(), true, null);

            driveableHit.getDriveable().setLastAtkEntity(owner);

            if (carriesFriend(driveableHit.getDriveable().getSeats(), owner))
                penetratingPower = 0F;
            else
            {
                HitData driveableHitData = driveableHit.getDriveable().bulletHit(shot, bulletType, driveableHit, hitData);
                penetratingPower = driveableHitData.penetratingPower();
                lastHitPenAmount = driveableHitData.lastHitPenAmount();
                lastHitHeadshot = driveableHitData.lastHitHeadshot();
            }

            if (bulletType.isCanSpotEntityDriveable())
                driveableHit.getDriveable().setEntityMarker(200);

            spawnHitDebugDot(level, hit, 0F, 0F, 1F);
            showHitMarker = true;
        }
        else if (bulletHit instanceof PlayerBulletHit playerHit)
        {
            if (bulletType.isEntityHitSoundEnable() && !level.isClientSide)
                PacketPlaySound.sendSoundPacket(hit, bulletType.getHitSoundRange(), level.dimension(), bulletType.getHitSound(), true, null);

            float prevPenetratingPower = penetratingPower;
            HitData playerHitData = playerHit.getHitbox().hitByBullet(shot, hitData, bullet, hit, shootingMotion);
            penetratingPower = playerHitData.penetratingPower();
            lastHitPenAmount = playerHitData.lastHitPenAmount();
            lastHitHeadshot = playerHitData.lastHitHeadshot();

            if (bullet != null)
                bullet.getPenetrationLosses().add(new PenetrationLoss((prevPenetratingPower - penetratingPower), PenetrationLoss.EnumType.PLAYER));

            spawnHitDebugDot(level, hit, 1F, 0F, 0F);
            showHitMarker = true;
        }
        else if (bulletHit instanceof PartBodyHit partHit)
        {
            HitData entityHitData = onPartBodyHit(level, shot, bullet, partHit, shootingMotion, hitData);
            penetratingPower = entityHitData.penetratingPower();
            lastHitPenAmount = entityHitData.lastHitPenAmount();

            spawnHitDebugDot(level, hit, 1F, 0.5F, 0F);
            showHitMarker = true;
        }
        else if (bulletHit instanceof EntityHit tankHit && TankHits.isTank(tankHit.getEntity()))
        {
            TankHits.Outcome outcome = TankHits.strike(level, shot, tankHit.getEntity(), hit, shootingMotion);
            if (!outcome.struck())
                return hitData;
            penetratingPower *= outcome.powerKept();
            lastHitPenAmount = outcome.pierced() ? 1F : 0F;
            lastHitHeadshot = false;

            spawnHitDebugDot(level, hit, 0F, 0F, 1F);
            showHitMarker = true;
        }
        else if (bulletHit instanceof EntityHit entityHit && entityHit.getEntity() != null)
        {
            Entity entity = entityHit.getEntity();
            // A stand-in for a driveable meets that driveable's armour instead of soft flesh.
            HitData entityHitData = onEntityHit(level, shot, bullet, entity, null, hit, shootingMotion, ModelArmourDamage.resolve(entity, shot, bulletType, shootingMotion, penetratingPower),
                new HitData(penetratingPower, lastHitPenAmount, lastHitHeadshot));
            penetratingPower = entityHitData.penetratingPower();
            lastHitPenAmount = entityHitData.lastHitPenAmount();

            spawnHitDebugDot(level, hit, 1F, 1F, 0F);
            showHitMarker = true;
        }
        else if (bulletHit instanceof BlockHit bh && bh.getHitResult().getType() == HitResult.Type.BLOCK)
        {
            penetratingPower = handleBlockHit(level, bh, shootingMotion, shot, penetratingPower, bullet);

            spawnHitDebugDot(level, hit, 0F, 1F, 0F);
        }

        // Only a block hit knows the face it struck; sparks fly back towards the shooter from anything else
        Vec3 struckNormal = bulletHit instanceof BlockHit blockHit ? blockHit.getWorldNormal() : shootingMotion.scale(-1D);
        bulletType.getImpactSparks().send(level, hit, shootingMotion, struckNormal);

        if (penetratingPower <= 0F || (bulletType.isExplodeOnImpact()))
            penetratingPower = -1F;

        // Send hit marker, if player is present
        if (!level.isClientSide && showHitMarker && playerOwner.isPresent())
            PacketHandler.sendTo(new PacketHitMarker(lastHitHeadshot, lastHitPenAmount, false), playerOwner.get());

        return new HitData(penetratingPower, lastHitPenAmount, lastHitHeadshot, hitData.resolvedDriveableParts());
    }

    private static HitData onPartBodyHit(Level level, FiredShot shot, @Nullable Bullet bullet, PartBodyHit hit, Vec3 motion, HitData data)
    {
        Optional<DriveableType> type = ModelArmourDamage.type(hit.getEntity());
        if (type.isPresent())
            return VehicleProjectileImpact.hit(new ModelProjectileTarget(shot, bullet, hit, motion, type.get()), shot, shot.getBulletType(), hit, data);
        return onEntityHit(level, shot, bullet, hit.getEntity(), hit, hit.getHitPosition(), motion, Optional.empty(), data);
    }

    private static final class ModelProjectileTarget implements VehicleProjectileImpact.Target<PartBodyHit>
    {
        private final FiredShot shot;
        private final Bullet bullet;
        private final PartBodyHit first;
        private final Vec3 motion;
        private final DriveableType type;
        private final PartBody body;

        private ModelProjectileTarget(FiredShot shot, @Nullable Bullet bullet, PartBodyHit first, Vec3 motion, DriveableType type)
        {
            this.shot = shot;
            this.bullet = bullet;
            this.first = first;
            this.motion = motion;
            this.type = type;
            body = first.getBody();
        }

        @Override
        public DriveableType type()
        {
            return type;
        }

        @Override
        public ResolvedVehicleArmor armor()
        {
            return body.armor();
        }

        @Override
        public DriveablePart part(EnumDriveablePart part)
        {
            return body.partState(part);
        }

        @Override
        public boolean active(EnumDriveablePart part)
        {
            return body.isIntact(part);
        }

        @Override
        public boolean finished()
        {
            return !first.getEntity().isAlive() || body.isShotOff(EnumDriveablePart.CORE);
        }

        @Override
        public boolean shotOff(EnumDriveablePart part)
        {
            return body.isShotOff(part);
        }

        @Override
        public float resistance(EnumDriveablePart part)
        {
            return Math.max(1F, body.penetrationResistance(part));
        }

        @Override
        public List<PartBodyHit> traceBehind(PartBodyHit hit)
        {
            return body.traceBehind(hit);
        }

        @Override
        public float apply(PartBodyHit hit, VehicleProjectileImpact.Impact impact, float damage, Vec3 detonation, HitData data)
        {
            PartBody.DamageReceipt previous = body.getLastDamage();
            ModelArmourDamage.Result resolved = new ModelArmourDamage.Result(damage, impact.blocked(), impact.blocked() ? 0F : impact.remainingPower(), impact.damage().shapedCharge(),
                impact.armor(), impact.damage().penetration());
            body.setStruckByRound(true);
            try
            {
                onEntityHit(hit.getEntity().level(), shot, bullet, hit.getEntity(), hit, hit.getHitPosition(), motion, Optional.of(resolved), data);
            }
            finally
            {
                body.setStruckByRound(false);
            }
            if (impact.damage().shapedCharge())
                body.markShapedCharge(hit.getPart(), detonation, hit.getEntity().level().getGameTime());
            PartBody.DamageReceipt receipt = body.getLastDamage();
            if (receipt == null || receipt == previous || receipt.part() != hit.getPart() || receipt.damage() <= 0F)
                return 0F;
            // Preserve NPC resistances, scripts and health scaling: translate its actual unspent share back to the incoming budget.
            return damage * Math.min(1F, receipt.overflow() / receipt.damage());
        }
    }

    /**
     * A round striking an entity other than a player or a driveable.
     *
     * @param partHit
     *            the part that was struck when the entity is hit by the part, or null when it is hit as one box
     * @param armoured
     *            the hit resolved against a driveable's armour, when the entity stands in for one
     */
    // Every argument is one fact of the hit; a holder would only be built to be taken apart again.
    @SuppressWarnings("java:S107")
    private static HitData onEntityHit(Level level, FiredShot shot, @Nullable Bullet bullet, Entity entity, @Nullable PartBodyHit partHit, Vec3 hit, Vec3 shootingMotion,
        Optional<ModelArmourDamage.Result> armoured, HitData hitData)
    {
        BulletType bulletType = shot.getBulletType();
        float penetratingPower = hitData.penetratingPower();
        float lastHitPenAmount = hitData.lastHitPenAmount();

        if (bulletType.isEntityHitSoundEnable() && !level.isClientSide)
            PacketPlaySound.sendSoundPacket(hit, bulletType.getHitSoundRange(), level.dimension(), bulletType.getHitSound(), true, null);

        if (shot.getAttacker().orElse(null) instanceof Player)
            lastHitPenAmount = 1F;

        boolean armourBlocked = armoured.map(ModelArmourDamage.Result::blocked).orElse(false);

        armoured.ifPresent(result -> ArmorImpactHandler.dispatchModel(shot, entity, partHit, result.armour().facing().outwardNormal(), result.blocked()));

        armoured.ifPresent(result -> spawnArmourImpact(level, shot, entity, partHit, hit, shootingMotion, result));

        if (!level.isClientSide && !armourBlocked)
        {
            Vec3 motionBefore = entity.getDeltaMovement();
            float knockbackShare = entity instanceof LivingEntity target ? knockbackShare(shot, target) : 0F;
            float damage = armoured.map(ModelArmourDamage.Result::damage).orElseGet(() -> ShootingHelper.getDamage(entity, bullet, shot));
            // The jet has already done the warhead's work on this part; its blast is left to the others.
            if (partHit != null && armoured.map(ModelArmourDamage.Result::shapedCharge).orElse(false))
                partHit.getBody().markShapedCharge(partHit.getPart(), partHit.getHitPosition(), level.getGameTime());

            DriveablePart struck = partHit == null ? null : partHit.getBody().partState(partHit.getPart());
            float partHealth = struck == null ? 0F : struck.getHealth();

            if (damage > 0F && (entity instanceof LivingEntity victim
                ? BloodEffects.hurt(victim, hit, shootingMotion, () -> hurt(entity, partHit, shot.getDamageSource(level, bullet), damage))
                : hurtNonLiving(level, shot, bullet, entity, partHit, hit, shootingMotion, damage)) && entity instanceof LivingEntity living)
            {
                if (!(entity instanceof Player) && !(entity instanceof com.flansmodultimate.api.entity.ILivingVisualEffects))
                    PacketHandler.sendToAllAround(new PacketParticle(FlanParticles.RED_DUST, hit.x, hit.y, hit.z, 0, 0, 0), hit, ModCommonConfig.entityHitParticleRange(), level.dimension());
                Bleeding.wound(living, damage, bulletType.getBleedMultiplier(), shot.getAttacker().orElse(null));
                // An instant effect such as Instant Damage hurts on its own, which the round's invulnerability would otherwise swallow
                clearDamageCooldown(living);
                bulletType.getHitEffects().forEach(effect -> EffectPlatform.apply(living, effect, bullet, shot.getAttacker().orElse(null)));
                // If the attack was allowed, we should remove their immortality cooldown so we can shoot them again. Without this, any rapid fire gun become useless
                living.invulnerableTime = living.hurtDuration / 2;
            }
            if (struck != null)
                partHit.getBody().onPenetrated(partHit.getPart(), partHealth);
            if (entity instanceof LivingEntity)
                applyKnockbackModifier(entity, motionBefore, knockbackShare);
        }

        if (bulletType.isSetEntitiesOnFire() && !armourBlocked)
            EntityPlatform.igniteForSeconds(entity, 20);

        float powerBefore = penetratingPower;
        penetratingPower = armoured.map(ModelArmourDamage.Result::remainingPower).orElse(penetratingPower - 1F);
        if (armourBlocked)
            lastHitPenAmount = 0F;

        if (bullet != null)
            bullet.getPenetrationLosses().add(new PenetrationLoss(Math.max(0F, powerBefore - penetratingPower), PenetrationLoss.EnumType.ENTITY));

        return new HitData(penetratingPower, lastHitPenAmount, hitData.lastHitHeadshot());
    }

    private static void spawnArmourImpact(Level level, FiredShot shot, Entity entity, @Nullable PartBodyHit partHit, Vec3 hit, Vec3 shootingMotion, ModelArmourDamage.Result result)
    {
        Vec3 normal = partHit == null
            ? ModelArmourDamage.worldDirection(entity, result.armour().virtualNormal())
            : partHit.getBody().armourDirectionToWorld(partHit.getPart(), result.armour().virtualNormal());
        ArmourImpactSounds.send(level, hit, shot.getBulletType(), result.penetration());
        ArmourImpactEffects.send(level, hit, shootingMotion, normal, shot.getProjectileMass(), result.armour(), result.blocked());
    }

    /**
     * Pushes a player who fired a shot back by the gun's Knockback, unless they crouch, lie prone, fly or glide: in flight so little drag slows them
     * that the slight push would add up. Runs on the shooter's own client, which decides how a player moves: a velocity set on the server never
     * reaches it.
     */
    public static void pushShooter(Player shooter, GunType gunType)
    {
        float knockback = gunType.getShooterKnockback();
        if (knockback > 0F && !ProneSupport.isBraced(shooter) && !shooter.getAbilities().flying && !shooter.isFallFlying())
            shooter.setDeltaMovement(shooter.getDeltaMovement().subtract(shooter.getLookAngle().scale(knockback * 0.1D)));
    }

    /**
     * The share of vanilla knockback a shot gives the target it is about to hit; ask before the hit lands. A round pushes by its
     * {@code KnockbackModifier}, scaled by the common config's gunHitKnockbackModifier. The projectiles a melee weapon strikes with are blows, not
     * rounds: they push in full unless their definition says otherwise, and that setting leaves them alone.
     */
    public static float knockbackShare(FiredShot shot, LivingEntity target)
    {
        BulletType round = shot.getBulletType();
        FireableGun gun = shot.getFireableGun();
        if (gun != null && gun.isMeleeStrike())
            return meleeKnockbackShare(round.getKnockbackModifier(true), target.hurtTime);
        return round.getKnockbackModifier() * ModCommonConfig.gunHitKnockbackModifier();
    }

    /** One swing may land several projectiles; as with vanilla blows, a target still reeling from a hit is not pushed again. */
    static float meleeKnockbackShare(float knockbackModifier, int hurtTime)
    {
        return hurtTime > 0 ? 0F : knockbackModifier;
    }

    /**
     * Keeps only this share of the push the hit just gave the target: 0 cancels it, 1 keeps vanilla knockback, more strengthens it. Above 2 the
     * vertical part is softened to its square root so strong rounds shove rather than launch.
     *
     * @param knockbackShare
     *            the {@link #knockbackShare} from before the hit
     */
    public static void applyKnockbackModifier(Entity entity, Vec3 motionBefore, float knockbackShare)
    {
        Vec3 current = entity.getDeltaMovement();
        Vec3 adjusted = knockbackMotion(motionBefore, current, knockbackShare);
        if (adjusted != current)
            entity.setDeltaMovement(adjusted);
    }

    /** Motion after keeping {@code knockbackModifier} of the push from {@code motionBefore} to {@code current}; {@code current} itself when nothing changes. */
    static Vec3 knockbackMotion(Vec3 motionBefore, Vec3 current, float knockbackModifier)
    {
        Vec3 push = current.subtract(motionBefore);
        if (push.lengthSqr() == 0D || knockbackModifier == 1F)
            return current;
        Vec3 kept = push.scale(knockbackModifier);
        if (knockbackModifier > 2F)
        {
            double vertical = Math.abs(kept.y);
            kept = new Vec3(kept.x, Math.signum(kept.y) * Math.min(vertical, Math.sqrt(vertical)), kept.z);
        }
        return motionBefore.add(kept);
    }

    /**
     * Lets a round's damage land whatever hurt the target just before. Vanilla and Custom NPCs drop, or cut down, any
     * hit within half a second of the last one unless it is stronger, so splash from an explosion, fire or a melee
     * blow would swallow the bullets that follow it. Rapid fire relies on the same reset after each hit.
     */
    public static void clearDamageCooldown(Entity entity)
    {
        if (entity instanceof LivingEntity living)
            living.invulnerableTime = 0;
    }

    /** Debug dots for the server's contacts keep their colour; the contacts a client's copy of the round predicts are grey */
    private static void spawnHitDebugDot(Level level, Vec3 hit, float red, float green, float blue)
    {
        if (level.isClientSide)
            ClientHooks.RENDER.spawnDebugDot(hit, 1000, 0.5F, 0.5F, 0.5F);
        else
            ClientHooks.RENDER.spawnDebugDot(hit, 1000, red, green, blue);
    }

    /** Whether a driveable carries someone the shooter's fire spares, so that the round leaves it unharmed. */
    public static boolean carriesFriend(@Nullable Seat[] seats, @Nullable LivingEntity shooter)
    {
        if (seats == null || shooter == null)
            return false;
        for (Seat seat : seats)
        {
            if (seat != null && seat.getRiddenByEntity() instanceof LivingEntity rider && FriendlyFireRules.spares(rider, shooter))
                return true;
        }
        return false;
    }

    /** Vehicles of other mods take the hit the way their mapping or their own damage rules call for. */
    // Every argument is one fact of the hit; a holder would only be built to be taken apart again.
    @SuppressWarnings("java:S107")
    private static boolean hurtNonLiving(Level level, FiredShot shot, @Nullable Bullet bullet, Entity entity, @Nullable PartBodyHit partHit, Vec3 hit, Vec3 shootingMotion, float damage)
    {
        if (partHit != null)
            return hurt(entity, partHit, shot.getDamageSource(level, bullet), damage);
        if (ImmersiveVehicles.isVehicle(entity))
            return ImmersiveArmor.deliver(shot.getPenetrationAt(level, hit), shot.getBulletType().isHeat(),
                () -> hurt(entity, null, shot.getDamageSourceBy(level, ImmersiveVehicles.standIn(level, hit, shootingMotion)), damage));
        ForeignTargets.Delivery delivery = ForeignTargets.deliver(level, entity, shot, bullet, hit, shootingMotion, damage);
        if (BlockFrontVehicles.isVehicle(entity))
            return BlockFrontVehicles.hurt(entity, delivery.source().getEntity(), delivery.damage());
        return delivery.damage() > 0F && hurt(entity, null, delivery.source(), delivery.damage());
    }

    private static boolean hurt(Entity entity, @Nullable PartBodyHit partHit, DamageSource source, float damage)
    {
        clearDamageCooldown(entity);
        if (partHit != null && entity instanceof IFlanPartTarget target)
            return target.flansmodultimateHurtPart(partHit.getPart().getShortName(), source, damage);
        return entity.hurt(source, damage);
    }

    static float handleBlockHit(Level level, BlockHit blockHit, Vec3 shootingMotion, FiredShot shot, float penetratingPower, @Nullable Bullet bullet)
    {
        BlockHitResult hitResult = blockHit.getHitResult();
        BlockPos pos = hitResult.getBlockPos();
        Vec3 hitVec = blockHit.getWorldPosition();
        BlockState state = level.getBlockState(pos);

        playImpactSound(level, pos, hitVec, state, shot.getBulletType());
        spawnBlockHitParticles(level, blockHit, hitVec, shootingMotion, shot.getBulletType(), bullet);

        boolean penetrationEnabled = ModCommonConfig.get().enableBlockPenetration();
        float hardness = penetrationEnabled ? getBlockPenetrationDecrease(level, state, pos, shot.getBulletType()) : 0F;
        // A round that goes through leaves only the share of its momentum the block cost it.
        if (!level.isClientSide)
            MovingBlockImpulse.impact(level, pos, hitVec, shot, shootingMotion, penetrationEnabled && hardness < penetratingPower ? hardness / penetratingPower : 1D);
        if (penetrationEnabled)
        {
            penetratingPower -= hardness;
            if (penetratingPower < 0F)
                return penetratingPower;

            PenetrableBlock penetrableBlock = PenetrableBlock.get(state);

            if (penetrableBlock != null && penetrableBlock.breaksOnPenetration() && !level.isClientSide)
                ModUtils.destroyBlock((ServerLevel) level, pos, shot.getAttacker().orElse(null), false);

            if (bullet != null)
                bullet.getPenetrationLosses().add(new PenetrationLoss(hardness, PenetrationLoss.EnumType.BLOCK));
        }

        handleGlassBreak(level, pos, state, shot.getAttacker().orElse(null), shot.getBulletType());
        if (!penetrationEnabled && bullet == null)
            return 0F;
        if (bullet != null && (!penetrationEnabled || penetratingPower <= 0F))
            bullet.handleBounceOrStop(level, blockHit.getWorldNormal(), hitVec);

        return penetratingPower;
    }

    public static void handleGlassBreak(Level level, BlockPos pos, BlockState state, Entity causingEntity, ShootableType type)
    {
        if (level.isClientSide || !ModUtils.isGlass(state) || !type.isBreaksGlass() || !FlansMod.teamsManager.isCanBreakGlass())
            return;

        ModUtils.destroyBlock((ServerLevel) level, pos, causingEntity, false);
    }

    static void playImpactSound(Level level, BlockPos pos, BlockState state, BulletType type)
    {
        playImpactSound(level, pos, pos.getCenter(), state, type);
    }

    private static void playImpactSound(Level level, BlockPos pos, Vec3 soundPosition, BlockState state, BulletType type)
    {
        if (level.isClientSide || !type.isHitSoundEnable())
            return;

        String authored = type.getHitSound();
        if (StringUtils.isNotBlank(authored))
            PacketPlaySound.sendSoundPacket(soundPosition, type.getHitSoundRange(), level.dimension(), authored, true, null);
        if (type.usesMaterialImpactSounds())
            resolveMaterialImpactSound(level, pos, state).filter(sound -> !sound.equals(authored)).ifPresent(sound ->
                PacketPlaySound.sendSoundPacket(soundPosition, type.getHitSoundRange(), level.dimension(), sound, true, null));
    }

    private static Optional<String> resolveMaterialImpactSound(Level level, BlockPos pos, BlockState state)
    {
        Block block = state.getBlock();
        // special-case certain blocks if you want
        if (block == Blocks.BRICKS)
            return Optional.of(FlansModSounds.SOUND_IMPACT_BRICKS);

        SoundType sound = state.getSoundType(level, pos, null);

        // "dirt-ish" stuff
        if (sound == SoundType.GRAVEL || sound == SoundType.SAND || sound == SoundType.ROOTED_DIRT || sound == SoundType.MUD)
            return Optional.of(FlansModSounds.SOUND_IMPACT_DIRT);

        // glass / brittle
        if (sound == SoundType.GLASS || sound == SoundType.TUFF)
            return Optional.of(FlansModSounds.SOUND_IMPACT_GLASS);

        // metal-ish
        if (sound == SoundType.METAL || sound == SoundType.CHAIN || sound == SoundType.LANTERN || sound == SoundType.COPPER)
            return Optional.of(FlansModSounds.SOUND_IMPACT_METAL);

        // stone / rock
        if (sound == SoundType.STONE || sound == SoundType.DEEPSLATE || sound == SoundType.NETHER_BRICKS || sound == SoundType.NETHERRACK || sound == SoundType.BASALT)
            return Optional.of(FlansModSounds.SOUND_IMPACT_ROCK);

        // wood
        if (sound == SoundType.WOOD || sound == SoundType.NETHER_WOOD || sound == SoundType.SCAFFOLDING || sound == SoundType.LADDER)
            return Optional.of(FlansModSounds.SOUND_IMPACT_WOOD);

        return Optional.empty();
    }

    private static void spawnBlockHitParticles(Level level, BlockHit blockHit, Vec3 hitVec, Vec3 shootingMotion, BulletType type, @Nullable Bullet bullet)
    {
        if (level.isClientSide)
            return;

        BlockPos pos = blockHit.getHitResult().getBlockPos();
        BlockState state = level.getBlockState(pos);

        if (state.isAir())
            return;

        // The struck face as it points in the world, which on a turned structure is not the block's own side.
        Vec3 normal = blockHit.getWorldNormal();
        Direction direction = Direction.getNearest(normal.x, normal.y, normal.z);
        PacketHandler.sendToAllAround(new PacketBlockHitEffect(hitVec, shootingMotion, pos, direction, type.getExplosionStats(bullet).explosionRadius(), type.getBlockHitFXScale(),
            bullet != null ? bullet.getBbWidth() : Shootable.DEFAULT_HITBOX_SIZE), hitVec, ModCommonConfig.blockHitParticleRange(), level.dimension());
    }

    public static float getDamage(Entity entity, @Nullable Shootable shootable, @Nullable FiredShot firedShot)
    {
        return fullDamage(entity, shootable, firedShot) * (firedShot == null ? 1F : firedShot.getDamageShare());
    }

    private static float fullDamage(Entity entity, @Nullable Shootable shootable, @Nullable FiredShot firedShot)
    {
        ShootableType type;
        if (firedShot != null)
            type = firedShot.getBulletType();
        else
        {
            if (shootable != null)
                type = shootable.getConfigType();
            else
                type = null;
        }

        if (type == null)
            return 0F;

        float projectileMass = firedShot != null ? firedShot.getProjectileMass() : 0F;

        // Grenades use their actual entity velocity.
        if (shootable instanceof Grenade && type.getMass() > 0F)
            return getKineticDamage(type.getMass(), shootable.getDeltaMovement().length());

        // Bombs use their actual entity velocity.
        if (shootable instanceof Bullet && type instanceof BulletType bulletType && bulletType.getWeaponType() == EnumWeaponType.BOMB && projectileMass > 0F)
        {
            return getKineticDamage(projectileMass, shootable.getDeltaMovement().length());
        }

        float baseDamage = type.getDamage().getDamageAgainstEntity(entity);

        // Regular projectiles use their muzzle velocity less the drag over the target's range, so entity bullets
        // and raytraced shots remain on the same kinetic-damage scale.
        if (projectileMass > 0F)
            return getKineticDamage(projectileMass, firedShot.getImpactVelocity(entity.level(), entity.getBoundingBox().getCenter()))
                * LongRangeDamage.kineticFactor(firedShot, shootable, entity, baseDamage);

        baseDamage = LongRangeDamage.authoredDamage(type, shootable, firedShot, entity, baseDamage);

        if (shootable instanceof Grenade)
            return (float) (baseDamage * shootable.getDeltaMovement().lengthSqr() * 3.0);

        if (firedShot == null)
            return baseDamage;

        FireableGun fireableGun = firedShot.getFireableGun();
        if (fireableGun == null)
            return baseDamage;

        if (shootable instanceof Bullet bullet)
        {
            return baseDamage * ShootingHelper.getDamageAffectedByPenetration(fireableGun.getDamage(), bullet.getConfigType(), bullet);
        }

        return baseDamage * ShootingHelper.getDamageAffectedByPenetration(fireableGun.getDamage(), firedShot.getBulletType(), null);
    }

    /**
     * Resolves the fixed velocity used by kinetic damage when no {@link FiredShot} is at hand, with the same
     * precedence as {@link FiredShot#getMuzzleVelocity()} minus the per-ammunition overrides a shot would carry.
     * Per-round or ammunition velocity takes precedence over the firing weapon, and {@link BulletType} supplies
     * its deterministic default when neither is authored.
     */
    public static float getMuzzleVelocity(@Nullable BulletType bulletType, int shotsFired, @Nullable FireableGun fireableGun)
    {
        if (bulletType == null)
            return 0F;
        if (fireableGun == null)
            return bulletType.getBulletSpeed(shotsFired, 0F);
        return bulletType.getBulletSpeed(shotsFired, fireableGun.getBulletSpeed()) * fireableGun.getBulletSpeedMultiplier();
    }

    /**
     * Canonical kinetic damage formula shared by ordinary entities and normalized-health vehicles.
     *
     * <p>
     * The legacy square-root-energy term is multiplied by a sixth-root mass progression. This preserves the
     * established 9 g infantry-round baseline while making damage proportional to {@code mass^(2/3)} at a fixed
     * velocity, matching the geometric exponent used by normalized vehicle health.
     * </p>
     */
    public static float getKineticDamage(float projectileMassGrams, double velocityBlocksPerTick)
    {
        if (!Float.isFinite(projectileMassGrams) || projectileMassGrams <= 0F || !Double.isFinite(velocityBlocksPerTick) || velocityBlocksPerTick <= 0D)
            return 0F;
        double reference = ModCommonConfig.get() == null ? 5D : ModCommonConfig.get().newDamageSystemDamageReference();
        double massProgression = Math.pow(projectileMassGrams / KINETIC_DAMAGE_REFERENCE_MASS_GRAMS, 1D / 6D);
        double damage = reference * 0.001D * Math.sqrt(projectileMassGrams) * massProgression * velocityBlocksPerTick * 20D;
        return Double.isFinite(damage) && damage > 0D ? (float) Math.min(damage, Float.MAX_VALUE) : 0F;
    }

    /**
     * Canonical kinetic penetration formula, the counterpart of {@link #getKineticDamage} for penetrating power.
     *
     * <p>
     * Penetrating power is taken as proportional to the cube root of the muzzle kinetic energy. Energy itself
     * spans about four orders of magnitude between a pistol round and a tank shell, which would be unusable as a
     * penetration budget; the cube root compresses that into a range where one point of power is worth roughly one
     * unarmoured player, so a pistol round stops in the first target while an anti-materiel round passes through
     * two and a cannon shell through a dozen. The scale is set by
     * {@link ModCommonConfig#kineticPenetrationReference()}.
     *
     * @param projectileMassGrams
     *            projectile mass in grams
     * @param velocityBlocksPerTick
     *            projectile velocity in blocks per tick (one block = one metre, twenty ticks = one second)
     * @return the derived penetrating power, or the legacy default when the inputs are unusable
     */
    public static float getKineticPenetratingPower(float projectileMassGrams, double velocityBlocksPerTick)
    {
        if (!Float.isFinite(projectileMassGrams) || projectileMassGrams <= 0F || !Double.isFinite(velocityBlocksPerTick) || velocityBlocksPerTick <= 0D)
            return BulletType.DEFAULT_PENETRATING_POWER;

        double velocityMetersPerSecond = velocityBlocksPerTick * 20D;
        double energyJoules = 0.5D * (projectileMassGrams / 1000D) * velocityMetersPerSecond * velocityMetersPerSecond;
        double power = ModCommonConfig.kineticPenetrationReference() * Math.cbrt(energyJoules);
        return Double.isFinite(power) && power > 0D ? (float) Math.min(power, Float.MAX_VALUE) : BulletType.DEFAULT_PENETRATING_POWER;
    }

    public static float getDamageAffectedByPenetration(float gunDamage, BulletType type, @Nullable Bullet bullet)
    {
        if (bullet == null || (type.getPlayerPenetrationEffectOnDamage() == 0F && type.getEntityPenetrationEffectOnDamage() == 0F && type.getBlockPenetrationEffectOnDamage() == 0F
            && type.getPenetrationDecayEffectOnDamage() == 0F))
            return gunDamage;

        // The power this very bullet was fired with, which for kinetic ammunition depends on its round and gun
        float initialPenetratingPower = bullet.getInitialPenetratingPower();
        if (initialPenetratingPower <= 0F)
            return gunDamage;

        float totalPenetrationLostPercentage = 0F;

        for (PenetrationLoss penetrationLoss : bullet.getPenetrationLosses())
        {
            float effectOnDamage = penetrationLoss.type().getEffectOnDamage(type);
            float loss = penetrationLoss.loss();

            if (effectOnDamage <= 0 || effectOnDamage > 1 || loss <= 0)
                continue;

            float penetrationLostPercentage = (loss / initialPenetratingPower);
            if (penetrationLostPercentage == 0)
                continue;

            totalPenetrationLostPercentage += (penetrationLostPercentage - penetrationLostPercentage * (1 - effectOnDamage));
        }

        return gunDamage * (1 - totalPenetrationLostPercentage);
    }

    public static void onDetonate(Level level, FiredShot firedShot, Vec3 detonatePos)
    {
        onDetonate(level, firedShot.getBulletType(), detonatePos, null, firedShot.getAttacker().orElse(null));
    }

    public static void onDetonate(Level level, ShootableType type, Vec3 position, @Nullable Shootable shootable, @Nullable LivingEntity causingEntity)
    {
        if (level.isClientSide)
            return;

        // A bounding mine bursts above the floor. Use the raised point for every explosion
        // effect and ray. The entity can rest slightly inside the floor block, so checking a
        // clip from its exact origin would report that same block as a ceiling and suppress the
        // burst. Ignore only the block containing the mine and check every block above it.
        if (shootable instanceof Grenade && type.getFragBurstHeight() > 0F)
        {
            position = raisedBurstPosition(level, position, type.getFragBurstHeight());
        }

        playDetonateSound(level, type, position, shootable);
        DistantDetonationSounds.send(level, type, position, shootable);
        doExplosion(level, type, position, shootable, causingEntity);
        if (!(type instanceof GrenadeType grenade && grenade.isUseVanillaExplosion()))
            spreadFire(level, type, position, true);
        spawnExplosionParticles(level, type, position);
        dropItemsOnDetonate(level, type.getDropItemOnDetonate(), type.getContentPack(), position, shootable);
    }

    static Vec3 raisedBurstPosition(Level level, Vec3 position, float height)
    {
        if (level == null || !Float.isFinite(height) || height <= 0F)
            return position;

        Vec3 raised = position.add(0D, height, 0D);
        BlockPos originBlock = BlockPos.containing(position);
        int steps = Math.max(1, Mth.ceil(height * 16F));
        for (int step = 1; step <= steps; step++)
        {
            double progress = step / (double) steps;
            BlockPos sample = BlockPos.containing(position.x, position.y + height * progress, position.z);
            if (sample.equals(originBlock))
                continue;

            BlockState state = level.getBlockState(sample);
            if (!state.getCollisionShape(level, sample, CollisionContext.empty()).isEmpty())
                return position;
        }
        return raised;
    }

    public static void onBulletDeath(Level level, BulletType type, Vec3 position, @Nullable Shootable shootable, @Nullable LivingEntity causingEntity)
    {
        if (level.isClientSide)
            return;

        DistantDetonationSounds.send(level, type, position, shootable);
        doExplosion(level, type, position, shootable, causingEntity);
        spreadFire(level, type, position, false);
        spawnFlakParticles(level, type, position);
        dropItemsOnDetonate(level, type.getDropItemOnHit(), type.getContentPack(), position, shootable);
    }

    private static void playDetonateSound(Level level, ShootableType type, Vec3 position, @Nullable Entity explosive)
    {
        float range = FlanExplosion.soundRange(type.getExplosionStats(explosive));
        PacketPlaySound.sendSoundPacket(position, range, level.dimension(), type.getDetonateSound(), true, null);
    }

    private static void doExplosion(Level level, ShootableType type, Vec3 position, @Nullable Entity explosive, @Nullable LivingEntity causingEntity)
    {
        boolean vanilla = type instanceof GrenadeType grenade && grenade.isUseVanillaExplosion();
        if ((vanilla ? type.getExplosionRadius() : type.getExplosionStats(explosive).explosionRadius()) <= 0.1F)
            return;

        if (vanilla)
        {
            boolean breaksBlocks = type.isExplosionBreaksBlocks() && FlansMod.teamsManager.isExplosionsBreakBlocks() && ModCommonConfig.get().explosionsBreakBlocks();
            level.explode(explosive, level.damageSources().explosion(explosive, causingEntity), null, position.x, position.y, position.z, type.getExplosionRadius(), type.getFireRadius() > 0F,
                breaksBlocks ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE);
        }
        else
        {
            new FlanExplosion(level, explosive, causingEntity, type, position.x, position.y, position.z, false);
        }
        if (!level.isClientSide && type.getPowerShake() > 0F && type.getRangeShake() > 0F)
            PacketHandler.sendToAllAround(new PacketCombatFeedback(true, type.getPowerShake(), 0F), position, type.getRangeShake(), level.dimension());

        // The caller owns the projectile lifecycle. In particular, smoke shells must remain as
        // stationary smoke sources after their explosive payload has been processed.
    }

    private static void setOnFire(Level level, BlockPos pos)
    {
        if (level.isEmptyBlock(pos) && !(level instanceof ServerLevel serverLevel && ProtectedBlocks.contains(serverLevel, pos)))
            level.setBlockAndUpdate(pos, Blocks.FIRE.defaultBlockState());
    }

    private static void spreadFire(Level level, ShootableType type, Vec3 position, boolean volumetric)
    {
        if (type.getFireRadius() <= 0.1F)
            return;

        float fireRadius = type.getFireRadius();
        for (float i = -fireRadius; i < fireRadius; i += 1F)
        {
            for (float k = -fireRadius; k < fireRadius; k += 1F)
            {
                if (volumetric)
                {
                    for (float j = -fireRadius; j < fireRadius; j += 1F)
                    {
                        if (i * i + j * j + k * k > fireRadius * fireRadius)
                            continue;

                        BlockPos pos = BlockPos.containing(position.x + i, position.y + j, position.z + k);
                        if (level.random.nextBoolean())
                            setOnFire(level, pos);
                    }
                }
                else
                {
                    for (int j = -1; j < 1; j++)
                    {
                        BlockPos pos = BlockPos.containing(position.x + i, position.y + j, position.z + k);
                        setOnFire(level, pos);
                    }
                }
            }
        }
    }

    private static void spawnExplosionParticles(Level level, ShootableType type, Vec3 position)
    {
        if (type.getExplodeParticles() > 0)
            PacketHandler.sendToAllAround(new PacketExplodeParticles(type.getExplodeParticleType(), type.getExplodeParticles(), position), position, ShootableType.EXPLODE_PARTICLES_RANGE,
                level.dimension());
    }

    private static void spawnFlakParticles(Level level, BulletType type, Vec3 position)
    {
        if (type.getFlak() > 0)
            PacketHandler.sendToAllAround(new PacketFlak(position, type.getFlak(), type.getFlakParticles()), position, ModCommonConfig.flakParticlesRange(), level.dimension());
    }

    private static void dropItemsOnDetonate(Level level, String itemName, IContentProvider contentPack, Vec3 position, @Nullable Shootable shootable)
    {
        if (StringUtils.isBlank(itemName))
            return;

        ItemStack dropStack = InfoType.getRecipeElement(itemName, contentPack);
        if (dropStack != null && !dropStack.isEmpty())
        {
            if (shootable != null)
            {
                shootable.spawnAtLocation(dropStack, 1.0F);
            }
            else
            {
                ItemEntity entityitem = new ItemEntity(level, position.x, position.y, position.z, dropStack);
                entityitem.setDefaultPickUpDelay();
                level.addFreshEntity(entityitem);
            }
        }
    }

    /**
     * @return the penetrating power a shot starts with, resolved for the round being fired and for the speed the
     *         firing weapon actually gives it
     */
    public static float getInitialPenetratingPower(FiredShot shot)
    {
        return shot.getPenetratingPower();
    }

    private static void createShot(Level level, FiredShot shot, Vec3 shootingOrigin, Vec3 shootingDirection)
    {
        Vec3 shootingVector = calculateShootingMotionVector(level.random, shootingDirection, shot.getSpread(), 500F, shot.getSpreadPattern());
        traceShot(level, shot, shootingOrigin, shootingVector, shootingOrigin.add(shootingDirection), new HitData(getInitialPenetratingPower(shot), 0F, false), MAX_GLANCES);
    }

    /**
     * Traces an instant shot, onwards too after it glanced off a deflector shield.
     *
     * @param unmetTrailEnd
     *            where the trail ends when the shot strikes nothing
     */
    private static void traceShot(Level level, FiredShot shot, Vec3 shootingOrigin, Vec3 motion, Vec3 unmetTrailEnd, HitData power, int glancesLeft)
    {
        Vec3 shootingVector = motion;
        BarrierShells.Meeting barrier = BarrierShells.meet(level, shootingOrigin, shootingVector);
        if (barrier != null)
            shootingVector = barrier.at().subtract(shootingOrigin);
        DeflectorShields.Meeting shield = glancesLeft <= 0 ? null : DeflectorShields.meet(level, shot, null, shootingOrigin, shootingVector);
        if (shield != null)
        {
            barrier = null;
            shootingVector = shield.at().subtract(shootingOrigin);
        }

        HitData hitData = power;
        List<BulletHit> hits = Raytracer.raytraceShot(level, null, shot.getAttacker().orElse(null), shot.isGlanced() ? List.of() : shot.getOwnerEntities(), shootingOrigin, shootingVector, LagCompensation.rewindTicks(shot),
            hitData.penetratingPower(), 0F, shot.getBulletType());
        Vec3 previousHitPos = shootingOrigin;
        Vec3 finalhit = null;
        Vec3 feedbackEnd = shootingOrigin.add(shootingVector);
        Set<UUID> directHits = new HashSet<>();

        for (int i = 0; i < hits.size(); i++)
        {
            BulletHit hit = hits.get(i);
            if (shield != null && hit.getEntity() == shield.wearer())
                continue;
            Vec3 shotVector = shootingVector.scale(hit.getIntersectTime());
            Vec3 hitPos = shootingOrigin.add(shotVector);

            if (hit instanceof BlockHit)
                ClientHooks.RENDER.spawnDebugDot(hitPos, 1000, 1F, 0F, 1F);
            else
                ClientHooks.RENDER.spawnDebugDot(hitPos, 1000);
            ClientHooks.RENDER.spawnDebugVector(previousHitPos, hitPos.subtract(previousHitPos), 1000, 1F, 1F, ((float) i / hits.size()));

            previousHitPos = hitPos;
            if (hit.getEntity() instanceof Player player)
                directHits.add(player.getUUID());
            hitData = onHit(level, shot, hit, hitPos, shotVector, hitData, null);

            if (hitData.penetratingPower() <= 0F)
            {
                onDetonate(level, shot, hitPos);
                finalhit = hitPos;
                feedbackEnd = hitPos;
                break;
            }
        }

        if (finalhit == null && barrier != null)
        {
            finalhit = barrier.at();
            barrier.shell().take(finalhit, AbilityBarrier.weigh(shot), shot.getAttacker().orElse(null));
            onDetonate(level, shot, finalhit);
        }
        boolean glances = finalhit == null && shield != null;
        if (glances)
            finalhit = shield.at();

        NearMissHandler.dispatch(level, shot, shootingOrigin, feedbackEnd, directHits, null);

        if (finalhit == null)
        {
            finalhit = unmetTrailEnd;
        }

        PacketHandler.sendToAllAround(new PacketBulletTrail(shootingOrigin, finalhit, 0.05F, 10F, 10F, shot.getBulletType().getTrailTexture(), shot.getAttacker().orElse(null), shot.getFiringHand()), shootingOrigin.x, shootingOrigin.y, shootingOrigin.z,
            500F, level.dimension());

        if (glances)
            glanceOn(level, shot, shield, motion, motion.length() - shootingVector.length(), hitData, glancesLeft - 1);
    }

    private static void glanceOn(Level level, FiredShot shot, DeflectorShields.Meeting shield, Vec3 motion, double lengthLeft, HitData power, int glancesLeft)
    {
        FiredShot ricochet = shot.glancedOff(shield.damageShare());
        shield.strike(motion);
        Vec3 onwards = shield.direction().scale(Math.max(1D, lengthLeft));
        traceShot(level, ricochet, shield.at(), onwards, shield.at().add(onwards), power, glancesLeft);
    }

    public static Vec3 calculateShootingMotionVector(RandomSource random, Vec3 direction, float spread, float speed, EnumSpreadPattern pattern)
    {
        double angularSpread = ANGULAR_SPREAD_FACTOR * spread;

        // Make sure direction is sane
        if (direction.lengthSqr() == 0.0D)
            return direction;
        else
            direction = direction.normalize();

        // Build a stable local basis (xAxis = "right", yAxis = "up" relative to forward)
        Vec3 worldUp = Math.abs(direction.y) < 0.999D ? new Vec3(0.0D, 1.0D, 0.0D) : new Vec3(1.0D, 0.0D, 0.0D);
        Vec3 xAxis = direction.cross(worldUp).normalize();
        Vec3 yAxis = xAxis.cross(direction).normalize();

        Vec3 perturbedDir = direction;

        switch (pattern)
        {
            case CIRCLE -> {
                double x = Mth.clamp(random.nextGaussian(), -3.0, 3.0) * angularSpread;
                double y = Mth.clamp(random.nextGaussian(), -3.0, 3.0) * angularSpread;

                Vec3 offset = xAxis.scale(x).add(yAxis.scale(y));
                perturbedDir = direction.add(offset);
            }
            case CUBE -> {
                double x = random.nextGaussian() * angularSpread;
                double y = random.nextGaussian() * angularSpread;

                Vec3 offset = xAxis.scale(x).add(yAxis.scale(y));
                perturbedDir = direction.add(offset);
            }
            case HORIZONTAL -> {
                double x = (random.nextDouble() - random.nextDouble()) * angularSpread;

                Vec3 offset = xAxis.scale(x);
                perturbedDir = direction.add(offset);
            }
            case VERTICAL -> {
                double y = (random.nextDouble() - random.nextDouble()) * angularSpread;

                Vec3 offset = yAxis.scale(y);
                perturbedDir = direction.add(offset);
            }
            case TRIANGLE -> {
                double x = (random.nextDouble() - random.nextDouble()) * angularSpread;
                double y = (random.nextDouble() - random.nextDouble()) * angularSpread;

                Vec3 offset = xAxis.scale(x).add(yAxis.scale(y));
                perturbedDir = direction.add(offset);
            }
        }

        return perturbedDir.normalize().scale(speed);
    }

    public static float getBlockPenetrationDecrease(Level level, BlockState blockstate, BlockPos pos, BulletType type)
    {
        float penetrationModifier = (type.getBlockPenetrationModifier() > 0F ? (1F / type.getBlockPenetrationModifier()) : 1F);
        PenetrableBlock penetrableBlock = PenetrableBlock.get(blockstate);
        float hardness = ((penetrableBlock != null) ? (float) penetrableBlock.hardness() : blockstate.getDestroySpeed(level, pos));
        return blockPenetrationCost(hardness, penetrationModifier);
    }

    static float blockPenetrationCost(float hardness, float penetrationModifier)
    {
        // Negative destroy speed means an unbreakable block. It must stop the trace,
        // rather than adding penetration and allowing unbounded recursive hits.
        if (hardness < 0F)
            return Float.POSITIVE_INFINITY;
        return 2F * hardness * penetrationModifier;
    }
}
