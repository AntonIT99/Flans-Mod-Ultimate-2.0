package com.flansmodultimate.common.driveables.radar;

import com.flansmodultimate.common.entity.Bullet;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.FriendlyFireRules;
import com.flansmodultimate.common.entity.Plane;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.common.teams.TeamsCombatants;
import com.flansmodultimate.common.teams.TeamsManager;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.driveable.PacketRadarContacts;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Looks for what a driveable's radar sees and shows it to the players aboard. Server only. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class RadarSweep
{
    /** Called every tick for a driveable with a radar. Costs nothing while no player looks at the screen. */
    public static void tick(Driveable driveable)
    {
        DriveableType type = driveable.getConfigType();
        if (type == null || !type.isRadar() || !(driveable.level() instanceof ServerLevel level) || driveable.tickCount % type.getRadarRefreshDelay() != 0)
            return;
        List<ServerPlayer> viewers = viewers(driveable, level);
        if (viewers.isEmpty())
            return;

        RadarStatus status = status(driveable, type, level);
        List<Entity> found = new ArrayList<>();
        if (status == RadarStatus.WORKING)
            found.addAll(driveables(driveable, type, level));
        if (status != RadarStatus.OFFLINE)
            found.addAll(missiles(driveable, level));
        found.sort(Comparator.comparingDouble(driveable::distanceToSqr));
        if (found.size() > RadarRules.MAX_CONTACTS)
            found = found.subList(0, RadarRules.MAX_CONTACTS);

        for (ServerPlayer viewer : viewers)
        {
            List<RadarContact> contacts = found.stream().map(entity -> contact(entity, viewer)).toList();
            PacketHandler.sendTo(new PacketRadarContacts(driveable.getId(), status, type.getRadarRefreshDelay(), type.getRadarRange(), contacts), viewer);
        }
    }

    /** Everyone in a seat, and whoever flies it from afar. */
    private static List<ServerPlayer> viewers(Driveable driveable, ServerLevel level)
    {
        List<ServerPlayer> viewers = new ArrayList<>();
        for (Seat seat : driveable.getSeats())
            if (seat != null && seat.getFirstPassenger() instanceof ServerPlayer player)
                viewers.add(player);
        UUID remotePilot = driveable instanceof Plane plane ? plane.getRemotePilotId() : null;
        if (remotePilot != null && level.getPlayerByUUID(remotePilot) instanceof ServerPlayer player && driveable.isRemotelyPilotedBy(player) && !viewers.contains(player))
            viewers.add(player);
        return viewers;
    }

    private static RadarStatus status(Driveable driveable, DriveableType type, ServerLevel level)
    {
        if (driveable.isWreck() || driveable.isEngineDisabled())
            return RadarStatus.OFFLINE;
        if (RadarRules.isTooLow(driveable.getY(), seaLevel(level), type.isPlaneRadar()))
            return RadarStatus.TOO_LOW;
        return isUnderOpenSky(driveable, level) ? RadarStatus.WORKING : RadarStatus.COVERED;
    }

    /** The sea of this world's own terrain. {@code Level#getSeaLevel} always answers 63, far above the ground of a flat world. */
    private static int seaLevel(ServerLevel level)
    {
        return level.getChunkSource().getGenerator().getSeaLevel();
    }

    private static List<Driveable> driveables(Driveable own, DriveableType type, ServerLevel level)
    {
        double range = type.getRadarRange();
        boolean active = own.isRadarEmitting();
        return level.getEntities(EntityTypeTest.forClass(Driveable.class), column(own, range, level), other -> other != own && !other.isWreck() && other.getConfigType() != null
            && RadarRules.isInRange(other.getX() - own.getX(), other.getZ() - own.getZ(), range)
            && RadarRules.isVisible(other.getConfigType().isRadarVisible(), active, other.isRadarEmitting()) && other.getCrewLeader() != null && isUnderOpenSky(other, level));
    }

    private static List<Bullet> missiles(Driveable own, ServerLevel level)
    {
        double range = RadarRules.MISSILE_RANGE;
        return level.getEntities(EntityTypeTest.forClass(Bullet.class), own.getBoundingBox().inflate(range), bullet -> bullet.isAlive() && bullet.getConfigType() != null
            && bullet.getConfigType().isMissileRadarVisible() && bullet.distanceToSqr(own) <= range * range && !bullet.isLaunchersMount(own));
    }

    /** From the bottom to the top of the world and beyond, as aircraft fly above the build limit. */
    private static AABB column(Driveable own, double range, ServerLevel level)
    {
        return new AABB(own.getX() - range, level.getMinBuildHeight() - range, own.getZ() - range, own.getX() + range, Math.max(level.getMaxBuildHeight(), own.getY()) + RadarRules.MAX_RANGE,
            own.getZ() + range);
    }

    private static boolean isUnderOpenSky(Driveable driveable, ServerLevel level)
    {
        int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(driveable.getX()), Mth.floor(driveable.getZ()));
        return RadarRules.isUnderOpenSky(driveable.getY(), surface);
    }

    private static RadarContact contact(Entity entity, ServerPlayer viewer)
    {
        if (!(entity instanceof Driveable driveable))
            return new RadarContact(RadarContact.Kind.MISSILE, false, entity.getX(), entity.getY(), entity.getZ());
        Entity leader = driveable.getCrewLeader();
        RadarContact.Kind kind = driveable instanceof Plane ? RadarContact.Kind.AIRCRAFT : RadarContact.Kind.GROUND;
        return new RadarContact(kind, leader != null && isFriendly(leader, viewer), entity.getX(), entity.getY(), entity.getZ());
    }

    /** By the sides of the running Teams round where both play it, else by their scoreboard teams and the rules of addons. */
    private static boolean isFriendly(Entity leader, ServerPlayer viewer)
    {
        TeamsManager manager = TeamsManager.getInstance();
        if (leader == viewer)
            return true;
        if (TeamsCombatants.getPlayingTeam(manager, leader) != null && TeamsCombatants.getPlayingTeam(manager, viewer) != null)
            return !TeamsCombatants.areEnemies(manager, leader, viewer);
        return leader.isAlliedTo(viewer) || leader instanceof LivingEntity living && FriendlyFireRules.spares(living, viewer);
    }
}
