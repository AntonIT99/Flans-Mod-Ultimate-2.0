package com.flansmodultimate.hooks.client;

import com.flansmod.client.model.*;
import com.flansmod.common.vector.Vector3f;
import com.flansmodultimate.FlansMod;
import com.flansmodultimate.api.FlansModApi;
import com.flansmodultimate.client.ModClient;
import com.flansmodultimate.client.RemoteDroneClient;
import com.flansmodultimate.client.damage.DriveableDamageEffects;
import com.flansmodultimate.client.debug.DebugHelper;
import com.flansmodultimate.client.model.ModelCache;
import com.flansmodultimate.client.model.MuzzleMeasurements;
import com.flansmodultimate.client.particle.*;
import com.flansmodultimate.client.render.effects.*;
import com.flansmodultimate.client.render.hud.KillMessageData;
import com.flansmodultimate.client.render.hud.KillMessageFeed;
import com.flansmodultimate.client.render.item.CustomBewlr;
import com.flansmodultimate.client.render.layer.PlayerSkinOverrides;
import com.flansmodultimate.client.render.layer.PosedArmorModel;
import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.driveables.HandheldGunMount;
import com.flansmodultimate.common.driveables.SeatInfo;
import com.flansmodultimate.common.driveables.weapons.DerivedMuzzle;
import com.flansmodultimate.common.driveables.damage.DriveableDeflector;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.guns.ImpactSparks;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.raytracing.RotatedAxes;
import com.flansmodultimate.common.teams.PlayerClassSkin;
import com.flansmodultimate.common.types.*;
import com.flansmodultimate.compat.ragdollified.RagdollifiedCompat;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.hooks.IClientRenderHooks;
import com.flansmodultimate.platform.client.FlanItemExtensions;
import com.flansmodultimate.util.FileUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import java.util.function.Supplier;

public final class ClientRenderHooksImpl implements IClientRenderHooks
{
    @Override
    public FlanItemExtensions customItemExtensions()
    {
        return new FlanItemExtensions()
        {
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer()
            {
                Minecraft mc = Minecraft.getInstance();
                return new CustomBewlr(mc.getBlockEntityRenderDispatcher(), mc.getEntityModels());
            }
        };
    }

    @Override
    public FlanItemExtensions armorItemExtensions()
    {
        return new FlanItemExtensions()
        {
            @Override
            @NotNull
            public HumanoidModel<?> getHumanoidArmorModel(@Nullable LivingEntity wearer, @NotNull ItemStack piece, @NotNull EquipmentSlot slot, @NotNull HumanoidModel<?> original)
            {
                return wearer != null && RagdollifiedCompat.isLoaded() ? PosedArmorModel.of(wearer, piece, slot) : original;
            }
        };
    }

    @Override
    public void spawnParticle(String s, double x, double y, double z, float scale)
    {
        ParticleHelper.spawnFromString(s, x, y, z, 0, 0, 0, scale);
    }

    @Override
    public void spawnParticle(String s, double x, double y, double z, double vx, double vy, double vz, float scale)
    {
        ParticleHelper.spawnFromString(s, x, y, z, vx, vy, vz, scale);
    }

    @Override
    public void spawnParticle(String s, double x, double y, double z, double vx, double vy, double vz, float scale, float lifetimeScale)
    {
        ParticleHelper.spawnFromString(s, x, y, z, vx, vy, vz, scale, lifetimeScale);
    }

    @Override
    public void withLandmarkRange(double range, Runnable spawner)
    {
        ParticleHelper.withLandmarkRange(range, spawner);
    }

    @Override
    public void followGuidedProjectile(Entity projectile, @Nullable Entity owner)
    {
        ModClient.viewFromProjectile(projectile, owner);
    }

    @Override
    public void remoteDroneFeedLost(String staticSound)
    {
        RemoteDroneClient.loseFeed(staticSound);
    }

