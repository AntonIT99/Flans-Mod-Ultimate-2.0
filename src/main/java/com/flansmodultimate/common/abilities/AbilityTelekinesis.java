package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.Grenade;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.common.types.AbilityType;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Lifts what the caster looks at and carries it wherever they look: creatures, things that lie or fly about, and from a level on
 * vehicles up to a weight. The end of it hurls them away, from a level on. A wound breaks it. Server side but for the place.
 */
public final class AbilityTelekinesis implements AbilityStream
{
    /** Blocks above the line of sight at which something is carried, so that it leaves the ground at once. */
    private static final double LIFT = 0.45D;
    private static final double VEHICLE_LIFT = 1.6D;
    private static final double RISE_TICKS = 12D;
    private static final double CLOSEST = 3D;
    private static final double CLOSEST_VEHICLE = 5D;
    /** Blocks between two who are carried side by side. */
    private static final double SPACING = 1.7D;
    private static final int AIM_TICKS = 3;
    private static final double LEAST_GIVE = 0.05D;
    /** Speed with which something that is no creature follows. */
    private static final double PULL = 0.35D;
    private static final double MAX_SPEED = 1.2D;
    /** Blocks out of place, beyond the range, at which something is lost. */
    private static final double LOSE_DISTANCE = 6D;
    /** Share of the strength the heaviest vehicle is hurled with. */
    private static final double HEAVY_SHARE = 0.5D;
    private static final float VEHICLE_BLOW = 1.5F;

    private final LivingEntity caster;
    private final AbilityType type;
    private final int level;
    private final AbilityFocus focus;
    private final List<Load> loads = new ArrayList<>();
    private List<AbilityLink> links = List.of();
    private boolean seized;

    /** Something that is carried, at the distance it had at first. */
    private record Load(Entity entity, double distance, int since)
    {}

    AbilityTelekinesis(LivingEntity caster, AbilityType type, int level)
    {
        this.caster = caster;
        this.type = type;
        this.level = level;
        focus = new AbilityFocus(caster);
    }

    /**
     * Where the feet of something carried belong. The client of a player who is carried goes by it too.
     *
     * @param distance
     *            blocks from the eyes of the caster to the middle of what is carried
     * @param index
     *            its place among all that are carried
     * @param age
     *            ticks since it was seized
     */
    public static Vec3 place(LivingEntity caster, Entity entity, double distance, int index, int count, double age)
    {
        Vec3 look = AbilityTargets.look(caster);
        double yaw = Math.toRadians(caster.getYHeadRot());
        double aside = aside(index, count) * Math.max(SPACING, entity.getBbWidth() + 0.6D);
        double lift = entity instanceof Driveable ? VEHICLE_LIFT : LIFT;
        return caster.getEyePosition().add(look.scale(distance)).add(-Math.cos(yaw) * aside, lift * AbilityVictims.ease(age / RISE_TICKS) - entity.getBbHeight() * 0.5D, -Math.sin(yaw) * aside);
    }

    /** @return the step to the side of one of several, spread evenly around the middle */
    static double aside(int index, int count)
    {
        return index - (count - 1) * 0.5D;
    }

    public static double distance(LivingEntity caster, Entity entity, double range)
    {
        double closest = entity instanceof Driveable ? CLOSEST_VEHICLE + entity.getBbWidth() * 0.5D : CLOSEST;
        return Math.max(closest, Math.min(range, caster.getEyePosition().distanceTo(entity.getBoundingBox().getCenter())));
    }

    @Override
    public void tick(int age)
    {
        if (focus.isLost())
            return;
        if (!seized && (age - 1) % AIM_TICKS == 0)
            seize(age);
        loads.removeIf(load ->
        {
            boolean lost = !holdsOn(load);
            if (lost)
                letGo(load);
            return lost;
        });
        List<AbilityLink> shown = new ArrayList<>();
        for (int i = 0; i < loads.size(); i++)
        {
            Load load = loads.get(i);
            move(load.entity(), place(caster, load.entity(), load.distance(), i, loads.size(), (double) age - load.since()));
            shown.add(new AbilityLink(caster.getId(), load.entity().getId(), false));
        }
        links = shown;
    }

    private static void move(Entity entity, Vec3 place)
    {
        if (entity instanceof LivingEntity living)
            AbilityVictims.carry(living, place);
        else if (entity instanceof Driveable vehicle)
            vehicle.getCarry().to(place);
        else
        {
            Vec3 velocity = place.subtract(entity.position()).scale(PULL);
            if (velocity.length() > MAX_SPEED)
                velocity = velocity.normalize().scale(MAX_SPEED);
            entity.setDeltaMovement(velocity);
            entity.resetFallDistance();
            entity.hasImpulse = true;
            entity.hurtMarked = true;
        }
    }

    /** Takes what is closest to the line of sight; if that is a creature, others beside it too. */
    private void seize(int age)
    {
        Vec3 origin = caster.getEyePosition();
        Vec3 look = AbilityTargets.look(caster);
        float range = type.getRange(level);
        float angle = type.getAngle(level);
        Entity own = caster.getRootVehicle();
        List<Entity> found = new ArrayList<>(caster.level().getEntities(caster, AABB.ofSize(origin, range * 2D, range * 2D, range * 2D),
            entity -> entity != own && AbilityTargets.nearestPoint(entity.getBoundingBox(), origin).distanceTo(origin) <= range && canSeize(entity) && AbilityTargets.reaches(entity, origin, look, angle)
                && AbilityTargets.isInSight(caster, origin, entity)));
        if (found.isEmpty())
            return;
        found.sort(Comparator.comparingDouble(entity -> entity.distanceTo(caster) * 0.3D + AbilityTargets.offLine(entity, origin, look)));
        if (found.get(0) instanceof LivingEntity)
            found.removeIf(entity -> !(entity instanceof LivingEntity));
        else
            found.subList(1, found.size()).clear();
        for (Entity entity : found.subList(0, Math.min(type.getTargets(level), found.size())))
        {
            loads.add(new Load(entity, distance(caster, entity, range), age));
            if (entity instanceof LivingEntity living)
                AbilityTargets.provoke(living, caster);
        }
        seized = true;
    }

