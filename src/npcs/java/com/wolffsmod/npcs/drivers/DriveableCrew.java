package com.wolffsmod.npcs.drivers;

import com.flansmodultimate.api.driveables.ISeat;
import com.flansmodultimate.api.entity.FlansEntityTypes;
import com.wolffsmod.npcs.combat.NpcVehicleCombat;
import com.wolffsmod.npcs.crew.NpcCrew;
import com.wolffsmod.npcs.sim.NpcModels;
import com.wolffsmod.npcs.teams.BotDriveables;
import com.wolffsmod.npcs.teams.SquadTransports;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.entity.EntityNPCInterface;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.Optional;

/**
 * NPCs that drive Flan's driveables crew them too. An NPC that follows a player gets into the driveable its owner rides,
 * a gun seat before a passenger seat and a troop hold seat last, and gets out again when its owner does; holding the recall
 * key, a player driving a troop transport also takes the NPCs following them aboard its hold. Any other takes a free gun seat of a
 * driveable an ally of it drives, and gets out once the driveable has gone without a driver for a while. A gunner mans
 * its seat's gun against its target and leaves its own weapons be; a passenger fights on with its own. Teams bots use the same gun controller, with battle rules for recruitment and transport
 * unloading. Crew of an aircraft about to be lost get out of it while there is height left to open a parachute, as its
 * pilot does. Server thread.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class DriveableCrew
{
    /** Ticks a crew member waits in a driveable nobody drives before it gets out. */
    static final int DRIVERLESS_TICKS = 100;
    /** Fewest blocks at which a gunner engages, whatever its firing range. */
    private static final double MIN_FIRE_RANGE = 48D;
    /** Cosine of the 3 degrees a seat gun may point off its target and still fire. */
    private static final double FIRE_CONE = Math.cos(Math.toRadians(3D));
    /** Every so many ticks the trigger is let go for a tick, so that a semi-automatic gun fires again. */
    private static final int TRIGGER_RELEASE = 30;

    /**
     * @return the seat the NPC crews: the free seat of the driveable its owner rides, a gun seat first and a troop hold seat
     *         last, or else, for an NPC without an owner, the nearest free gun seat of a driveable an ally drives
     */
    static Optional<Entity> findSeat(EntityNPCInterface npc, double range, long now)
    {
        return npc.level()
            .getEntities(npc, npc.getBoundingBox().inflate(range),
                entity -> entity instanceof ISeat seat && crewable(npc, seat, now) && BotDriveables.mayRecruit(npc, seat) && NpcDrivers.available(npc, entity))
            .stream().min(Comparator.<Entity>comparingInt(entity -> seatOrder((ISeat) entity)).thenComparingDouble(npc::distanceToSqr));
    }

    /** @return how readily a crew member takes a seat, lowest first: a gun seat, then a passenger seat, a troop hold seat last */
    static int seatOrder(ISeat seat)
    {
        if (seat.isTroopHold())
            return 2;
        return seat.getGunType().isPresent() ? 0 : 1;
    }

    /**
     * Whether an entity may board the troop hold of a driveable the player drives: an NPC that follows that player, on foot
     * and neither a vehicle NPC nor a vehicle NPC's crew.
     */
    static boolean boardsHold(LivingEntity entity, Player driver)
    {
        return entity instanceof EntityNPCInterface npc && npc.getOwner() == driver && npc.isAlive() && !npc.isKilled() && NpcModels.flan(npc) == null && NpcCrew.seat(npc) < 0;
    }

    /**
     * Whether the NPC may crew the seat: a free seat that is no driver's, of a driveable that is no wreck and not about to
     * be lost, that the NPC did not give up on and that no enemy of it rides; one of its owner's driveable, or a gun seat of
     * one an ally drives.
     */
    static boolean crewable(EntityNPCInterface npc, ISeat seat, long now)
    {
        Entity driveable = seat.getDriveable();
        if (seat.isDriverSeat() || seat.getRiddenByEntity() != null || driveable == null || !driveable.isAlive() || FlansEntityTypes.isWreck(driveable)
            || NpcDrivers.failing(driveable) || NpcDriver.of(npc).refuses(driveable.getUUID(), now) || !NpcDrivers.permitted(npc, driveable) || !BotDriveables.mayUse(npc, seat))
            return false;
        if (npc.getOwner() != null)
            return ownerRides(npc, driveable);
        Entity driver = NpcDrivers.driverOf(driveable);
        return driver != null && NpcDrivers.ally(npc, driver) && (seat.getGunType().isPresent() || BotDriveables.transport(npc, driveable));
    }

    /** @return the seat of another than the driver the NPC crews, as long as its switch is on or it got in by itself */
    static Optional<ISeat> crewSeat(EntityNPCInterface npc)
    {
        if (!(npc.getVehicle() instanceof ISeat seat) || seat.isDriverSeat() || seat.getDriveable() == null)
            return Optional.empty();
        return NpcDrivers.enabled(npc) || seat.getDriveable().getUUID().equals(NpcDriver.of(npc).getBoarded()) ? Optional.of(seat) : Optional.empty();
    }

    /** Whether the NPC mans a seat gun, and so leaves its own weapons be. */
    static boolean mansGun(EntityNPCInterface npc)
    {
        return crewSeat(npc).map(seat -> seat.getGunType().isPresent()).orElse(false);
    }

    /**
     * Crews for one tick: mans the seat's gun, and keeps track of whether the NPC still has a reason to be aboard.
     *
     * @return whether the NPC stays: the aircraft is not going down under it, its owner still rides along, and the driveable
     *         has not gone without a driver too long
     */
    static boolean tick(EntityNPCInterface npc, ISeat seat, Entity driveable, NpcDriver driver)
    {
        // A crippled aircraft is left before it goes in, whatever the crew member was aboard for.
        if (NpcDrivers.abandons(npc, seat, driveable) || !BotDriveables.mayUse(npc, seat) || BotDriveables.unload(npc, seat))
            return false;
        Entity operator = NpcDrivers.driverOf(driveable);
        if (operator != null && !NpcDrivers.ally(npc, operator))
            return false;
        if (SquadTransports.carries(npc, driveable))
            return true;
        boolean follower = npc.getOwner() != null;
        if (follower && !ownerRides(npc, driveable))
            return false;
        LivingEntity target = npc.getTarget() != null && npc.getTarget().isAlive() ? npc.getTarget() : null;
        driver.crew(seat.getGunType().isPresent() ? "gunner" : "passenger", target == null ? null : target.getBoundingBox().getCenter(), npc.level().getGameTime());
        int driverless = NpcDrivers.driverOf(driveable) == null && !follower ? driver.getDriverless() + 1 : 0;
        driver.setDriverless(driverless);
        if (driverless > DRIVERLESS_TICKS)
            return false;
        if (seat.getGunType().isPresent())
            man(npc, seat, target);
        return true;
    }

    /** Aims the seat's gun at the target and fires it once it points there, within firing range and with nothing solid in the way. */
    private static void man(EntityNPCInterface npc, ISeat seat, @Nullable LivingEntity target)
    {
        Optional<Vec3> origin = seat.getGunOrigin();
        if (origin.isPresent())
            target = NpcVehicleCombat.gunnerTarget(npc, seat, origin.get(), target, Math.max(MIN_FIRE_RANGE, npc.stats.ranged.getRange()));
        if (target == null || origin.isEmpty())
        {
            seat.setAutomatedTriggers(false, false);
            return;
        }
        Vec3 aim = target.getBoundingBox().getCenter();
        seat.aimAt(aim);
        Vec3 line = aim.subtract(origin.get());
        double range = Math.max(MIN_FIRE_RANGE, npc.stats.ranged.getRange());
        boolean aligned = seat.getGunDirection().map(direction -> direction.dot(line.normalize()) >= FIRE_CONE).orElse(false);
        boolean release = npc.level().getGameTime() % TRIGGER_RELEASE == 0;
        boolean fire = !release && aligned && line.lengthSqr() <= range * range
            && npc.level().clip(new ClipContext(origin.get(), aim, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, npc)).getType() == HitResult.Type.MISS;
        seat.setAutomatedTriggers(fire, false);
    }

    /** Whether the player the NPC follows rides the driveable. */
    private static boolean ownerRides(EntityNPCInterface npc, Entity driveable)
    {
        LivingEntity owner = npc.getOwner();
        return owner != null && owner.getVehicle() instanceof ISeat seat && seat.getDriveable() == driveable;
    }
}
