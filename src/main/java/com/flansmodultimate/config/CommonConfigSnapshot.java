package com.flansmodultimate.config;

import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;

// spotless:off: one value per line keeps the record, the writer and the reader comparable, as the wire format depends on their order
public record CommonConfigSnapshot(
    int version,

    boolean addAllPaintjobsToCreative,
    boolean validateContentReferencesOnWorldLoad,
    String defaultVehicleEngine,
    String defaultPlaneEngine,
    String defaultMechaEngine,
    float nameTagRenderRange,
    float nameTagSneakRenderRange,
    int noticeSpawnKillTime,

    boolean disableCrosshairForGuns,
    boolean disableCrosshairWhileScoped,
    boolean allowGunCrosshairOverride,
    boolean explosionsBreakBlocks,
    boolean parachutesCanBeHit,
    boolean forceNewExplosionsBreakBlocks,
    boolean flanExplosionsDropBlocks,
    int bonusRegenAmount,
    int bonusRegenTickDelay,
    int bonusRegenFoodLimit,
    double maxPlayerHealth,
    boolean enableKillMessages,
    boolean showDistanceInKillMessage,
    int defaultFlagpoleHeight,
    int bulletSnapshotMin,
    int bulletSnapshotDivisor,
    int bulletTrackingRange,
    int grenadeTrackingRange,
    int deployedGunTrackingRange,
    int aaGunTrackingRange,
    int driveableTrackingRange,
    int flanNpcTrackingRange,
    boolean loadChunksToSimulationDistance,

    float headshotDamageModifier,
    float chestshotDamageModifier,
    float armshotDamageModifier,
    float legshotModifier,
    boolean splitHeadAndTorsoHitboxes,
    float faceshotDamageModifier,
    float napeshotDamageModifier,
    float backshotDamageModifier,
    float vehicleWheelSeatExplosionModifier,
    boolean driveableCollisionsBreakBlocks,
    boolean autoRefillVehicleAmmo,
    boolean gunsInDestroyedPartsWork,

    EnumBreakableArmor breakableArmor,
    int defaultArmorDurability,
    int defaultArmorEnchantability,
    boolean forceDefenseAsModernArmor,
    int ambientMobArmorSpawnRate,
    int ambientMobArmorDropRate,
    int ambientMobArmorDropDurabilityMin,
    int ambientMobArmorDropDurabilityMax,
    boolean addChestLoot,

    SpeciesConfigSnapshot species,

    boolean gunsAlwaysUsableByPlayersInCreativeMode,
    boolean forceAllowAllAttachments,
    boolean disableDualWielding,
    boolean reloadOnEmptyFire,
    boolean gunDevMode,
    float gunDamageModifier,
    float gunRecoilModifier,
    float gunHitKnockbackModifier,
    float gunShooterKnockbackModifier,
    float gunDispersionModifier,
    float gunAccuracySpreadModifier,
    float defaultADSSpreadMultiplier,
    float defaultADSSpreadMultiplierShotgun,
    boolean cancelReloadOnWeaponSwitch,
    boolean combineAmmoOnReload,
    boolean ammoToUpperInventoryOnReload,
    boolean preferOffhandAmmoOnReload,
    boolean realisticRecoil,
    boolean enableSightDownwardMovement,
    boolean disableSprintHipFireByDefault,
    boolean muzzleFlashParticlesDefault,
    EnumPlayerAimPose playerAimPose,
    EnumEntityAimPose entityAimPose,
    boolean allowProne,

    boolean shootablesCanBreakGlass,
    float newDamageSystemDamageReference,
    float newDamageSystemExplosiveDamageReference,
    float newDamageSystemExplosivePowerReference,
    float newDamageSystemExplosiveRadiusReference,
    float newDamageSystemBlastRadiusReference,
    float newDamageSystemBlastFalloffSharpness,
    int shootableDefaultRespawnTime,
    boolean shootableProximityTriggerFriendlyFire,
    double lockOnRange,
    int flakParticlesRange,
    double entityHitParticleRange,
    double blockHitParticleRange,
    int smokeParticlesCount,
    double smokeParticlesRange,

    float reloadSoundRange,
    float gunActionSoundRange,
    float meleeSoundRange,
    float grenadeThrowSoundRange,
    float gunLockOnSoundRange,
    float gunFireSoundRange,
    float explosionSoundRange,
    float vehicleSoundRange,
    float planeSoundRange,
    float vehicleUtilitySoundRange,
    float vehicleFlareSoundRange,
    float vehicleLockOnSoundRange,
    float vehicleLockedOnSoundRange,
    float bulletHitSoundRange,
    float grenadeStickSoundRange,
    float grenadeFlashSoundRange,
    boolean overridePackSoundRanges,

    boolean useNewPenetrationSystem,
    boolean enableBlockPenetration,
    double blockPenetrationModifier,
    double kineticPenetrationReference,

    List<String> penetrableBlocksLines,

    boolean enableDigitalAmmoSystem,
    int digitalAmmoDefaultAmount,
    int digitalAmmoMaxAmount,
    int digitalAmmoNumTypes,
    List<String> digitalAmmoSupplyBlocks,
    int digitalAmmoSupplyAmount,

    List<String> dimensionGravityFactors,
    List<String> dimensionDragFactors,
    boolean forceLegacyPlanePhysics,
    boolean forceLegacyVehiclePhysics,
    boolean enableAircraftRollSelfLeveling,
    double realisticAircraftReferenceSpeedScale,
    double realisticAircraftThrottleResponse,
    double realisticPlaneSpeedScale,
    double realisticGroundVehicleSpeedScale,
    FlightConfigSnapshot flight,
    double maxVehicleSpeedKmh,
    boolean forceLegacyVehicleKnockback,
    double vehicleKnockbackReferenceMassKg,
    double fallbackGroundVehicleMassTons,
    double fallbackAircraftMassTons,
    double fallbackAAGunMassTons,
    double realisticVehicleHealthScale,
    double maxArmorImpactAngleDeg,
    double armoredBlastResistanceKPaPerMm,
    double minimumBlastDistanceMeters,
    double maxExplosionRadius,
    double maxBlastRadius,
    double heatDamageReference,
    double heatCrewSpallDamage,

    boolean distantContactsEnabled,
    double distantContactRange,
    int distantContactUpdateInterval,
    int distantContactMaxCount,
    double distantExplosionRange,
    double distantExplosionMinRadius,

    boolean enchantmentModuleEnabled,

    List<String> fluidFuelLines,
    double vehicleThrottleDecayMultiplier,
    boolean nearMissSuppression,
    double suppressionRangeMultiplier,
    double suppressionIntensity,
    boolean suppressionAffectsRiders,
    boolean bulletFlybySounds,
    double bulletFlybyRangeMultiplier,
    int driveableWreckLifetime,
    double driveableMeleeDamageThreshold,
    boolean forceUncensoredContent,
    boolean uncensoredContentByDefault,
    boolean showBotKillsInKillFeed,
    double explosionParticleRange,
    double airBrakeEffectiveness,
    double airBrakeAssistDeceleration,
    double airBrakeAssistReferenceSpeedKmh,
    boolean enableRealisticAircraftDamage,
    AmmoDetonationConfigSnapshot ammoDetonation,
    boolean vehicleScreenShake,
    boolean gunScreenShake,
    boolean explosionScreenShake,
    double explosionShakeIntensity,
    double explosionShakeDuration,
    double suppressionDuration,
    double suppressionCameraRoll,
    double suppressionVignette,
    double landingFlapDragEffectiveness,
    double landingFlapAssistDeceleration,
    double landingFlapGearDragMultiplier,
    boolean enableAfterburners,
    double afterburnerJetDryThrustRatio,
    double afterburnerPistonDryPowerRatio,
    double afterburnerThrottleDetent,
    double afterburnerSpoolSeconds,
    double afterburnerFuelMultiplier,
    boolean enableSurfaceTraction,
    boolean foreignWeaponsMeetVehicleArmor,
    double foreignWeaponPenetrationPerDamage,
    double foreignWeaponVehicleDamageMultiplier,
    List<String> foreignHitscanWeapons,
    boolean superbWarfareVehicleDamageTypes,
    double superbWarfareArmorPiercingPenetration,
    double superbWarfareShellPenetration,
    boolean modCompatibilityMappings,
    boolean mirrorTeamsToScoreboard,
    boolean classAttachmentChoice,
    AbilityConfigSnapshot abilities
)
{
    public static final int CURRENT_VERSION = 71;

    public static void write(FriendlyByteBuf buf, CommonConfigSnapshot s)
    {
        buf.writeVarInt(s.version);

        buf.writeBoolean(s.addAllPaintjobsToCreative);
        buf.writeBoolean(s.validateContentReferencesOnWorldLoad);
        buf.writeUtf(s.defaultVehicleEngine, 32767);
        buf.writeUtf(s.defaultPlaneEngine, 32767);
        buf.writeUtf(s.defaultMechaEngine, 32767);
        buf.writeFloat(s.nameTagRenderRange);
        buf.writeFloat(s.nameTagSneakRenderRange);
        buf.writeVarInt(s.noticeSpawnKillTime);

        buf.writeBoolean(s.disableCrosshairForGuns);
        buf.writeBoolean(s.disableCrosshairWhileScoped);
        buf.writeBoolean(s.allowGunCrosshairOverride);
        buf.writeBoolean(s.explosionsBreakBlocks);
        buf.writeBoolean(s.parachutesCanBeHit);
        buf.writeBoolean(s.forceNewExplosionsBreakBlocks);
        buf.writeBoolean(s.flanExplosionsDropBlocks);
        buf.writeVarInt(s.bonusRegenAmount);
        buf.writeVarInt(s.bonusRegenTickDelay);
        buf.writeVarInt(s.bonusRegenFoodLimit);
        buf.writeDouble(s.maxPlayerHealth);
        buf.writeBoolean(s.enableKillMessages);
        buf.writeBoolean(s.showDistanceInKillMessage);
        buf.writeVarInt(s.defaultFlagpoleHeight);
        buf.writeVarInt(s.bulletSnapshotMin);
        buf.writeVarInt(s.bulletSnapshotDivisor);
        buf.writeVarInt(s.bulletTrackingRange);
        buf.writeVarInt(s.grenadeTrackingRange);
        buf.writeVarInt(s.deployedGunTrackingRange);
        buf.writeVarInt(s.aaGunTrackingRange);
        buf.writeVarInt(s.driveableTrackingRange);
        buf.writeVarInt(s.flanNpcTrackingRange);
        buf.writeBoolean(s.loadChunksToSimulationDistance);

        buf.writeFloat(s.headshotDamageModifier);
        buf.writeFloat(s.chestshotDamageModifier);
        buf.writeFloat(s.armshotDamageModifier);
        buf.writeFloat(s.legshotModifier);
        buf.writeBoolean(s.splitHeadAndTorsoHitboxes);
        buf.writeFloat(s.faceshotDamageModifier);
        buf.writeFloat(s.napeshotDamageModifier);
        buf.writeFloat(s.backshotDamageModifier);
        buf.writeFloat(s.vehicleWheelSeatExplosionModifier);
        buf.writeBoolean(s.driveableCollisionsBreakBlocks);
        buf.writeBoolean(s.autoRefillVehicleAmmo);
        buf.writeBoolean(s.gunsInDestroyedPartsWork);

        buf.writeEnum(s.breakableArmor);
        buf.writeVarInt(s.defaultArmorDurability);
        buf.writeVarInt(s.defaultArmorEnchantability);
        buf.writeBoolean(s.forceDefenseAsModernArmor);
        buf.writeVarInt(s.ambientMobArmorSpawnRate);
        buf.writeVarInt(s.ambientMobArmorDropRate);
        buf.writeVarInt(s.ambientMobArmorDropDurabilityMin);
        buf.writeVarInt(s.ambientMobArmorDropDurabilityMax);
        buf.writeBoolean(s.addChestLoot);

        SpeciesConfigSnapshot.write(buf, s.species);

        buf.writeBoolean(s.gunsAlwaysUsableByPlayersInCreativeMode);
        buf.writeBoolean(s.forceAllowAllAttachments);
        buf.writeBoolean(s.disableDualWielding);
        buf.writeBoolean(s.reloadOnEmptyFire);
        buf.writeBoolean(s.gunDevMode);
        buf.writeFloat(s.gunDamageModifier);
        buf.writeFloat(s.gunRecoilModifier);
        buf.writeFloat(s.gunHitKnockbackModifier);
        buf.writeFloat(s.gunShooterKnockbackModifier);
        buf.writeFloat(s.gunDispersionModifier);
        buf.writeFloat(s.gunAccuracySpreadModifier);
        buf.writeFloat(s.defaultADSSpreadMultiplier);
        buf.writeFloat(s.defaultADSSpreadMultiplierShotgun);
        buf.writeBoolean(s.cancelReloadOnWeaponSwitch);
        buf.writeBoolean(s.combineAmmoOnReload);
        buf.writeBoolean(s.ammoToUpperInventoryOnReload);
        buf.writeBoolean(s.preferOffhandAmmoOnReload);
        buf.writeBoolean(s.realisticRecoil);
        buf.writeBoolean(s.enableSightDownwardMovement);
        buf.writeBoolean(s.disableSprintHipFireByDefault);
        buf.writeBoolean(s.muzzleFlashParticlesDefault);
        buf.writeEnum(s.playerAimPose);
        buf.writeEnum(s.entityAimPose);
        buf.writeBoolean(s.allowProne);

        buf.writeBoolean(s.shootablesCanBreakGlass);
        buf.writeFloat(s.newDamageSystemDamageReference);
        buf.writeFloat(s.newDamageSystemExplosiveDamageReference);
        buf.writeFloat(s.newDamageSystemExplosivePowerReference);
        buf.writeFloat(s.newDamageSystemExplosiveRadiusReference);
        buf.writeFloat(s.newDamageSystemBlastRadiusReference);
        buf.writeFloat(s.newDamageSystemBlastFalloffSharpness);
        buf.writeVarInt(s.shootableDefaultRespawnTime);
        buf.writeBoolean(s.shootableProximityTriggerFriendlyFire);
        buf.writeDouble(s.lockOnRange);
        buf.writeVarInt(s.flakParticlesRange);
        buf.writeDouble(s.entityHitParticleRange);
        buf.writeDouble(s.blockHitParticleRange);
        buf.writeVarInt(s.smokeParticlesCount);
        buf.writeDouble(s.smokeParticlesRange);

        buf.writeFloat(s.reloadSoundRange);
        buf.writeFloat(s.gunActionSoundRange);
        buf.writeFloat(s.meleeSoundRange);
        buf.writeFloat(s.grenadeThrowSoundRange);
        buf.writeFloat(s.gunLockOnSoundRange);
        buf.writeFloat(s.gunFireSoundRange);
        buf.writeFloat(s.explosionSoundRange);
        buf.writeFloat(s.vehicleSoundRange);
        buf.writeFloat(s.planeSoundRange);
        buf.writeFloat(s.vehicleUtilitySoundRange);
        buf.writeFloat(s.vehicleFlareSoundRange);
        buf.writeFloat(s.vehicleLockOnSoundRange);
        buf.writeFloat(s.vehicleLockedOnSoundRange);
        buf.writeFloat(s.bulletHitSoundRange);
        buf.writeFloat(s.grenadeStickSoundRange);
        buf.writeFloat(s.grenadeFlashSoundRange);
        buf.writeBoolean(s.overridePackSoundRanges);

        buf.writeBoolean(s.useNewPenetrationSystem);
        buf.writeBoolean(s.enableBlockPenetration);
        buf.writeDouble(s.blockPenetrationModifier);
        buf.writeDouble(s.kineticPenetrationReference);

        buf.writeVarInt(s.penetrableBlocksLines.size());
        for (String line : s.penetrableBlocksLines)
            buf.writeUtf(line, 32767);

        buf.writeBoolean(s.enableDigitalAmmoSystem);
        buf.writeVarInt(s.digitalAmmoDefaultAmount);
        buf.writeVarInt(s.digitalAmmoMaxAmount);
        buf.writeVarInt(s.digitalAmmoNumTypes);
        buf.writeVarInt(s.digitalAmmoSupplyBlocks.size());
        for (String block : s.digitalAmmoSupplyBlocks)
            buf.writeUtf(block, 32767);
        buf.writeVarInt(s.digitalAmmoSupplyAmount);

        buf.writeVarInt(s.dimensionGravityFactors.size());
        for (String line : s.dimensionGravityFactors)
            buf.writeUtf(line, 32767);
        buf.writeVarInt(s.dimensionDragFactors.size());
        for (String line : s.dimensionDragFactors)
            buf.writeUtf(line, 32767);
        buf.writeBoolean(s.forceLegacyPlanePhysics);
        buf.writeBoolean(s.forceLegacyVehiclePhysics);
        buf.writeBoolean(s.enableAircraftRollSelfLeveling);
        buf.writeDouble(s.realisticAircraftReferenceSpeedScale);
        buf.writeDouble(s.realisticAircraftThrottleResponse);
        buf.writeDouble(s.realisticPlaneSpeedScale);
        buf.writeDouble(s.realisticGroundVehicleSpeedScale);
        s.flight.write(buf);
        buf.writeDouble(s.maxVehicleSpeedKmh);
        buf.writeBoolean(s.forceLegacyVehicleKnockback);
        buf.writeDouble(s.vehicleKnockbackReferenceMassKg);
        buf.writeDouble(s.fallbackGroundVehicleMassTons);
        buf.writeDouble(s.fallbackAircraftMassTons);
        buf.writeDouble(s.fallbackAAGunMassTons);
        buf.writeDouble(s.realisticVehicleHealthScale);
        buf.writeDouble(s.maxArmorImpactAngleDeg);
        buf.writeDouble(s.armoredBlastResistanceKPaPerMm);
        buf.writeDouble(s.minimumBlastDistanceMeters);
        buf.writeDouble(s.maxExplosionRadius);
        buf.writeDouble(s.maxBlastRadius);
        buf.writeDouble(s.heatDamageReference);
        buf.writeDouble(s.heatCrewSpallDamage);

        buf.writeBoolean(s.distantContactsEnabled);
        buf.writeDouble(s.distantContactRange);
        buf.writeVarInt(s.distantContactUpdateInterval);
        buf.writeVarInt(s.distantContactMaxCount);
        buf.writeDouble(s.distantExplosionRange);
        buf.writeDouble(s.distantExplosionMinRadius);

        buf.writeBoolean(s.enchantmentModuleEnabled);

        buf.writeVarInt(s.fluidFuelLines.size());
        for (String line : s.fluidFuelLines)
            buf.writeUtf(line, 32767);
        buf.writeDouble(s.vehicleThrottleDecayMultiplier);
        buf.writeBoolean(s.nearMissSuppression);
        buf.writeDouble(s.suppressionRangeMultiplier);
        buf.writeDouble(s.suppressionIntensity);
        buf.writeBoolean(s.suppressionAffectsRiders);
        buf.writeBoolean(s.bulletFlybySounds);
        buf.writeDouble(s.bulletFlybyRangeMultiplier);
        buf.writeVarInt(s.driveableWreckLifetime);
        buf.writeDouble(s.driveableMeleeDamageThreshold);
        buf.writeBoolean(s.forceUncensoredContent);
        buf.writeBoolean(s.uncensoredContentByDefault);
        buf.writeBoolean(s.showBotKillsInKillFeed);
        buf.writeDouble(s.explosionParticleRange);
        buf.writeDouble(s.airBrakeEffectiveness);
        buf.writeDouble(s.airBrakeAssistDeceleration);
        buf.writeDouble(s.airBrakeAssistReferenceSpeedKmh);
        buf.writeBoolean(s.enableRealisticAircraftDamage);
        AmmoDetonationConfigSnapshot.write(buf, s.ammoDetonation);
        buf.writeBoolean(s.vehicleScreenShake);
        buf.writeBoolean(s.gunScreenShake);
        buf.writeBoolean(s.explosionScreenShake);
        buf.writeDouble(s.explosionShakeIntensity);
        buf.writeDouble(s.explosionShakeDuration);
        buf.writeDouble(s.suppressionDuration);
        buf.writeDouble(s.suppressionCameraRoll);
        buf.writeDouble(s.suppressionVignette);
        buf.writeDouble(s.landingFlapDragEffectiveness);
        buf.writeDouble(s.landingFlapAssistDeceleration);
        buf.writeDouble(s.landingFlapGearDragMultiplier);
        buf.writeBoolean(s.enableAfterburners);
        buf.writeDouble(s.afterburnerJetDryThrustRatio);
        buf.writeDouble(s.afterburnerPistonDryPowerRatio);
        buf.writeDouble(s.afterburnerThrottleDetent);
        buf.writeDouble(s.afterburnerSpoolSeconds);
        buf.writeDouble(s.afterburnerFuelMultiplier);
        buf.writeBoolean(s.enableSurfaceTraction);
        buf.writeBoolean(s.foreignWeaponsMeetVehicleArmor);
        buf.writeDouble(s.foreignWeaponPenetrationPerDamage);
        buf.writeDouble(s.foreignWeaponVehicleDamageMultiplier);
        buf.writeVarInt(s.foreignHitscanWeapons.size());
        for (String line : s.foreignHitscanWeapons)
            buf.writeUtf(line, 32767);
        buf.writeBoolean(s.superbWarfareVehicleDamageTypes);
        buf.writeDouble(s.superbWarfareArmorPiercingPenetration);
        buf.writeDouble(s.superbWarfareShellPenetration);
        buf.writeBoolean(s.modCompatibilityMappings);
        buf.writeBoolean(s.mirrorTeamsToScoreboard);
        buf.writeBoolean(s.classAttachmentChoice);
        AbilityConfigSnapshot.write(buf, s.abilities);
    }

    public static CommonConfigSnapshot read(FriendlyByteBuf buf)
    {
        return new CommonConfigSnapshot(
            readVersion(buf),

            buf.readBoolean(),
            buf.readBoolean(),
            buf.readUtf(32767),
            buf.readUtf(32767),
            buf.readUtf(32767),
            buf.readFloat(),
            buf.readFloat(),
            buf.readVarInt(),

            buf.readBoolean(),
            buf.readBoolean(),
            buf.readBoolean(),
            buf.readBoolean(),
            buf.readBoolean(),
            buf.readBoolean(),
            buf.readBoolean(),
            buf.readVarInt(),
            buf.readVarInt(),
            buf.readVarInt(),
            buf.readDouble(),
            buf.readBoolean(),
            buf.readBoolean(),
            buf.readVarInt(),
            buf.readVarInt(),
            buf.readVarInt(),
            buf.readVarInt(),
            buf.readVarInt(),
            buf.readVarInt(),
            buf.readVarInt(),
            buf.readVarInt(),
            buf.readVarInt(),
            buf.readBoolean(),

            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readBoolean(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readBoolean(),
            buf.readBoolean(),
            buf.readBoolean(),

            buf.readEnum(EnumBreakableArmor.class),
            buf.readVarInt(),
            buf.readVarInt(),
            buf.readBoolean(),
            buf.readVarInt(),
            buf.readVarInt(),
            buf.readVarInt(),
            buf.readVarInt(),
            buf.readBoolean(),

            SpeciesConfigSnapshot.read(buf),

            buf.readBoolean(),
            buf.readBoolean(),
            buf.readBoolean(),
            buf.readBoolean(),
            buf.readBoolean(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readBoolean(),
            buf.readBoolean(),
            buf.readBoolean(),
            buf.readBoolean(),
            buf.readBoolean(),
            buf.readBoolean(),
            buf.readBoolean(),
            buf.readBoolean(),
            buf.readEnum(EnumPlayerAimPose.class),
            buf.readEnum(EnumEntityAimPose.class),
            buf.readBoolean(),

            buf.readBoolean(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readVarInt(),
            buf.readBoolean(),
            buf.readDouble(),
            buf.readVarInt(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readVarInt(),
            buf.readDouble(),

            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readBoolean(),

            buf.readBoolean(),
            buf.readBoolean(),
            buf.readDouble(),
            buf.readDouble(),

            List.copyOf(readLines(buf)),

            buf.readBoolean(),
            buf.readVarInt(),
            buf.readVarInt(),
            buf.readVarInt(),
            List.copyOf(readLines(buf)),
            buf.readVarInt(),

            List.copyOf(readLines(buf)),
            List.copyOf(readLines(buf)),
            buf.readBoolean(),
            buf.readBoolean(),
            buf.readBoolean(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readDouble(),
            FlightConfigSnapshot.read(buf),
            buf.readDouble(),
            buf.readBoolean(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readDouble(),

            buf.readBoolean(),
            buf.readDouble(),
            buf.readVarInt(),
            buf.readVarInt(),
            buf.readDouble(),
            buf.readDouble(),

            buf.readBoolean(),

            List.copyOf(readLines(buf)),
            buf.readDouble(),
            buf.readBoolean(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readBoolean(),
            buf.readBoolean(),
            buf.readDouble(),
            buf.readVarInt(),
            buf.readDouble(),
            buf.readBoolean(),
            buf.readBoolean(),
            buf.readBoolean(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readBoolean(),
            AmmoDetonationConfigSnapshot.read(buf),
            buf.readBoolean(),
            buf.readBoolean(),
            buf.readBoolean(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readBoolean(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readBoolean(),
            buf.readBoolean(),
            buf.readDouble(),
            buf.readDouble(),
            readLines(buf),
            buf.readBoolean(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readBoolean(),
            buf.readBoolean(),
            buf.readBoolean(),
            AbilityConfigSnapshot.read(buf)
        );
    }

    private static int readVersion(FriendlyByteBuf buf) throws IllegalStateException
    {
        int ver = buf.readVarInt();
        if (ver != CURRENT_VERSION)
            throw new IllegalStateException("Unsupported config snapshot version: " + ver);
        return ver;
    }

    private static List<String> readLines(FriendlyByteBuf buf)
    {
        int n = buf.readVarInt();
        List<String> lines = new ArrayList<>(n);
        for (int i = 0; i < n; i++)
            lines.add(buf.readUtf(32767));
        return lines;
    }
}
// spotless:on