    private boolean canSeize(Entity entity)
    {
        if (entity instanceof Driveable vehicle)
            return canLift(vehicle);
        if (entity instanceof Grenade grenade)
            return grenade.canBeTurned();
        if (!AbilityPush.isMovable(entity) || entity.getVehicle() instanceof Seat)
            return false;
        if (entity instanceof LivingEntity living)
            return AbilityTargets.canHarm(living, caster) && AbilityVictims.canHold(living) && !AbilityVictims.isHeld(living) && AbilityTargets.give(living) >= LEAST_GIVE
                && !BarrierShells.isShielded(living, caster.getEyePosition());
        return entity.getPassengers().isEmpty();
    }

    private boolean canLift(Driveable vehicle)
    {
        if (!vehicle.isAlive() || vehicle.isWreck() || vehicle.getCarry().isActive() || vehicle.getConfigType() == null || vehicle.getConfigType().isEpicShip()
            || vehicle.getImpulseMassKg() > type.getVehicleMassKg(level))
            return false;
        LivingEntity crew = vehicle.getCrewLeader();
        return crew == null || !AbilityTargets.isSpared(crew, caster);
    }

    private boolean holdsOn(Load load)
    {
        Entity entity = load.entity();
        if (!entity.isAlive() || entity.isRemoved() || entity.level() != caster.level() || entity instanceof Driveable vehicle && vehicle.isWreck())
            return false;
        if (entity instanceof LivingEntity living && (!AbilityTargets.canHarm(living, caster) || AbilityVictims.isFreed(living)))
            return false;
        return entity.getBoundingBox().getCenter().distanceTo(caster.getEyePosition()) <= load.distance() + LOSE_DISTANCE;
    }

    private static void letGo(Load load)
    {
        if (load.entity() instanceof LivingEntity living)
            AbilityVictims.release(living);
        else if (load.entity() instanceof Driveable vehicle)
            vehicle.getCarry().stop();
    }

    @Override
    public boolean isInterrupted()
    {
        return focus.isBroken() || seized && loads.isEmpty();
    }

    @Override
    public List<AbilityLink> getLinks()
    {
        return links;
    }

    @Override
    public void end()
    {
        boolean hurls = type.throwsAtEnd(level) && !focus.isBroken() && !loads.isEmpty() && AbilitySupport.canUse(caster) && !AbilityVictims.isHeld(caster);
        if (hurls)
            AbilitySupport.play(caster, type, type.getThrowSound(level));
        for (Load load : loads)
        {
            letGo(load);
            if (hurls && load.entity().isAlive())
                hurl(load.entity());
        }
        loads.clear();
    }

    private void hurl(Entity entity)
    {
        Vec3 look = AbilityTargets.look(caster);
        double strength = type.getStrength(level);
        if (entity instanceof Driveable vehicle)
        {
            Vec3 velocity = look.scale(strength * vehicleShare(vehicle.getImpulseMassKg(), type.getVehicleMassKg(level))).add(0D, 0.15D, 0D);
            vehicle.getCarry().hurl(velocity, speed -> strike(vehicle, speed));
            return;
        }
        double give = entity instanceof LivingEntity living ? AbilityTargets.give(living) : 1D;
        Vec3 velocity = look.scale(strength * give).add(0D, 0.2D, 0D);
        entity.setDeltaMovement(velocity);
        entity.hasImpulse = true;
        entity.hurtMarked = true;
        if (entity instanceof LivingEntity living)
        {
            AbilityPoints.earn(caster, living, type, AbilityPoints.THROW_POINTS);
            AbilityImpacts.watch(living, caster, type, level, velocity);
        }
    }

    /** @return the share of the strength with which a vehicle of this weight is hurled */
    static double vehicleShare(double mass, double most)
    {
        return most <= 0D ? HEAVY_SHARE : 1D - (1D - HEAVY_SHARE) * Mth.clamp(mass / most, 0D, 1D);
    }

    /** A hurled vehicle struck something, which hurts it and whoever stands there. */
    private void strike(Driveable vehicle, Vec3 velocity)
    {
        AbilityImpacts.strike(vehicle, caster, type, level, velocity);
        float damage = AbilityImpacts.impactDamage(velocity.length(), type.getImpactDamage(level)) * VEHICLE_BLOW;
        if (damage <= 0F)
            return;
        for (LivingEntity target : vehicle.level().getEntitiesOfClass(LivingEntity.class, vehicle.getBoundingBox().inflate(2D), target -> AbilityTargets.canHarm(target, caster) && !(target.getVehicle() instanceof Seat)))
        {
            Vec3 away = target.position().subtract(vehicle.position()).multiply(1D, 0D, 1D);
            Vec3 push = away.lengthSqr() < 1.0E-4D ? Vec3.ZERO : away.normalize().scale(0.7D * AbilityTargets.give(target)).add(0D, 0.3D, 0D);
            AbilityDamage.strike(target, caster, type, damage, push);
        }
    }
}
