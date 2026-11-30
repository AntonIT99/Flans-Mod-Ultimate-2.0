package com.flansmodultimate.common.entity;

import com.flansmodultimate.FlansModEntities;
import com.flansmodultimate.common.driveables.SeatInfo;
import com.flansmodultimate.common.driveables.weapons.DriveableAmmoLoader;
import com.flansmodultimate.common.types.DriveableType;
import lombok.EqualsAndHashCode;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.animal.AbstractGolem;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/**
 * The hidden crew of a Labjac {@code evilGolem} machine. The fork's evil ships aim and fire with nobody aboard; here an
 * unseen crew member sits in the driver seat and every gun seat, so the machine's weapons have a gunner to answer for
 * their rounds and creatures that fight riders can fight the machine. The machine picks one target for all of them: the
 * nearest player, driveable or creature within {@code evilRange} that it can see and that is not itself evil or spared by a
 * rule. Its weapons never run dry, and its rounds spare other evil machines. Server side; a crew member is never saved, as
 * the machine crews itself again when it loads.
 */
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class EvilCrew extends Mob implements Enemy
{
    /** Ticks between two checks that every weapon seat is crewed and loaded. */
    private static final int CREW_INTERVAL = 40;
    /** Ticks between two searches for a target. */
    private static final int TARGET_INTERVAL = 10;
    /** Ticks a crew member waits off its machine before it goes. */
    private static final int ADRIFT_TICKS = 20;
    /** The fork aims this many blocks higher per 230 blocks of range, on top of the type's own {@code evilGravity}. */
    private static final double DROP_ALLOWANCE = 8D;
    private static final double DROP_RANGE = 230D;

    private static final List<Predicate<Entity>> SPARED_RULES = new CopyOnWriteArrayList<>();

    private int adriftTicks;

    public EvilCrew(EntityType<? extends EvilCrew> type, Level level)
    {
        super(type, level);
        setNoAi(true);
        setSilent(true);
    }

    public static AttributeSupplier.Builder createAttributes()
    {
        return Mob.createMobAttributes();
    }

    /** Spares the entities a rule accepts from every evil machine's aim. */
    public static void addSparedRule(Predicate<Entity> rule)
    {
        SPARED_RULES.add(rule);
    }

    /** Whether the entity is an evil machine, one of its seats, or one of their crew. */
    public static boolean isEvil(@Nullable Entity entity)
    {
        if (entity instanceof EvilCrew)
            return true;
        if (entity instanceof Seat seat)
            return isEvil(seat.getDriveable());
        return entity instanceof Driveable driveable && driveable.getConfigType() != null && driveable.getConfigType().isEvilGolem();
    }

    /** Whether the damage comes from an evil machine: its crew's rounds or blasts. */
    public static boolean isEvilSource(@Nullable Entity attacker)
    {
        return attacker != null && (isEvil(attacker) || isEvil(attacker.getVehicle()));
    }

    @Override
    public void tick()
    {
        super.tick();
        if (level().isClientSide)
            return;
        if (getVehicle() instanceof Seat seat && isEvil(seat.getDriveable()))
            adriftTicks = 0;
        else if (++adriftTicks > ADRIFT_TICKS)
            discard();
    }

    @Override
    public boolean shouldBeSaved()
    {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer)
    {
        return false;
    }

    @Override
    public boolean isPushable()
    {
        return false;
    }

    /** Rounds pass the crew by and strike the machine around it. */
    @Override
    public boolean isPickable()
    {
        return false;
    }

    // ---- The machine's side ----

    /** The machine's target, kept between searches. Server side and transient, one per machine. */
    public static final class Command
    {
        @Nullable
        private Entity target;

        /** Crews, loads and aims the evil machine, and fires at its target. Server side, every tick. */
        public void tick(Driveable machine)
        {
            DriveableType type = machine.getConfigType();
            if (type == null || machine.isWreck() || machine.getDriveableData() == null)
                return;
            if (machine.tickCount % CREW_INTERVAL == 0)
            {
                crew(machine, type);
                DriveableAmmoLoader.load(type, machine.getDriveableData(), null);
            }
            if (machine.tickCount % TARGET_INTERVAL == 0 || target != null && !isValidTarget(machine, type, target))
                target = findTarget(machine, type);
            for (int index = 0; index < type.getSeats().size(); index++)
            {
                Seat seat = machine.getSeat(index);
                if (seat != null && seat.getFirstPassenger() instanceof EvilCrew)
                    command(machine, type, seat);
            }
        }

        /** An invisible crew member takes the driver seat and every gun seat left empty. */
        private static void crew(Driveable machine, DriveableType type)
        {
            for (int index = 0; index < type.getSeats().size(); index++)
            {
                SeatInfo info = type.getSeat(index);
                Seat seat = machine.getSeat(index);
                if (info == null || seat == null || !seat.isAlive() || !seat.getPassengers().isEmpty() || info.isTroopHold() || !info.isDriver() && info.getGunType() == null)
                    continue;
                EvilCrew member = new EvilCrew(FlansModEntities.evilCrewEntity.get(), machine.level());
                member.moveTo(seat.getX(), seat.getY(), seat.getZ(), 0F, 0F);
                if (machine.level().addFreshEntity(member) && !member.startRiding(seat, true))
                    member.discard();
            }
        }

        private void command(Driveable machine, DriveableType type, Seat seat)
        {
            if (target == null)
            {
                seat.setAutomatedTriggers(false, false);
                return;
            }
            Vec3 point = aimPoint(machine, type, target);
            boolean aimed = seat.aimAt(point);
            seat.setAutomatedTriggers(aimed, aimed && seat.isDriverSeat());
        }

        /** The middle of the target, raised for the drop of rounds over long range, as the fork's evil ships allowed for it. */
        private static Vec3 aimPoint(Driveable machine, DriveableType type, Entity target)
        {
            Vec3 centre = target.getBoundingBox().getCenter();
            double distance = centre.distanceTo(machine.position());
            return centre.add(0D, Math.max(0D, (DROP_ALLOWANCE + type.getEvilGravity()) * distance / DROP_RANGE - 2D), 0D);
        }

        @Nullable
        private static Entity findTarget(Driveable machine, DriveableType type)
        {
            AABB reach = machine.getBoundingBox().inflate(type.getEvilRange());
            Entity nearest = null;
            double nearestDistance = Double.MAX_VALUE;
            for (Entity candidate : machine.level().getEntities(machine, reach, entity -> isValidTarget(machine, type, entity)))
            {
                double distance = candidate.distanceToSqr(machine);
                if (distance < nearestDistance)
                {
                    nearest = candidate;
                    nearestDistance = distance;
                }
            }
            return nearest;
        }

        /**
         * Players, driveables and creatures that fight, within range and in sight, that are not evil themselves and that no
         * rule spares. Riders of a driveable are fought through it, and animals and villagers are left alone.
         */
        private static boolean isValidTarget(Driveable machine, DriveableType type, Entity entity)
        {
            if (!entity.isAlive() || isEvil(entity) || entity.distanceToSqr(machine) > (double) type.getEvilRange() * type.getEvilRange())
                return false;
            if (entity instanceof Driveable driveable)
            {
                if (driveable.isWreck())
                    return false;
            }
            else if (entity instanceof Player player)
            {
                if (player.isCreative() || player.isSpectator() || player.getVehicle() instanceof Seat)
                    return false;
            }
            else if (!(entity instanceof Mob mob) || mob.getVehicle() instanceof Seat || mob instanceof Animal || mob instanceof WaterAnimal || mob instanceof AbstractVillager
                || mob instanceof AbstractGolem && !(mob instanceof Enemy))
                return false;
            if (SPARED_RULES.stream().anyMatch(rule -> rule.test(entity)))
                return false;
            return inSight(machine, entity);
        }

        private static boolean inSight(Driveable machine, Entity target)
        {
            Vec3 from = machine.getBoundingBox().getCenter().add(0D, machine.getBbHeight() * 0.5D, 0D);
            Vec3 to = target.getBoundingBox().getCenter();
            return machine.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, machine)).getType() == HitResult.Type.MISS;
        }
    }

    @Override
    public boolean isInvulnerableTo(@NotNull DamageSource source)
    {
        // The machine takes the hits; only what bypasses invulnerability, such as /kill, reaches its crew.
        return !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
    }
}
