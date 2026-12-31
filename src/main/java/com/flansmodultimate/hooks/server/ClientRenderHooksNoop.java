package com.flansmodultimate.hooks.server;

import com.flansmodultimate.client.render.hud.KillMessageData;
import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.driveables.weapons.DerivedMuzzle;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.guns.ImpactSparks;
import com.flansmodultimate.common.teams.PlayerClassSkin;
import com.flansmodultimate.common.types.AAGunType;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.hooks.IClientRenderHooks;
import com.flansmodultimate.platform.client.FlanItemExtensions;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import java.util.function.Supplier;

public final class ClientRenderHooksNoop implements IClientRenderHooks
{
    @Override
    public FlanItemExtensions customItemExtensions()
    {
        return FlanItemExtensions.NONE;
    }

    @Override
    public FlanItemExtensions armorItemExtensions()
    {
        return FlanItemExtensions.NONE;
    }

    @Override
    public void spawnParticle(String s, double x, double y, double z, float scale)
    {
        /* no-op */
    }

    @Override
    public void spawnParticle(String s, double x, double y, double z, double vx, double vy, double vz, float scale)
    {
        /* no-op */
    }

    @Override
    public void spawnParticle(String s, double x, double y, double z, double vx, double vy, double vz, float scale, float lifetimeScale)
    {
        /* no-op */
    }

    @Override
    public void followGuidedProjectile(Entity projectile, @Nullable Entity owner)
    {
        // No camera on a server.
    }

    @Override
    public void remoteDroneFeedLost(String staticSound)
    {
        // No camera feed on a server.
    }

    @Override
    public void spawnImpactSpark(Vec3 position, Vec3 velocity, ImpactSparks sparks)
    {
        /* no-op */
    }

    @Override
    public void spawnTracerBeam(Vec3 start, Vec3 end, float red, float green, float blue, float alpha, float width)
    {
        /* no-op */
    }

    @Override
    public void launchSmokeShell(double x, double y, double z, double vx, double vy, double vz, int fuseTicks)
    {
        /* no-op */
    }

    @Override
    public void spawnSmokeCloud(int sourceId, Vec3 position, int count, String particleType, float radius)
    {
        /* no-op */
    }

    @Override
    public void tickDriveableDamageEffects(Driveable driveable)
    {
        /* no-op */
    }

    @Override
    public void onDriveablePartsDestroyed(Driveable driveable, List<EnumDriveablePart> parts)
    {
        /* no-op */
    }

    @Override
    public void onDriveableWrecked(Driveable driveable)
    {
        /* no-op */
    }

    @Override
    public void onDriveableBrokenUp(Driveable driveable)
    {
        /* no-op */
    }

    @Override
    public void spawnScorchMark(Vec3 position, float radius)
    {
        /* no-op */
    }

    @Override
    public void spawnSustainedParticles(String particleType, double x, double y, double z, double spread, double drift, float scale, int burstSize, int durationTicks, float lifetimeScale)
    {
        /* no-op */
    }

    @Override
    public void spawnSustainedParticles(String hotParticleType, String particleType, int hotTicks, double x, double y, double z, double spread, double drift, float scale, int burstSize,
        int durationTicks, float lifetimeScale)
    {
        /* no-op */
    }

    @Override
    public void spawnExplosionSpectacle(Vec3 position, float craterRadius, float blastRadius, boolean groundBurst, boolean fiery)
    {
        /* no-op */
    }

    @Override
    public void spawnParticle(String s, BlockState state, BlockPos sourcePos, double x, double y, double z, double vx, double vy, double vz, float scale)
    {
        /* no-op */
    }

    @Override
    public void spawnMuzzleFlashParticle(UUID playerUUID, InteractionHand hand, String particleType, float scale, boolean showToShooter)
    {
        /* no-op */
    }

    @Override
    public List<DerivedMuzzle> deriveMuzzles(DriveableType type)
    {
        return List.of();
    }

    @Override
    public List<DerivedMuzzle> derivePrimaryBarrels(DriveableType type)
    {
        return List.of();
    }

    @Override
    public List<Vec3> deriveAAGunBarrelOffsets(AAGunType type)
    {
        return List.of();
    }

    @Override
    public boolean isDebugMode()
    {
        return false;
    }

    @Override
    public void setDebugMode(boolean value)
    {
        /* no-op */
    }

    @Override
    public void spawnDebugVector(Vec3 start, Vec3 end, int lifeTime, float red, float green, float blue)
    {
        /* no-op */
    }

    @Override
    public void spawnDebugVector(Vec3 start, Vec3 end, int lifeTime)
    {
        /* no-op */
    }

    @Override
    public void spawnDebugDot(Vec3 position, int lifeTime, float red, float green, float blue)
    {
        /* no-op */
    }

    @Override
    public void spawnDebugDot(Vec3 position, int lifeTime)
    {
        /* no-op */
    }

    @Override
    public boolean hasFancyGraphics()
    {
        return false;
    }

    @Override
    public void spawnTrail(String trailTexture, Vec3 origin, Supplier<Vec3> visibleOrigin, Vec3 hitPos, float width, float length, float bulletSpeed)
    {
        /* no-op */
    }

    @Override
    public void updateHitMarker(int time, float penAmount, boolean headshot, boolean explosionHit)
    {
        /* no-op */
    }

    @Override
    public void updateFlash(boolean value, int time)
    {
        /* no-op */
    }

    @Override
    public void addCombatFeedback(boolean explosion, float intensity, float direction)
    {
        // Dedicated servers have no camera or suppression overlay.
    }

    @Override
    public void playBulletFlyby(String sound, Vec3 position)
    {
        // Near-miss audio is played only by recipient clients.
    }

    @Override
    public void addVehicleScreenShake(float intensity, float durationSeconds)
    {
        /* no-op */
    }

    @Override
    public void addScreenShakePunch(float strength)
    {
        /* no-op */
    }

    @Override
    public void updatePlayerClassSkins(Map<UUID, PlayerClassSkin> playerClasses)
    {
        /* no-op */
    }

    @Override
    public void addKillMessage(KillMessageData message)
    {
        /* no-op */
    }
}
