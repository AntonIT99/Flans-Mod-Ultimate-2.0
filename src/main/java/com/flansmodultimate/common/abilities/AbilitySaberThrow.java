package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.entity.ThrownSaber;
import com.flansmodultimate.common.guns.MeleeBlocking;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.abilities.PacketAbilityCast;
import com.flansmodultimate.network.client.effects.PacketPlaySound;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The switched-on blade in the main hand flies out, strikes whoever it meets and comes back; at high levels it circles the caster
 * before that. The weapon itself never leaves the hand: until the blade is back it is only hidden and does nothing there, so it can
 * be neither lost nor doubled.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilitySaberThrow
{
    private static final float ALL_AROUND = 180F;
    /** Blocks per tick */
    private static final double SPEED = 1.15D;
    private static final double SPEED_PER_LEVEL = 0.12D;
    /** Longest the blade flies out, and longest it takes to come back before it is there anyway. */
    private static final int OUT_TICKS = 60;
    private static final int BACK_TICKS = 100;
    /** Blocks around its way in which the blade strikes. */
    private static final double REACH = 0.8D;
    /** Ticks before a circling blade strikes the same target again. */
    private static final int REST_TICKS = 9;
    /** Blocks the circle widens by in a tick. */
    private static final double WIDENING = 0.45D;
    private static final double SMALLEST_CIRCLE = 1.2D;
    private static final double WALL_MARGIN = 0.4D;
    /** Share of its speed a blade on its way back gains in a tick, so that it catches up with whoever runs from it. */
    private static final double HASTE = 0.03D;

    private static final List<Flight> flights = new ArrayList<>();
    private static final Map<LivingEntity, ThrownSaber> SERVER = new WeakHashMap<>();
    private static final Map<LivingEntity, ThrownSaber> CLIENT = new WeakHashMap<>();

    private enum Leg
    {
        OUT, CIRCLE, BACK
    }

    private static final class Flight
    {
        private final LivingEntity caster;
        private final Level world;
        private final AbilityType type;
        private final int level;
        private final ThrownSaber blade;
        private final Vec3 origin;
        private final Vec3 look;
        private final double speed;
        /** Whom the blade struck, and when it did so last */
        private final Map<Entity, Integer> struck = new HashMap<>();
        private Leg leg;
        private double around;
        private int age;
        private int legAge;

        private Flight(LivingEntity caster, AbilityType type, int level, ThrownSaber blade, Vec3 look)
        {
            this.caster = caster;
            world = caster.level();
            this.type = type;
            this.level = level;
            this.blade = blade;
            this.look = look;
            origin = blade.position();
            speed = SPEED + SPEED_PER_LEVEL * level;
            leg = type.getAngle(level) >= ALL_AROUND ? Leg.CIRCLE : Leg.OUT;
            around = Math.atan2(look.z, look.x);
        }

        /** @return whether the blade is back or gone */
        private boolean tick()
        {
            if (!caster.isAlive() || caster.isRemoved() || caster.level() != world || blade.isRemoved() || !isSameWeapon(caster, blade) || leg == Leg.BACK && legAge > BACK_TICKS)
            {
                blade.discard();
                return true;
            }
            age++;
            legAge++;
            Vec3 from = blade.position();
            Vec3 to = switch (leg)
            {
                case OUT -> flyOut(from);
                case CIRCLE -> circle();
                case BACK -> flyBack(from);
            };
            if (to == null)
            {
                AbilitySupport.play(caster, type, type.getEndSound(level));
                blade.discard();
                return true;
            }
            blade.setPos(to);
            strike(from, to);
            return false;
        }

        private void turnHome()
        {
            leg = Leg.BACK;
            legAge = 0;
            // On its way back it may strike everybody once more.
            struck.clear();
        }

        /** Along the line of sight, bending towards those near it one after the other. */
        private Vec3 flyOut(Vec3 from)
        {
            Entity next = struck.size() >= type.getTargets(level) ? null : seek(from);
            Vec3 goal = next == null ? origin.add(look.scale(type.getRange(level))) : next.getBoundingBox().getCenter();
            Vec3 way = goal.subtract(from);
            if (struck.size() >= type.getTargets(level) || legAge >= OUT_TICKS || next == null && way.length() <= speed)
            {
                turnHome();
                return towards(from, goal, speed);
            }
            Vec3 to = towards(from, goal, speed);
            BlockHitResult hit = world.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, blade));
            if (hit.getType() == HitResult.Type.MISS)
                return to;
            Vec3 normal = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
            spark(hit.getLocation(), normal);
            turnHome();
            return hit.getLocation().add(normal.scale(WALL_MARGIN));
        }

        @Nullable
        private Entity seek(Vec3 from)
        {
            float range = type.getRange(level);
            return world.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(origin, range * 2D, range * 2D, range * 2D),
                target -> !struck.containsKey(target) && AbilityTargets.nearestPoint(target.getBoundingBox(), origin).distanceTo(origin) <= range
                    && AbilityTargets.canHarm(target, caster) && AbilityTargets.reaches(target, origin, look, type.getAngle(level)) && AbilityTargets.isInSight(caster, from, target))
                .stream().min(Comparator.comparingDouble(target -> target.distanceToSqr(from))).orElse(null);
        }

        /** Around the caster in a circle that widens until it is as large as the ability reaches. */
        private Vec3 circle()
        {
            if (legAge >= type.getDurationTicks(level))
                turnHome();
            double wide = circleAt(legAge, type.getRange(level));
            around += speed * 1.25D / wide;
            Vec3 centre = caster.position().add(0D, caster.getBbHeight() * 0.55D, 0D);
            Vec3 out = new Vec3(Math.cos(around), Math.sin(age * 0.17D) * 0.08D, Math.sin(around));
            BlockHitResult hit = world.clip(new ClipContext(centre, centre.add(out.scale(wide)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, blade));
            if (hit.getType() == HitResult.Type.MISS)
                return centre.add(out.scale(wide));
            // Along walls it runs closer to the caster and grazes them.
            if (age % 4 == 0)
                spark(hit.getLocation(), Vec3.atLowerCornerOf(hit.getDirection().getNormal()));
            return centre.add(out.scale(Math.max(SMALLEST_CIRCLE * 0.5D, hit.getLocation().distanceTo(centre) - WALL_MARGIN)));
        }

        /** @return the next place on the way to the hand, or null once it is there */
        @Nullable
        private Vec3 flyBack(Vec3 from)
        {
            Vec3 hand = hand(caster);
            Vec3 to = towards(from, hand, speed * (1D + legAge * HASTE));
            return to.equals(hand) ? null : to;
        }

        private void strike(Vec3 from, Vec3 to)
        {
            AABB swept = new AABB(from, to).inflate(REACH);
            for (LivingEntity target : world.getEntitiesOfClass(LivingEntity.class, swept.inflate(1D), target -> AbilityTargets.canHarm(target, caster)))
                strike(target, from, to);
        }

        /** Hits one target if the way of the blade from here to there meets it. */
        private void strike(LivingEntity target, Vec3 from, Vec3 to)
        {
            AABB box = target.getBoundingBox().inflate(REACH);
            if (!box.contains(from) && !box.contains(to) && box.clip(from, to).isEmpty())
                return;
            Integer last = struck.get(target);
            if (last != null && (leg != Leg.CIRCLE || age - last < REST_TICKS))
                return;
            if (leg != Leg.CIRCLE && struck.size() >= type.getTargets(level) || !AbilityTargets.isInSight(caster, to, target))
                return;
            struck.put(target, age);
            Vec3 way = to.subtract(from);
            Vec3 at = target.getBoundingBox().getCenter();
            if (MeleeBlocking.meetsDeflectingBlock(target, way) || BarrierShells.isShielded(target, from))
            {
                // Another blade or a shell sends it home.
                spark(at.subtract(way.normalize().scale(0.6D)), way.reverse());
                if (leg == Leg.OUT)
                    turnHome();
                playHit(at);
                return;
            }
            Vec3 push = way.lengthSqr() < 1.0E-6D ? Vec3.ZERO : way.normalize().scale(type.getStrength(level) * AbilityTargets.give(target));
            AbilityDamage.strike(target, caster, type, type.getDamage(level), push);
            spark(at, way);
            playHit(at);
        }

        private void spark(Vec3 at, Vec3 direction)
        {
            PacketHandler.sendToTracking(PacketAbilityCast.turned(caster, type, level, at, direction), blade);
        }

        private void playHit(Vec3 at)
        {
            String sound = type.getStrikeSound(caster.getRandom().nextInt(Integer.MAX_VALUE));
            if (StringUtils.isNotBlank(sound))
                PacketPlaySound.sendSoundPacket(at, type.getSoundRange(), world.dimension(), sound, false, null);
        }
    }

    /** @return the next place on the straight way to the goal, or the goal itself once it is within a step */
    static Vec3 towards(Vec3 from, Vec3 goal, double step)
    {
        Vec3 way = goal.subtract(from);
        return way.length() <= step ? goal : from.add(way.normalize().scale(step));
    }

    /** @return the blocks from the caster at which the blade circles after these ticks */
    static double circleAt(int ticks, double range)
    {
        return Math.min(range, SMALLEST_CIRCLE + ticks * WIDENING);
    }

    /** Where the blade leaves the hand and comes back to. */
    private static Vec3 hand(LivingEntity caster)
    {
        return caster.position().add(0D, caster.getBbHeight() * 0.7D, 0D);
    }

    /** Whether the entity has a switched-on blade in its main hand that it could throw. Either side. */
    public static boolean hasBlade(LivingEntity caster)
    {
        ItemStack weapon = caster.getMainHandItem();
        return weapon.getItem() instanceof GunItem gun && gun.getConfigType().isToggleable() && gun.getConfigType().isToggledOn(weapon) && gun.getConfigType().getMeleeDamage(weapon, false) > 0F;
    }

    private static boolean isSameWeapon(LivingEntity caster, ThrownSaber blade)
    {
        return hasBlade(caster) && caster.getMainHandItem().getItem() == blade.getWeapon().getItem();
    }

    /** Whether the blade in the entity's main hand is in the air at the moment. Either side. */
    public static boolean isAway(LivingEntity caster)
    {
        Map<LivingEntity, ThrownSaber> blades = caster.level().isClientSide ? CLIENT : SERVER;
        ThrownSaber blade = blades.isEmpty() ? null : blades.get(caster);
        return blade != null && !blade.isRemoved() && isSameWeapon(caster, blade);
    }

    /** Client side: a blade in the air belongs to this entity. */
    public static void follow(LivingEntity caster, ThrownSaber blade)
    {
        CLIENT.put(caster, blade);
    }

    /** Server side: throws the blade and shows it to everyone who sees the caster. */
    static void cast(LivingEntity caster, AbilityType type, int level)
    {
        MeleeBlocking.lower(caster);
        Vec3 look = AbilityTargets.look(caster);
        Vec3 from = hand(caster).add(look.scale(Mth.clamp(caster.getBbWidth(), 0.4D, 1D)));
        ThrownSaber blade = new ThrownSaber(caster.level(), caster.getMainHandItem().copyWithCount(1), caster);
        blade.setPos(from);
        caster.level().addFreshEntity(blade);
        SERVER.put(caster, blade);
        flights.add(new Flight(caster, type, level, blade, look));
        PacketHandler.sendToTracking(PacketAbilityCast.cast(caster, type, level, from, look, List.of(blade)), caster);
    }

    static void tick()
    {
        flights.removeIf(Flight::tick);
        if (flights.isEmpty() && !SERVER.isEmpty())
            SERVER.clear();
    }

    /** Forgets every blade on one side. */
    public static void clear(boolean client)
    {
        if (client)
        {
            CLIENT.clear();
            return;
        }
        flights.clear();
        SERVER.clear();
    }
}
