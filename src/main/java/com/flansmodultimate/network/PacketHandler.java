package com.flansmodultimate.network;

import com.flansmodultimate.common.outside.OutsideViews;
import com.flansmodultimate.network.client.PacketBleedingState;
import com.flansmodultimate.network.client.PacketJetpackState;
import com.flansmodultimate.network.client.PacketMobJetpack;
import com.flansmodultimate.network.client.PacketProneState;
import com.flansmodultimate.network.client.PacketShieldDown;
import com.flansmodultimate.network.client.PacketSpeciesChoices;
import com.flansmodultimate.network.client.PacketSpeciesSelection;
import com.flansmodultimate.network.client.abilities.*;
import com.flansmodultimate.network.client.config.*;
import com.flansmodultimate.network.client.debug.*;
import com.flansmodultimate.network.client.driveable.*;
import com.flansmodultimate.network.client.effects.*;
import com.flansmodultimate.network.client.eras.PacketEraState;
import com.flansmodultimate.network.client.gun.*;
import com.flansmodultimate.network.client.outside.PacketOutsideEvents;
import com.flansmodultimate.network.client.outside.PacketOutsideWorld;
import com.flansmodultimate.network.client.teams.*;
import com.flansmodultimate.network.server.PacketJetpackRequest;
import com.flansmodultimate.network.server.PacketProneRequest;
import com.flansmodultimate.network.server.PacketAmmoBench;
import com.flansmodultimate.network.server.PacketCraftingChoice;
import com.flansmodultimate.network.server.PacketArmorAttachment;
import com.flansmodultimate.network.server.PacketSelectPaintjob;
import com.flansmodultimate.network.server.PacketSpeciesRequest;
import com.flansmodultimate.network.server.abilities.*;
import com.flansmodultimate.network.server.config.PacketRequestCommonConfig;
import com.flansmodultimate.network.server.config.PacketSetCommonConfigValue;
import com.flansmodultimate.network.server.debug.PacketRequestDebug;
import com.flansmodultimate.network.server.driveable.*;
import com.flansmodultimate.network.server.effects.PacketRequestPlaySound;
import com.flansmodultimate.network.server.gun.*;
import com.flansmodultimate.network.server.recruitment.PacketRecruitmentOrder;
import com.flansmodultimate.network.server.teams.*;
import com.flansmodultimate.platform.PlatformEnvironment;
import com.flansmodultimate.platform.network.NetworkPlatform;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.InvocationTargetException;
import java.util.*;