    @Override
    public void spawnTracerBeam(Vec3 start, Vec3 end, float red, float green, float blue, float alpha, float width)
    {
        TracerBeamParticle.spawn(start, end, red, green, blue, alpha, width);
    }

    @Override
    public void spawnImpactSpark(Vec3 position, Vec3 velocity, ImpactSparks sparks)
    {
        ImpactSparkParticle.spawn(position, velocity, sparks);
    }

    @Override
    public void launchSmokeShell(double x, double y, double z, double vx, double vy, double vz, int fuseTicks)
    {
        ParticleHelper.launchSmokeShell(x, y, z, vx, vy, vz, fuseTicks);
    }

    @Override
    public void spawnSmokeCloud(int sourceId, Vec3 position, int count, String particleType, float radius)
    {
        SmokeClouds.emit(sourceId, position, count, particleType, radius);
    }

    @Override
    public void deflectorHit(Driveable driveable, Vec3 point, Vec3 normal, float radius, float strength, boolean broke)
    {
        DriveableDeflector deflector = driveable.getDeflector();
        if (deflector != null)
            DeflectorEffects.strike(driveable, deflector.getType(), point, normal, radius, strength, broke);
    }

    @Override
    public void tickDriveableDamageEffects(Driveable driveable)
    {
        DriveableDamageEffects.tick(driveable);
    }

    @Override
    public void onDriveablePartsDestroyed(Driveable driveable, List<EnumDriveablePart> parts)
    {
        DriveableDamageEffects.partsDestroyed(driveable, parts);
    }

    @Override
    public void onDriveableWrecked(Driveable driveable)
    {
        DriveableDamageEffects.wrecked(driveable);
    }

    @Override
    public void onDriveableBrokenUp(Driveable driveable)
    {
        DriveableDamageEffects.brokenUp(driveable);
    }

    @Override
    public void spawnScorchMark(Vec3 position, float radius)
    {
        DriveableDamageEffects.scorch(position, radius);
    }

    @Override
    public void spawnScorchMark(Vec3 position, float radius, Driveable owner)
    {
        DriveableDamageEffects.scorch(position, radius, owner);
    }

    @Override
    public void spawnSustainedParticles(String particleType, double x, double y, double z, double spread, double drift, float scale, int burstSize, int durationTicks, float lifetimeScale)
    {
        ParticleHelper.spawnSustained(particleType, x, y, z, spread, drift, scale, burstSize, durationTicks, lifetimeScale);
    }

    @Override
    public void spawnSustainedParticles(String hotParticleType, String particleType, int hotTicks, double x, double y, double z, double spread, double drift, float scale, int burstSize,
        int durationTicks, float lifetimeScale)
    {
        ParticleHelper.spawnSustained(hotParticleType, particleType, hotTicks, x, y, z, spread, drift, scale, burstSize, durationTicks, lifetimeScale);
    }

    @Override
    public void spawnExplosionSpectacle(Vec3 position, float craterRadius, float blastRadius, boolean groundBurst, boolean fiery)
    {
        ExplosionSpectacle.spawn(position, craterRadius, blastRadius, groundBurst, fiery);
    }

    @Override
    public void spawnParticle(String s, BlockState state, BlockPos sourcePos, double x, double y, double z, double vx, double vy, double vz, float scale)
    {
        ParticleHelper.spawnFromString(s, state, sourcePos, x, y, z, vx, vy, vz, scale);
    }

    @Override
    public void lockMarker(int target, InteractionHand hand)
    {
        LockOnMarkers.update(target, hand);
    }

    @Override
    public void waterImpact(Vec3 position, float strength)
    {
        if (Minecraft.getInstance().level != null)
            WaterEffects.splash(Minecraft.getInstance().level, position, strength);
    }

