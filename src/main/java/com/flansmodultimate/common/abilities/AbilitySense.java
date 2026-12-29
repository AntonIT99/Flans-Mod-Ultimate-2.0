package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.entity.Bullet;
import com.flansmodultimate.common.entity.Grenade;
import com.flansmodultimate.common.entity.ProjectedImage;
import com.flansmodultimate.common.species.Species;
import com.flansmodultimate.common.teams.TeamsCombatants;
import com.flansmodultimate.common.teams.TeamsManager;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.abilities.PacketAbilityCast;
import com.flansmodultimate.network.client.abilities.PacketAbilitySense;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Feels every living thing around the caster, through walls too. The server decides what somebody may know and sends them only that:
 * of enemy players in a round, for example, just where they were at single moments. Server side.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilitySense
{
    /** Ticks between two times the figures are told. */
    public static final int SCAN_TICKS = 5;
    private static final int MAX_SIGNS = 64;
    /** Blocks around the eyes within which projectiles count as coming for somebody, the way of how many ticks counts, and how far off they are looked for. */
    private static final double THREAT_RADIUS = 2.5D;
    private static final double THREAT_TICKS = 30D;
    private static final double THREAT_SEARCH = 32D;
    /** Degrees by which whoever aims at somebody misses them at most, and blocks from the eyes at which the warning stands. */
    private static final float AIM_ANGLE = 4F;
    private static final double SIGN_DISTANCE = 8D;
    /** Sight in the dark flickers for the last ten seconds, so it is given for longer and taken away in the end. */
    private static final int SPARE_NIGHT_TICKS = 220;

    private static final Map<LivingEntity, Sense> senses = new HashMap<>();

    /** What is told about somebody or something. */
    public enum Kind
    {
        ENEMY,
        ALLY,
        NEUTRAL,
        /** The image of somebody, which is hollow. */
        IMAGE,
        /** Where an enemy of the round was at this moment. */
        PULSE,
        /** A projectile that comes for the one who senses it. */
        THREAT,
        /** Somebody aims from this direction. */
        AIM
    }

    /** One thing that is sensed. The entity is 0 where only the place may be known. */
    public record Sign(Kind kind, int entity, Vec3 place)
    {}

    private static final class Sense
    {
        private final AbilityType type;
        private final int level;
        private final Level world;
        private boolean gaveSight;
        private int age;

        private Sense(LivingEntity viewer, AbilityType type, int level)
        {
            this.type = type;
            this.level = level;
            world = viewer.level();
        }

        private boolean isOver(LivingEntity viewer)
        {
            return age > type.getDurationTicks(level) || !viewer.isAlive() || viewer.isRemoved() || viewer.level() != world;
        }
    }

    static void cast(LivingEntity caster, AbilityType type, int level)
    {
        List<Entity> sharing = new ArrayList<>();
        begin(caster, type, level);
        float reach = type.getAllyRange(level);
        if (reach > 0F)
            for (LivingEntity ally : caster.level().getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(reach), ally -> ally.distanceTo(caster) <= reach && AbilityTargets.isAlly(ally, caster)))
            {
                begin(ally, type, level);
                sharing.add(ally);
            }
        AbilityPoints.earnInFight(caster, type);
        PacketHandler.sendToTracking(PacketAbilityCast.cast(caster, type, level, caster.position(), AbilityTargets.look(caster), sharing), caster);
    }

    private static void begin(LivingEntity viewer, AbilityType type, int level)
    {
        end(viewer);
        Sense sense = new Sense(viewer, type, level);
        senses.put(viewer, sense);
        viewer.removeEffect(MobEffects.DARKNESS);
        viewer.removeEffect(MobEffects.BLINDNESS);
        viewer.removeEffect(MobEffects.CONFUSION);
        if (viewer instanceof Player && type.givesNightSight(level) && !viewer.hasEffect(MobEffects.NIGHT_VISION))
            sense.gaveSight = viewer.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, type.getDurationTicks(level) + SPARE_NIGHT_TICKS, 0, false, false, false));
    }

    private static void end(LivingEntity viewer)
    {
        Sense sense = senses.remove(viewer);
        if (sense == null)
            return;
        MobEffectInstance night = viewer.getEffect(MobEffects.NIGHT_VISION);
        // A potion taken meanwhile lasts longer than what was given, or shows itself, and stays.
        if (sense.gaveSight && night != null && night.getDuration() <= sense.type.getDurationTicks(sense.level) + SPARE_NIGHT_TICKS - sense.age + 2 && !night.isVisible())
            viewer.removeEffect(MobEffects.NIGHT_VISION);
    }

    /** Whether the entity senses somebody now whom a cloak hides from others. */
    static boolean feels(LivingEntity viewer, LivingEntity other)
    {
        Sense sense = senses.get(viewer);
        return sense != null && sense.type.seesHidden(sense.level) && viewer.distanceTo(other) <= sense.type.getRange(sense.level);
    }

    /** Whether nothing can cloud the senses of the entity right now. */
    static boolean isSensing(LivingEntity entity)
    {
        return !senses.isEmpty() && senses.containsKey(entity);
    }

    /** What the viewer may know at this moment. */
    private static List<Sign> signs(LivingEntity viewer, Sense sense)
    {
        List<Sign> signs = new ArrayList<>();
        float range = sense.type.getRange(sense.level);
        boolean pulse = sense.age % pulseTicks(sense) == 0;
        if (sense.type.warns(sense.level))
            warn(viewer, range, signs);
        viewer.level().getEntitiesOfClass(LivingEntity.class, AABB.ofSize(viewer.position(), range * 2D, range * 2D, range * 2D), entity -> isFelt(entity, viewer, sense, range)).stream()
            .sorted(Comparator.comparingDouble(viewer::distanceToSqr)).limit(MAX_SIGNS).forEach(entity ->
            {
                Kind kind = kindOf(entity, viewer, sense.type.seesHidden(sense.level));
                if (kind != Kind.PULSE)
                    signs.add(new Sign(kind, entity.getId(), entity.position()));
                else if (pulse)
                    signs.add(new Sign(kind, 0, entity.position()));
            });
        return signs;
    }

    /** A pulse has to fall on a tick at which the figures are told. */
    private static int pulseTicks(Sense sense)
    {
        return Math.max(1, Math.round((float) sense.type.getPulseTicks(sense.level) / SCAN_TICKS)) * SCAN_TICKS;
    }

    private static boolean isFelt(LivingEntity entity, LivingEntity viewer, Sense sense, float range)
    {
        if (entity == viewer || !entity.isAlive() || entity.isSpectator() || entity instanceof ArmorStand || entity.distanceTo(viewer) > range)
            return false;
        return sense.type.seesHidden(sense.level) || !Species.isUnseen(entity) && !AbilityCloak.hides(entity, viewer) || AbilityTargets.isAlly(entity, viewer);
    }

    /** What the viewer takes the entity for. An image passes for whoever it shows until somebody can tell the difference. */
    private static Kind kindOf(LivingEntity entity, LivingEntity viewer, boolean seesThrough)
    {
        LivingEntity shown = entity;
        if (entity instanceof ProjectedImage image && image.getOriginal() != null)
        {
            if (seesThrough)
                return Kind.IMAGE;
            shown = image.getOriginal();
        }
        if (shown == viewer || AbilityTargets.isAlly(shown, viewer))
            return Kind.ALLY;
        TeamsManager teams = TeamsManager.getInstance();
        if (teams.isRoundRunning() && TeamsCombatants.isParticipant(teams, shown))
            return Kind.PULSE;
        return shown instanceof Player || AbilityMindTrick.isFoe(shown, viewer) ? Kind.ENEMY : Kind.NEUTRAL;
    }

    /** Adds what flies at the viewer and who aims at them. Of the latter only the direction is told. */
    private static void warn(LivingEntity viewer, float range, List<Sign> signs)
    {
        Vec3 eyes = viewer.getEyePosition();
        Vec3 middle = viewer.getBoundingBox().getCenter();
        for (Entity entity : viewer.level().getEntities(viewer, viewer.getBoundingBox().inflate(THREAT_SEARCH), entity -> isThreat(entity, viewer)))
        {
            Vec3 motion = entity instanceof Bullet bullet ? bullet.getVelocity() : entity.getDeltaMovement();
            if (AbilityPush.meetingPoint(entity.position(), motion.scale(THREAT_TICKS), middle, THREAT_RADIUS) != null)
                signs.add(new Sign(Kind.THREAT, entity.getId(), entity.position()));
        }
        for (LivingEntity other : viewer.level().getEntitiesOfClass(LivingEntity.class, viewer.getBoundingBox().inflate(range), other -> aimsAt(other, viewer)))
            signs.add(new Sign(Kind.AIM, 0, eyes.add(other.getEyePosition().subtract(eyes).normalize().scale(SIGN_DISTANCE))));
    }

    private static boolean isThreat(Entity entity, LivingEntity viewer)
    {
        if (entity instanceof Grenade grenade)
            return grenade.canBeTurned() && grenade.getOwner().orElse(null) != viewer;
        return entity instanceof Bullet || entity instanceof Projectile projectile && projectile.getOwner() != viewer;
    }

    private static boolean aimsAt(LivingEntity other, LivingEntity viewer)
    {
        if (other instanceof ProjectedImage || !AbilityTargets.canHarm(other, viewer) || AbilityTargets.isAlly(other, viewer))
            return false;
        boolean fights = other instanceof Mob mob ? mob.getTarget() == viewer : other instanceof Player && !other.getMainHandItem().isEmpty();
        return fights && AbilityTargets.isInCone(viewer.getBoundingBox().getCenter(), other.getEyePosition(), AbilityTargets.look(other), AIM_ANGLE) && other.hasLineOfSight(viewer);
    }

    static void tick()
    {
        for (Map.Entry<LivingEntity, Sense> entry : List.copyOf(senses.entrySet()))
        {
            LivingEntity viewer = entry.getKey();
            Sense sense = entry.getValue();
            if (sense.isOver(viewer))
            {
                end(viewer);
                if (viewer instanceof ServerPlayer player)
                    PacketHandler.sendTo(PacketAbilitySense.over(sense.type, sense.level), player);
                AbilitySupport.play(viewer, sense.type, sense.type.getEndSound(sense.level));
                continue;
            }
            if (viewer instanceof ServerPlayer player && sense.age % SCAN_TICKS == 0)
                PacketHandler.sendTo(new PacketAbilitySense(sense.type, sense.level, sense.type.getDurationTicks(sense.level) - sense.age, signs(viewer, sense)), player);
            sense.age++;
        }
    }

    static void clear()
    {
        senses.clear();
    }
}