/**
 * Loader-neutral packet registry and send API. Gameplay packets implement {@link IPacket};
 * the loader-specific transport lives in {@link NetworkPlatform}.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PacketHandler
{
    private static final List<Class<? extends IClientPacket>> CLIENT_PACKET_TYPES = new ArrayList<>();
    private static final List<Class<? extends IServerPacket>> SERVER_PACKET_TYPES = new ArrayList<>();
    private static boolean prepared;

    /** Server-to-client packet types, sorted by class name so every side derives the same network order. */
    public static synchronized List<Class<? extends IClientPacket>> clientPacketTypes()
    {
        preparePacketTypes();
        return Collections.unmodifiableList(CLIENT_PACKET_TYPES);
    }

    /** Client-to-server packet types, sorted by class name so every side derives the same network order. */
    public static synchronized List<Class<? extends IServerPacket>> serverPacketTypes()
    {
        preparePacketTypes();
        return Collections.unmodifiableList(SERVER_PACKET_TYPES);
    }

    private static void preparePacketTypes()
    {
        if (prepared)
            return;

        addClientPackets(PacketAimPoseState.class, PacketAllowDebug.class, PacketApocalypseCountdown.class, PacketArenaGuide.class, PacketArmourImpact.class, PacketBaseEditState.class, PacketCapturePointEditState.class,
            PacketBleedingState.class, PacketBlockHitEffect.class, PacketBulletFlyby.class, PacketBulletTrail.class, PacketCombatFeedback.class, PacketCancelGunReloadClient.class, PacketCancelSound.class,
            PacketCommonConfigValues.class, PacketContentFingerprint.class, PacketDebugHitboxes.class, PacketDeflectorHit.class, PacketDebugShootPoint.class, PacketDistantContacts.class, PacketDistantExplosion.class,
            PacketDriveableBankFired.class, PacketDriveableCrashFireball.class, PacketDriveableCollisionBypass.class, PacketDriveableDamage.class, PacketDriveableDestroyed.class,
            PacketDriveableImpact.class, PacketDriveablePassengerFired.class, PacketDriveablePrediction.class, PacketDriveableRenderState.class, PacketDriveableScreenShake.class, PacketDriveableShakePunch.class,
            PacketEngineLoopSound.class, PacketEraState.class, PacketExplodeParticles.class, PacketFlak.class, PacketFlanExplosionBlockParticles.class, PacketFlanExplosionParticles.class, PacketFlashBang.class, PacketFlyOverAttack.class, PacketGunFireModeClient.class,
            PacketGunHolderAnimation.class, PacketGunLoopSound.class, PacketGunMeleeClient.class, PacketGunMuzzleFlash.class, PacketGunPreferredAmmoClient.class, PacketGunReloadClient.class, PacketGunSecondaryModeClient.class,
            PacketGunShootClient.class, PacketGunShotPose.class, PacketGunToggleClient.class, PacketGunVariableZoomClient.class, PacketHeldItemPresentation.class, PacketHitMarker.class, PacketImpactSparks.class,
            PacketJetpackState.class, PacketKillMessage.class, PacketLoadoutState.class, PacketParticle.class, PacketParticles.class, PacketPassiveAps.class, PacketPlayerClassSkins.class, PacketProneState.class, PacketPlaySound.class,
            PacketLockMarker.class, PacketManoeuvreSound.class, PacketMeleeBlock.class, PacketMobJetpack.class, PacketBulletDeflect.class, PacketShieldDown.class, PacketWeaponShotEffects.class, PacketSmokeShell.class, PacketSyncCommonConfig.class, PacketSyncDigitalAmmo.class, PacketRadarContacts.class, PacketRankUp.class, PacketTeamsObjectives.class,
            PacketTeamsState.class, PacketEditorState.class, PacketCommandCentreState.class, PacketSpawnerEditState.class, PacketBannerEditState.class, PacketPresetResult.class, PacketRemoteDroneFeedLost.class, PacketOutsideEvents.class, PacketOutsideWorld.class, PacketAbilityState.class,
            PacketAbilityEnergy.class, PacketAbilityCast.class, PacketAbilityHold.class, PacketAbilitySense.class, PacketSpeciesChoices.class, PacketSpeciesSelection.class);
        addServerPackets(PacketAimPosePreference.class, PacketBaseEditAction.class, ArmorBoxBuyPacket.class, PacketDeployedGunInput.class, PacketDistantSubscription.class, PacketDriveableInput.class, PacketLoadDriveableAmmo.class, PacketFireControlRange.class, PacketAutopilot.class, PacketCrashPrevention.class,
            PacketBuyWeapon.class, PacketClassSkinPreference.class, PacketGrenadeThrow.class, PacketGunFireMode.class, PacketGunInput.class, PacketGunPreferredAmmo.class, PacketGunReload.class, PacketGunScopedState.class,
            PacketGunSecondaryMode.class, PacketGunToggle.class, PacketGunVariableZoom.class, PacketRequestPlaySound.class, PacketJetpackRequest.class, PacketProneRequest.class, PacketReloadPreferences.class,
            PacketRequestCommonConfig.class, PacketRequestDebug.class, PacketRequestDismount.class, PacketTroopOrder.class, PacketCompanionCall.class, PacketCentralGunOrder.class, PacketSelectPaintjob.class, PacketAmmoBench.class, PacketCraftingChoice.class, PacketArmorAttachment.class, PacketSetCommonConfigValue.class, PacketTeamsAction.class,
            PacketLoadoutAction.class, PacketCapturePointEditAction.class, PacketDeployLayoutSave.class, PacketDeploySpawnSelect.class, PacketEditorAction.class, PacketCommandCentreAction.class,
            PacketSpawnerEditAction.class, PacketBannerEditAction.class, PacketPresetAction.class, PacketDroneMunitionInput.class, PacketAbilityUse.class, PacketAbilityEdit.class, PacketRecruitmentOrder.class, PacketAbilityBookChoice.class, PacketSpeciesRequest.class);

        Comparator<Class<?>> byName = Comparator.comparing(Class::getName, String.CASE_INSENSITIVE_ORDER);
        CLIENT_PACKET_TYPES.sort(byName);
        SERVER_PACKET_TYPES.sort(byName);
        prepared = true;
    }

    @SafeVarargs
    private static void addClientPackets(Class<? extends IClientPacket>... types)
    {
        CLIENT_PACKET_TYPES.addAll(List.of(types));
    }

    @SafeVarargs
    private static void addServerPackets(Class<? extends IServerPacket>... types)
    {
        SERVER_PACKET_TYPES.addAll(List.of(types));
    }

    /** Creates an empty packet of the given type and reads its content from the buffer. */
    public static <T extends IPacket> T decode(Class<? extends T> type, PacketBuffer buffer)
    {
        try
        {
            T packet = type.getDeclaredConstructor().newInstance();
            packet.decodeInto(buffer);
            return packet;
        }
        catch (InstantiationException | IllegalAccessException | InvocationTargetException | NoSuchMethodException exception)
        {
            throw new IllegalStateException("Failed to decode " + type.getName(), exception);
        }
    }

    /** client -> server */
    public static void sendToServer(IServerPacket message)
    {
        NetworkPlatform.sendToServer(message);
    }

    /** server -> specific player */
    public static void sendTo(IClientPacket message, ServerPlayer player)
    {
        NetworkPlatform.sendToPlayer(player, message);
    }

    /** server -> everyone */
    public static void sendToAll(IClientPacket message)
    {
        NetworkPlatform.sendToAll(message);
    }

    /** server -> players currently tracking an entity (and the entity itself, if it is a player) */
    public static void sendToTracking(IClientPacket message, Entity entity)
    {
        NetworkPlatform.sendToTrackingEntityAndSelf(entity, message);
    }

    /** server -> all in a dimension */
    public static void sendToDimension(ResourceKey<Level> dimension, IClientPacket message)
    {
        NetworkPlatform.sendToDimension(dimension, message);
        if (message instanceof PacketCancelSound)
            OutsideViews.redirect(dimension, player -> sendTo(message, player));
    }

    /** server -> players near a point */
    public static void sendToAllAround(IClientPacket message, double x, double y, double z, double range, ResourceKey<Level> dimension)
    {
        NetworkPlatform.sendToNear(dimension, x, y, z, range, message);
    }

    /** server -> players near a point */
    public static void sendToAllAround(IClientPacket message, Vec3 position, double range, ResourceKey<Level> dimension)
    {
        sendToAllAround(message, position.x, position.y, position.z, range, dimension);
    }

    /** server -> all in a donut (min..max radius) */
    public static void sendToDonut(ResourceKey<Level> dimension, Vec3 center, double minRange, double maxRange, IClientPacket message)
    {
        MinecraftServer server = PlatformEnvironment.currentServer();
        ServerLevel level = server == null ? null : server.getLevel(dimension);
        if (level == null)
            return;

        double minSquared = minRange * minRange;
        double maxSquared = maxRange * maxRange;
        for (ServerPlayer player : level.players())
        {
            double distanceSquared = player.position().distanceToSqr(center);
            if (distanceSquared > minSquared && distanceSquared < maxSquared)
                sendTo(message, player);
        }
        OutsideViews.redirect(dimension, center, minRange, maxRange, player -> sendTo(message, player));
    }

    /** server -> all within range except one player */
    public static void sendToAllExcept(ResourceKey<Level> dimension, Vec3 center, double range, ServerPlayer except, IClientPacket message)
    {
        MinecraftServer server = PlatformEnvironment.currentServer();
        ServerLevel level = server == null ? null : server.getLevel(dimension);
        if (level == null)
            return;

        double rangeSquared = range * range;
        UUID excludedId = except.getUUID();
        for (ServerPlayer player : level.players())
        {
            if (!player.getUUID().equals(excludedId) && player.position().distanceToSqr(center) < rangeSquared)
                sendTo(message, player);
        }
        OutsideViews.redirect(dimension, center, 0D, range, player -> sendTo(message, player));
    }
}