    @Override
    public void heldShotEffects(LivingEntity shooter, InteractionHand hand)
    {
        ItemStack stack = shooter.getItemInHand(hand);
        if (!(stack.getItem() instanceof GunItem item))
            return;
        GunType gun = item.getConfigType();
        Vector3f shoulder = new Vector3f(gun.getMuzzleFlashParticlesShoulderOffset().x, gun.getMuzzleFlashParticlesShoulderOffset().y, gun.getMuzzleFlashParticlesShoulderOffset().z);
        Vector3f casing = new Vector3f(0.1F, 0.2F, 0F);
        if (ModelCache.getOrLoadTypeModel(gun) instanceof ModelGun model && model.getCasingAttachPoint() != null)
            casing = new Vector3f(model.getCasingAttachPoint().x, model.getCasingAttachPoint().y, model.getCasingAttachPoint().z).scale(gun.getModelScale());
        Vec3 muzzle = getMuzzleFlashPosition(shooter, hand, shoulder, getMuzzleFlashHandOffset(gun, stack));
        Vec3 breech = getMuzzleFlashPosition(shooter, hand, shoulder, casing);
        // Smoke and casings follow the weapon as it is drawn, which matters for holders larger than a player.
        Vec3 drawn = RenderedMuzzles.isFirstPerson(shooter) ? null : RenderedMuzzles.find(shooter, hand);
        if (drawn != null)
        {
            breech = breech.add(drawn.subtract(muzzle));
            muzzle = drawn;
        }
        WeaponShotEffects.held(shooter, hand, muzzle, breech);
    }

    @Override
    @Nullable
    public Vec3 heldMuzzle(LivingEntity shooter, InteractionHand hand)
    {
        ItemStack stack = shooter.getItemInHand(hand);
        if (!ModClientConfig.get().shotsFromMuzzle || !(stack.getItem() instanceof GunItem item))
            return null;
        Vec3 drawn = RenderedMuzzles.find(shooter, hand);
        if (drawn != null || RenderedMuzzles.isFirstPerson(shooter))
            return drawn;
        return getMuzzleFlashPosition(shooter, hand, new Vector3f(), getMuzzleFlashHandOffset(item.getConfigType(), stack));
    }

    @Override
    public boolean isHeldGunLowered(LivingEntity shooter, InteractionHand hand)
    {
        return ModClientConfig.get().shotsFromMuzzle && RenderedMuzzles.isLowered(shooter, hand);
    }

    @Override
    public boolean isFirstPersonView(Entity entity)
    {
        return RenderedMuzzles.isFirstPerson(entity);
    }

    @Override
    public void weaponShotEffects(String weapon, Vec3 origin, Vec3 direction, float scale, boolean heavy)
    {
        var type = FlansModApi.getType(weapon).orElse(null);
        WeaponShotEffects.mounted(type instanceof GunType gun ? gun : null, origin, direction, scale, heavy);
    }

    @Override
    public void spawnMuzzleFlashParticle(UUID playerUUID, InteractionHand hand, String particleType, float scale, boolean showToShooter)
    {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null)
            return;

        LivingEntity shooter = muzzleFlashShooter(mc, playerUUID);
        if (shooter == null)
            return;

        boolean localShooter = shooter == mc.player;
        boolean localFirstPerson = localShooter && mc.options.getCameraType() == CameraType.FIRST_PERSON;
        if (localShooter)
        {
            ItemStack localStack = shooter.getItemInHand(hand);
            if (!(localStack.getItem() instanceof GunItem localGunItem))
                return;
            if (!showToShooter || (localFirstPerson && !localGunItem.getConfigType().isShowMuzzleFlashParticlesFirstPerson()))
                return;
        }

        ItemStack gunStack = shooter.getItemInHand(hand);
        if (!(gunStack.getItem() instanceof GunItem gunItem))
            return;

        GunType gunType = gunItem.getConfigType();
        Vector3f shoulderOffset = new Vector3f();
        Vector3f.add(shoulderOffset, gunType.getMuzzleFlashParticlesShoulderOffset(), shoulderOffset);

