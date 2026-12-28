package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.FlanDamageSources;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.abilities.PacketAbilityCast;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Whoever roots hold by the feet: they stay where they are, but still turn, strike, shoot and use abilities. The client of a rooted
 * player keeps them in place itself. Blades cut roots and fire burns them. Both sides.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilityRoots
{
    /** Ticks one blow with a blade takes off the time the roots hold. */
    static final int CUT_TICKS = 20;
    /** Ticks between two times thorns prick. */
    private static final int THORN_TICKS = 20;
    /** Blocks from the place at which the roots tear, as something else moved the victim there. */
    private static final double TEAR = 4D;
    private static final double TOLERANCE = 1D;
    private static final double PULL = 0.4D;

    private static final Map<LivingEntity, Root> SERVER = new HashMap<>();
    private static final Map<LivingEntity, Root> CLIENT = new HashMap<>();

    private static final class Root
    {
        private final Level world;
        private final Vec3 place;
        /** Null on the client, which only keeps the victim in place */
        @Nullable
        private final LivingEntity caster;
        @Nullable
        private final AbilityType type;
        private final int level;
        private int left;
        private int age;

        private Root(LivingEntity victim, @Nullable LivingEntity caster, @Nullable AbilityType type, int level, int ticks)
        {
            world = victim.level();
            place = victim.position();
            this.caster = caster;
            this.type = type;
            this.level = level;
            left = ticks;
        }

        private boolean isOver(LivingEntity victim)
        {
            return --left <= 0 || !victim.isAlive() || victim.isRemoved() || victim.level() != world || victim.position().subtract(place).horizontalDistance() > TEAR;
        }
    }

    private static Map<LivingEntity, Root> roots(Level level)
    {
        return level.isClientSide ? CLIENT : SERVER;
    }

    /** Whether roots hold the feet of the entity right now. Either side. */
    public static boolean isRooted(LivingEntity entity)
    {
        Map<LivingEntity, Root> roots = roots(entity.level());
        return !roots.isEmpty() && roots.containsKey(entity);
    }

    /** Server side. */
    static void root(LivingEntity victim, LivingEntity caster, AbilityType type, int level, int ticks)
    {
        victim.stopRiding();
        SERVER.put(victim, new Root(victim, caster, type, level, ticks));
    }

    /** The client learned that roots hold its own player. */
    public static void rootClient(LivingEntity player, int ticks)
    {
        CLIENT.put(player, new Root(player, null, null, 0, ticks));
    }

    /** Lets the entity go at once. Either side. */
    public static void release(LivingEntity entity)
    {
        Root root = roots(entity.level()).remove(entity);
        if (root != null)
            wither(entity, root);
    }

    /** Tells everyone that the roots are gone. */
    private static void wither(LivingEntity victim, Root root)
    {
        if (root.type == null)
            return;
        AbilityVictims.rest(victim);
        PacketHandler.sendToTracking(PacketAbilityCast.freed(victim, root.type, root.level, victim.position(), Vec3.ZERO), victim);
        AbilitySupport.play(victim, root.type, root.type.getEndSound(root.level));
    }

    /** Something hurts the victim, which may cut or burn the roots. Server side. */
    static void struck(LivingEntity victim, DamageSource source)
    {
        Root root = SERVER.isEmpty() || victim.level().isClientSide ? null : SERVER.get(victim);
        if (root == null)
            return;
        if (source.is(DamageTypeTags.IS_FIRE))
            release(victim);
        else if (source.getDirectEntity() instanceof LivingEntity attacker && attacker == source.getEntity() && !source.is(FlanDamageSources.ABILITY) && !source.is(FlanDamageSources.ABILITY_IMPACT) && cuts(attacker))
            root.left -= CUT_TICKS;
    }

    private static boolean cuts(LivingEntity attacker)
    {
        return attacker.getMainHandItem().getItem() instanceof SwordItem || attacker.getMainHandItem().getItem() instanceof AxeItem || AbilitySaberThrow.hasBlade(attacker);
    }

    /** Once per tick on each side. */
    public static void tick(boolean client)
    {
        Map<LivingEntity, Root> roots = client ? CLIENT : SERVER;
        for (Map.Entry<LivingEntity, Root> entry : List.copyOf(roots.entrySet()))
        {
            LivingEntity victim = entry.getKey();
            Root root = entry.getValue();
            if (root.isOver(victim) || !client && victim.isOnFire())
            {
                roots.remove(victim);
                wither(victim, root);
                continue;
            }
            root.age++;
            keep(victim, root);
            if (root.caster != null && root.type != null && root.age % THORN_TICKS == 0 && root.type.getDamage(root.level) > 0F && AbilityTargets.canHarm(victim, root.caster))
                AbilityDamage.strike(victim, root.caster, root.type, root.type.getDamage(root.level), Vec3.ZERO);
        }
    }

    private static void keep(LivingEntity victim, Root root)
    {
        Vec3 way = root.place.subtract(victim.position()).multiply(1D, 0D, 1D);
        if (victim instanceof ServerPlayer)
        {
            // Their own client keeps them in place, which looks smoother; this is for one that does not.
            if (way.length() <= TOLERANCE)
                return;
            victim.hurtMarked = true;
        }
        else if (victim instanceof Mob mob && !mob.getNavigation().isDone())
            mob.getNavigation().stop();
        Vec3 motion = victim.getDeltaMovement();
        victim.setDeltaMovement(way.x * PULL, Math.min(0D, motion.y), way.z * PULL);
    }

    /** Forgets everybody on one side. */
    public static void clear(boolean client)
    {
        (client ? CLIENT : SERVER).clear();
    }
}