        Vector3f handOffset = getMuzzleFlashHandOffset(gunType, gunStack);
        if (localFirstPerson)
            Vector3f.add(handOffset, new Vector3f(-0.7F, -0.35F, 0.1F), handOffset);
        Vector3f.add(handOffset, gunType.getMuzzleFlashParticlesHandOffset(), handOffset);

        Vec3 pos = getMuzzleFlashPosition(shooter, hand, shoulderOffset, handOffset);
        Vec3 velocity = getMuzzleFlashVelocity(shooter, mc);
        ParticleHelper.spawnFromString(particleType, pos.x, pos.y, pos.z, velocity.x, velocity.y, velocity.z, scale);
    }

    private static Vector3f getMuzzleFlashHandOffset(GunType gunType, ItemStack gunStack)
    {
        Vector3f muzzlePoint = new Vector3f(0.5F, 0.22F, 0F);
        if (ModelCache.getOrLoadTypeModel(gunType) instanceof ModelGun model)
        {
            if (model.getMuzzleFlashPoint() != null && !model.getMuzzleFlashPoint().equals(ModelGun.getInvalid()))
                muzzlePoint = new Vector3f(model.getMuzzleFlashPoint().x, model.getMuzzleFlashPoint().y, model.getMuzzleFlashPoint().z);
            else if (model.getBarrelAttachPoint() != null)
                muzzlePoint = new Vector3f(model.getBarrelAttachPoint().x, model.getBarrelAttachPoint().y, model.getBarrelAttachPoint().z);

            AttachmentType barrelAttachment = gunType.getBarrel(gunStack);
            if (barrelAttachment != null && ModelCache.getOrLoadTypeModel(barrelAttachment) instanceof ModelAttachment barrelModel)
            {
                muzzlePoint = barrelModel.getMuzzleFlashPoint(muzzlePoint, model.getBarrelAttachPoint());
            }
            else if (model.getDefaultBarrelFlashPoint() != null)
            {
                muzzlePoint = Vector3f.add(muzzlePoint, model.getDefaultBarrelFlashPoint(), null);
            }
        }
        return muzzlePoint.scale(gunType.getModelScale());
    }

    /**
     * Modern port of 1.7.10 PlayerItemPositionUtils.GetPlayerHandPosition.
     * Gun-model X is the barrel direction; it must be transformed by the arm
     * axes rather than interpreted as a camera-space sideways offset.
     */
    private static Vec3 getMuzzleFlashPosition(LivingEntity player, InteractionHand hand, Vector3f shoulderOffset, Vector3f handOffset)
    {
        boolean offHand = hand == InteractionHand.OFF_HAND;
        float side = offHand ? -1.0F : 1.0F;
        if (player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT)
            side = -side;

        RotatedAxes bodyAxes = new RotatedAxes(player.yBodyRot + 90.0F, 0.0F, 0.0F);
        // The legacy shoulder joint was fixed at 22/16 blocks. Deriving it from
        // eye height keeps the same standing-player placement while following
        // crouching and entities whose dimensions have been changed.
        double shoulderHeight = player.getEyeHeight() - (1.62D - 22.0D / 16.0D);
        Vec3 pos = player.position().add(toVec3(bodyAxes.getYAxis()).scale(shoulderHeight)).subtract(toVec3(bodyAxes.getZAxis()).scale(side * 6.0D / 16.0D));

        Vector3f adjustedShoulderOffset = new Vector3f(shoulderOffset.x, shoulderOffset.y, shoulderOffset.z * side);
        pos = pos.add(toVec3(bodyAxes.findLocalVectorGlobally(toJoml(adjustedShoulderOffset))));

        RotatedAxes armAxes = new RotatedAxes(player.getYHeadRot() + 90.0F - 8.0F * side, player.getXRot(), 0.0F);
        pos = pos.add(toVec3(armAxes.getXAxis()).scale(10.0D / 16.0D));

        Vector3f adjustedHandOffset = new Vector3f(handOffset.x, handOffset.y, handOffset.z * side);
        return pos.add(toVec3(armAxes.findLocalVectorGlobally(toJoml(adjustedHandOffset))));
    }

    private static Vec3 getMuzzleFlashVelocity(LivingEntity player, Minecraft minecraft)
    {
        RotatedAxes axes = new RotatedAxes(player.getYHeadRot() + 90.0F, player.getXRot(), 0.0F);
        org.joml.Vector3f velocity = axes.getXAxis();
        velocity.add(minecraft.level.random.nextFloat() * 2.0F - 1.0F, minecraft.level.random.nextFloat() * 2.0F - 1.0F, minecraft.level.random.nextFloat() * 2.0F - 1.0F);
        velocity.mul(0.05F);
        return toVec3(velocity);
    }

    private static LivingEntity muzzleFlashShooter(Minecraft minecraft, UUID uuid)
    {
        Player player = minecraft.level.getPlayerByUUID(uuid);
        if (player != null)
            return player;
        for (Entity entity : minecraft.level.entitiesForRendering())
        {
            if (entity instanceof LivingEntity living && living.getUUID().equals(uuid))
                return living;
        }
        return null;
    }

    private static org.joml.Vector3f toJoml(Vector3f vector)
    {
        return new org.joml.Vector3f(vector.x, vector.y, vector.z);
    }

    private static Vec3 toVec3(org.joml.Vector3f vector)
    {
        return new Vec3(vector.x, vector.y, vector.z);
    }

    @Override
    public List<DerivedMuzzle> deriveMuzzles(DriveableType type)
    {
        if (type == null)
            return List.of();
        // In singleplayer this also runs on the server thread, for the debug
        // command. Loading a model there would read the texture atlas off the
        // render thread, so away from it take only what rendering has cached.
        Object loaded = Minecraft.getInstance().isSameThread() ? ModelCache.getOrLoadTypeModel(type) : ModelCache.getLoadedTypeModel(type);
        if (!(loaded instanceof ModelDriveable model))
            return List.of();
        return MuzzleMeasurements.deriveMuzzles(model, driveableInputs(type));
    }

    @Override
    public List<DerivedMuzzle> derivePrimaryBarrels(DriveableType type)
    {
        if (type == null)
            return List.of();
        // As deriveMuzzles: off the render thread, only take what is already loaded.
        Object loaded = Minecraft.getInstance().isSameThread() ? ModelCache.getOrLoadTypeModel(type) : ModelCache.getLoadedTypeModel(type);
        if (!(loaded instanceof ModelDriveable model))
            return List.of();
        return MuzzleMeasurements.derivePrimaryBarrels(model, driveableInputs(type));
    }

    private static MuzzleMeasurements.DriveableInputs driveableInputs(DriveableType type)
    {
        List<MuzzleMeasurements.SeatGun> seatGuns = new ArrayList<>();
        for (int seat = 1; seat <= type.getNumPassengers(); seat++)
        {
            SeatInfo info = type.getSeat(seat);
            if (info != null && info.getGunType() != null && !HandheldGunMount.isMounted(info) && info.getGunName() != null)
                seatGuns.add(new MuzzleMeasurements.SeatGun(seat, info.getGunName()));
        }
        return new MuzzleMeasurements.DriveableInputs(type instanceof PlaneType, type.getModelScale(), type.getVehicleGunModelScale(), seatGuns);
    }

    @Override
    public List<Vec3> deriveAAGunBarrelOffsets(AAGunType type)
    {
        if (type == null)
            return List.of();
        // As deriveMuzzles: off the render thread, only take what is already loaded.
        Object loaded = Minecraft.getInstance().isSameThread() ? ModelCache.getOrLoadTypeModel(type) : ModelCache.getLoadedTypeModel(type);
        if (!(loaded instanceof ModelAAGun model))
            return List.of();
        return MuzzleMeasurements.deriveAAGunBarrelOffsets(model, type.getNumBarrels());
    }

    @Override
    public boolean isDebugMode()
    {
        return ModClient.isDebug();
    }

    @Override
    public void setDebugMode(boolean value)
    {
        ModClient.setDebug(value);
    }

    public void spawnDebugVector(Vec3 start, Vec3 end, int lifeTime, float red, float green, float blue)
    {
        DebugHelper.spawnDebugVector(start, end, lifeTime, red, green, blue);
    }

    public void spawnDebugVector(Vec3 start, Vec3 end, int lifeTime)
    {
        DebugHelper.spawnDebugVector(start, end, lifeTime, 1F, 1F, 1F);
    }

    public void spawnDebugDot(Vec3 position, int lifeTime, float red, float green, float blue)
    {
        DebugHelper.spawnDebugDot(position, lifeTime, red, green, blue);
    }

    public void spawnDebugDot(Vec3 position, int lifeTime)
    {
        DebugHelper.spawnDebugDot(position, lifeTime, 1F, 1F, 1F);
    }

    @Override
    public boolean hasFancyGraphics()
    {
        return ModClient.hasFancyGraphics();
    }

    @Override
    public void spawnTrail(String trailTexture, Vec3 origin, Supplier<Vec3> visibleOrigin, Vec3 hitPos, float width, float length, float bulletSpeed)
    {
        ResourceLocation resLoc = ResourceLocation.fromNamespaceAndPath(FlansMod.FLANSMOD_ID, "textures/skins/" + trailTexture + FileUtils.PNG_EXTENSION);
        InstantBulletRenderer.addTrail(new InstantShotTrail(origin, visibleOrigin, hitPos, width, length, bulletSpeed, resLoc));
    }

    @Override
    public void updateHitMarker(int time, float penAmount, boolean headshot, boolean explosionHit)
    {
        ModClient.setHitMarkerTime(time);
        ModClient.setHitMarkerPenAmount(penAmount);
        ModClient.setHitMarkerHeadshot(headshot);
        ModClient.setHitMarkerExplosion(explosionHit);
    }

    @Override
    public void updateFlash(boolean value, int time)
    {
        if (value)
            ModClient.startFlash(time);
    }

    @Override
    public void addCombatFeedback(boolean explosion, float intensity, float direction)
    {
        var player = Minecraft.getInstance().player;
        if (player == null)
            return;
        if (explosion && ModCommonConfig.get().explosionScreenShake())
            CombatScreenEffects.addExplosion(intensity, Util.getMillis(), ModCommonConfig.get().explosionShakeDuration());
        else if (!explosion && ModCommonConfig.get().nearMissSuppression() && Float.isFinite(direction))
        {
            float side = (float) Math.sin(direction - Math.toRadians(player.getYRot()));
            CombatScreenEffects.addSuppression(intensity, side, Util.getMillis(), ModCommonConfig.get().suppressionDuration());
        }
    }

    @Override
    public void playBulletFlyby(String sound, Vec3 position)
    {
        ModClientConfig config = ModClientConfig.get();
        var level = Minecraft.getInstance().level;
        if (config == null || level == null || !config.bulletFlybySounds || config.bulletFlybyVolume <= 0D)
            return;
        float pitch = 1F / (level.random.nextFloat() * 0.4F + 0.8F);
        FlansMod.getSoundEvent(sound).ifPresent(event -> level.playLocalSound(position.x, position.y, position.z, event.get(), SoundSource.HOSTILE, (float) config.bulletFlybyVolume, pitch, false));
    }

    @Override
    public void addVehicleScreenShake(float intensity, float durationSeconds)
    {
        VehicleScreenShake.add(intensity, durationSeconds, Util.getMillis());
    }

    @Override
    public void addScreenShakePunch(float strength)
    {
        GunScreenShake.addPunch(strength);
    }

    @Override
    public void updatePlayerClassSkins(Map<UUID, PlayerClassSkin> playerClasses)
    {
        PlayerSkinOverrides.setPlayerClasses(playerClasses);
    }

    @Override
    public void addKillMessage(KillMessageData message)
    {
        KillMessageFeed.add(message);
    }
}
