package com.wolffsmod.npcs.sim;

import com.flansmodultimate.api.equipment.AbilityProperties;
import com.flansmodultimate.api.equipment.AbilityProperties.Kind;
import com.flansmodultimate.api.equipment.FlansAbilities;
import com.flansmodultimate.api.teams.ClassAbility;
import com.wolffsmod.npcs.combat.NpcEquipment;
import com.wolffsmod.npcs.combat.NpcSkill;
import com.wolffsmod.npcs.tactics.NpcCombatMovement;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.entity.EntityNPCInterface;
import org.jetbrains.annotations.Nullable;

import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

/**
 * NPCs use the abilities of their class on the same energy as players: they push back what crowds them and what is thrown at them,
 * strike from afar with lightning or lift an enemy off the ground, leap at an enemy or pull it close when they fight hand to hand,
 * raise a barrier or catch the shots under fire, turn the light on whoever fears it, stop those who crowd or shoot at them, throw their blade at who is out
 * of its reach, drain others above all when wounded, and heal once they are out of danger. They shake the ground, scream and send dark orbs
 * among many enemies, run faster to get at an enemy or away from one, strengthen themselves and their allies in a fight, and trick the minds of
 * those who outnumber them. They mark a place when a fight begins and return to it when it goes badly, bring wounded allies to themselves, let
 * roots hold who crowds them, and feel for whoever hurts them unseen. Cloaked, those with a blade sneak up on an enemy, while those with a gun
 * hold their fire for a while and shoot out of hiding. Server thread.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class NpcAbilities
{
    /** Ticks between two looks for a use, and between two for something thrown at the NPC. */
    private static final int CHECK_INTERVAL = 5;
    private static final int THREAT_INTERVAL = 2;
    /** Ticks an NPC leaves between two abilities, at least and at random on top. */
    private static final int PAUSE = 30;
    private static final int PAUSE_SPREAD = 50;
    /** Ticks an NPC holds lightning for, drains others and shakes the ground, at least and at random on top, and the ones beyond the charge of a storm. */
    private static final int STREAM = 30;
    private static final int STREAM_SPREAD = 40;
    private static final int STORM_MARGIN = 10;
    /** Ticks an NPC chokes somebody and stands behind a barrier, at least and at random on top */
    private static final int CHOKE = 50;
    private static final int BARRIER = 60;
    private static final int BARRIER_SPREAD = 60;
    /** Ticks without a wound after which an NPC takes the time to heal. */
    private static final int CALM = 60;

    /** Blocks around the NPC within which an enemy crowds it. */
    static final double CLOSE = 5D;
    /** Blocks to its target from which an NPC uses lightning rather than its weapon, pulls the target close, and leaps at it. */
    static final double LIGHTNING_FROM = 4D;
    static final double PULL_FROM = 6D;
    static final double LEAP_FROM = 8D;
    /** Blocks an NPC feels safe to heal at from an enemy it does not see. */
    static final double SAFE = 10D;
    /** Share of its health below which an NPC heals. */
    static final float WOUNDED = 0.6F;
    /** Share of its health below which an NPC under fire hides behind a barrier rather than now and then. */
    static final float THREATENED = 0.75F;
    /** Angle of an ability that reaches all around, in degrees. */
    private static final double ALL_AROUND = 180D;
    /** Share of the range of a quake its target must be within, as the first shocks do not run as far. */
    private static final double QUAKE_SHARE = 0.7D;
    /** How far beyond a leap its goal may lie, as a share of it. */
    private static final double LEAP_SHORTFALL = 1.15D;

    /** Ticks an NPC stays cloaked at most. */
    private static final int CLOAK = 200;
    /** Ticks an NPC with a gun holds its fire under a cloak, at least and at random on top, and those the cloak takes to close. */
    private static final int LURK = 60;
    private static final int LURK_SPREAD = 60;
    private static final int LURK_CLOSED = 25;

    private static final Map<EntityNPCInterface, State> STATES = new WeakHashMap<>();

    private static final class State
    {
        @Nullable
        private Kind held;
        /** Whether the lightning it holds is to end in a storm, which it does not break off */
        private boolean storm;
        private int restUntil;
        /** Ticks of the NPC up to which it holds its fire under a cloak, and from which on it does so only unseen */
        private int lurkUntil;
        private int lurkUnseenFrom;
    }

    /**
     * What the NPC faces.
     *
     * @param distance
     *            blocks to its target, or -1 without one
     * @param seen
     *            whether it sees the target
     * @param crowd
     *            enemies within {@link #CLOSE} blocks
     * @param shooter
     *            whether the target fights at range
     * @param melee
     *            whether the NPC itself fights hand to hand
     * @param calm
     *            whether nobody hurt it lately
     * @param dark
     *            whether the light would do anything to the target
     * @param marked
     *            whether it can return to a mark
     * @param need
     *            whether an ally in reach needs a rescue
     */
    record Situation(double distance, boolean seen, int crowd, boolean shooter, boolean melee, float health, boolean calm, boolean dark, boolean marked, boolean need)
    {
        Situation(double distance, boolean seen, int crowd, boolean shooter, boolean melee, float health, boolean calm)
        {
            this(distance, seen, crowd, shooter, melee, health, calm, false, false, false);
        }

        boolean engaged()
        {
            return distance >= 0D && seen;
        }
    }

    private record Option(ClassAbility ability, AbilityProperties properties)
    {}

    public static void tick(EntityNPCInterface npc)
    {
        if (!NpcAbilitySettings.present(npc))
            return;
        State state = STATES.computeIfAbsent(npc, entity -> new State());
        if (npc.isKilled() || !npc.isAlive() || npc.isNoAi() || npc.isPassenger() || NpcFreeze.frozen(npc))
        {
            if (state.held != null)
                stop(npc, state);
            return;
        }
        if (state.held != null)
        {
            goOn(npc, state);
            return;
        }
        int time = npc.tickCount + npc.getId();
        if (time % THREAT_INTERVAL == 0 && npc.tickCount >= state.restUntil - PAUSE && turnThreat(npc, state))
            return;
        if (time % CHECK_INTERVAL == 0 && npc.tickCount >= state.restUntil)
            look(npc, state);
    }

    /** @return whether the NPC holds its fire because it hides under a cloak, which its first shot would end; not once its target sees it all the same */
    public static boolean lurks(EntityNPCInterface npc, LivingEntity target)
    {
        State state = STATES.get(npc);
        if (state == null || state.held != Kind.CLOAK || npc.tickCount >= state.lurkUntil)
            return false;
        if (npc.tickCount < state.lurkUnseenFrom || FlansAbilities.forgets(target, npc))
            return true;
        state.lurkUntil = 0;
        return false;
    }

    private static List<Option> options(EntityNPCInterface npc)
    {
        return NpcAbilitySettings.read(npc).stream()
            .flatMap(ability -> FlansAbilities.getProperties(ability.ability(), ability.level()).map(properties -> new Option(ability, properties)).stream()).toList();
    }

    /** Pushes back a grenade or a shot that is about to hit the NPC. */
    private static boolean turnThreat(EntityNPCInterface npc, State state)
    {
        for (Option option : options(npc))
        {
            if (option.properties.kind() != Kind.PUSH || !FlansAbilities.isReady(npc, option.ability.ability(), option.ability.level()))
                continue;
            Optional<Entity> threat = FlansAbilities.findThreat(npc, option.ability.ability(), option.ability.level());
            if (threat.isPresent() && use(npc, state, option, threat.get().position(), 0))
                return true;
        }
        return false;
    }

    private static void look(EntityNPCInterface npc, State state)
    {
        LivingEntity target = npc.getTarget();
        if (target != null && (!target.isAlive() || target.level() != npc.level()))
            target = null;
        if (target == null && npc.getHealth() >= npc.getMaxHealth() * WOUNDED && isCalm(npc))
            return;
        // Whoever may not shoot at an enemy yet, having only just seen it, does nothing else to it either.
        if (target != null && NpcSkill.holdsFire(npc, target))
            return;
        List<Option> options = options(npc);
        Situation situation = situation(npc, target, options);
        RandomSource random = npc.getRandom();
        List<Option> wanted = options.stream().filter(option -> urge(option.properties, situation) > random.nextFloat())
            .sorted(Comparator.comparingInt((Option option) -> option.properties.kind().ordinal()).reversed()).toList();
        for (Option option : wanted)
        {
            Kind kind = option.properties.kind();
            if (kind == Kind.LEAP && (!npc.onGround() || !NpcCombatMovement.permits(npc, target.position()) || !headroom(npc)))
                continue;
            if (use(npc, state, option, aim(npc, option, target), ticks(npc, option, situation)))
                return;
        }
    }

    @Nullable
    private static Vec3 aim(EntityNPCInterface npc, Option option, @Nullable LivingEntity target)
    {
        Kind kind = option.properties.kind();
        if (kind == Kind.RESCUE)
            return inNeed(npc, option).map(ally -> ally.getBoundingBox().getCenter()).orElse(null);
        if (kind == Kind.HEAL || kind == Kind.SPEED || kind == Kind.RAGE || kind == Kind.MEDITATION || kind == Kind.PROJECTION || kind == Kind.CLOAK || kind == Kind.PHASE_WALK || kind == Kind.FORCE_SENSE || target == null)
            return null;
        return kind == Kind.LEAP ? target.position() : target.getBoundingBox().getCenter();
    }

    private static Situation situation(EntityNPCInterface npc, @Nullable LivingEntity target, List<Option> options)
    {
        boolean dark = target != null && options.stream().anyMatch(option -> option.properties.kind() == Kind.LIGHT && FlansAbilities.isFeared(target, option.ability.ability()));
        int crowd = npc.level().getEntitiesOfClass(LivingEntity.class, npc.getBoundingBox().inflate(CLOSE), other -> other == target || isEnemy(npc, other)).size();
        boolean marked = options.stream().anyMatch(option -> option.properties.kind() == Kind.PHASE_WALK && FlansAbilities.isMarked(npc, option.ability.ability()));
        boolean need = options.stream().anyMatch(option -> option.properties.kind() == Kind.RESCUE && inNeed(npc, option).isPresent());
        return new Situation(target == null ? -1D : npc.distanceTo(target), target != null && npc.getSensing().hasLineOfSight(target), crowd, target != null && shoots(target),
            !NpcEquipment.fightsAtRange(npc), npc.getHealth() / npc.getMaxHealth(), isCalm(npc), dark, marked, need);
    }

    private static boolean isCalm(EntityNPCInterface npc)
    {
        return npc.hurtTime <= 0 && (npc.getLastHurtByMob() == null || npc.tickCount - npc.getLastHurtByMobTimestamp() > CALM);
    }

    private static Optional<LivingEntity> inNeed(EntityNPCInterface npc, Option option)
    {
        return FlansAbilities.findInNeed(npc, option.ability.ability(), option.ability.level());
    }

    private static boolean isEnemy(EntityNPCInterface npc, LivingEntity other)
    {
        if (other == npc || !other.isAlive())
            return false;
        return other instanceof Mob mob && mob.getTarget() == npc || other instanceof EntityNPCInterface stranger && npc.faction.isAggressiveToNpc(stranger);
    }

    private static boolean shoots(LivingEntity target)
    {
        return target instanceof EntityNPCInterface npc ? NpcEquipment.fightsAtRange(npc) : target instanceof RangedAttackMob || NpcEquipment.ranged(target.getMainHandItem());
    }

    private static boolean headroom(EntityNPCInterface npc)
    {
        return npc.level().noCollision(npc, npc.getBoundingBox().expandTowards(0D, 2D, 0D));
    }

    /** @return the chance, 0 to 1, that the NPC uses the ability when it looks at this situation */
    static float urge(AbilityProperties ability, Situation situation)
    {
        double distance = situation.distance;
        return switch (ability.kind())
        {
            case PUSH -> pushUrge(ability, situation);
            case PULL -> pullUrge(ability, situation);
            case LEAP -> leapUrge(ability, situation);
            case LIGHTNING -> lightningUrge(ability, situation);
            case CHOKE, TELEKINESIS -> situation.engaged() && distance <= ability.range() && situation.crowd <= ability.targets() ? 0.35F : 0F;
            case LIGHT -> situation.engaged() && situation.dark && distance <= ability.range() ? 0.5F : 0F;
            case BARRIER, TUTAMINIS -> barrierUrge(situation);
            case STASIS, PLANT_SURGE -> stasisUrge(ability, situation);
            case SABER_THROW -> saberThrowUrge(ability, situation);
            case DRAIN -> drainUrge(ability, situation);
            case QUAKE -> quakeUrge(ability, situation);
            case SCREAM, DESTRUCTION -> screamUrge(ability, situation);
            case SPEED -> speedUrge(situation);
            case RAGE -> rageUrge(situation);
            case MEDITATION -> situation.engaged() ? 0.25F : 0F;
            case MIND_TRICK, FEAR -> mindTrickUrge(ability, situation);
            case PROJECTION -> projectionUrge(situation);
            case CLOAK -> cloakUrge(situation);
            case HEAL -> healUrge(situation);
            case PHASE_WALK -> phaseWalkUrge(situation);
            // Nobody is helped by being brought into a crowd.
            case RESCUE -> situation.need && situation.crowd <= 1 ? 0.6F : 0F;
            // For whoever hurts it without being seen.
            case FORCE_SENSE -> !situation.seen && !situation.calm ? 0.5F : 0F;
            // An NPC has no reason to go without its shield.
            case SHIELD_SWITCH -> 0F;
        };
    }

    private static float pushUrge(AbilityProperties ability, Situation situation)
    {
        if (situation.crowd > 1)
            return 0.8F;
        // One enemy alone is worth it now and then, more so for an NPC that would rather keep it away.
        if (!situation.engaged() || situation.distance > Math.min(CLOSE, ability.range()))
            return 0F;
        return situation.melee ? 0.12F : 0.5F;
    }

    private static float pullUrge(AbilityProperties ability, Situation situation)
    {
        if (!situation.engaged() || !situation.melee || situation.distance < PULL_FROM || situation.distance > ability.range())
            return 0F;
        return situation.shooter ? 0.5F : 0.15F;
    }

    private static float leapUrge(AbilityProperties ability, Situation situation)
    {
        if (!situation.engaged() || !situation.melee || situation.distance < LEAP_FROM || situation.distance > ability.range() * LEAP_SHORTFALL)
            return 0F;
        return 0.4F;
    }

    private static float lightningUrge(AbilityProperties ability, Situation situation)
    {
        if (!situation.engaged() || situation.distance > ability.range())
            return 0F;
        return situation.distance >= LIGHTNING_FROM || situation.crowd > 2 ? 0.5F : 0F;
    }

    private static float quakeUrge(AbilityProperties ability, Situation situation)
    {
        if (!situation.engaged() || situation.distance > ability.range() * QUAKE_SHARE)
            return 0F;
        return situation.crowd > 1 ? 0.6F : 0.12F;
    }

    private static float mindTrickUrge(AbilityProperties ability, Situation situation)
    {
        if (!situation.engaged() || situation.distance > ability.range())
            return 0F;
        return situation.crowd > 1 || situation.health < THREATENED ? 0.3F : 0.08F;
    }

    /** Images are for a fight against many, or against somebody who shoots. */
    private static float projectionUrge(Situation situation)
    {
        if (!situation.engaged())
            return 0F;
        return situation.crowd > 1 || situation.shooter || situation.health < THREATENED ? 0.35F : 0.1F;
    }

    /** To come close unseen with a blade, or to shoot from where nobody expects it with a gun. The first attack ends it. */
    private static float cloakUrge(Situation situation)
    {
        if (!situation.engaged() || situation.distance < PULL_FROM)
            return 0F;
        if (!situation.melee && situation.health < THREATENED)
            return 0.35F;
        // A gunner gives up shots for it, so it hides less often than somebody who has to cross the field.
        float urge = situation.shooter ? 0.35F : 0.15F;
        return situation.melee ? urge : urge * 0.5F;
    }

    /** A mark while all is well, and the way back to it when the fight goes badly. */
    private static float phaseWalkUrge(Situation situation)
    {
        if (!situation.engaged())
            return 0F;
        if (situation.marked)
            return situation.health < WOUNDED && !situation.calm ? 0.8F : 0F;
        return situation.health >= THREATENED && situation.distance >= CLOSE ? 0.6F : 0F;
    }

    private static float barrierUrge(Situation situation)
    {
        if (!situation.engaged() || !situation.shooter || situation.distance < CLOSE)
            return 0F;
        return situation.health < THREATENED && !situation.calm ? 0.5F : 0.08F;
    }

    private static float stasisUrge(AbilityProperties ability, Situation situation)
    {
        if (!situation.engaged() || situation.distance > ability.range())
            return 0F;
        if (situation.crowd > 1)
            return 0.6F;
        return situation.shooter || situation.health < THREATENED ? 0.3F : 0.1F;
    }

    private static float saberThrowUrge(AbilityProperties ability, Situation situation)
    {
        if (!situation.engaged() || situation.distance > ability.range())
            return 0F;
        // At close quarters the blade is better kept in the hand, unless it is to circle among many.
        if (ability.angle() >= ALL_AROUND)
            return situation.crowd > 1 ? 0.6F : 0.15F;
        return situation.distance >= LIGHTNING_FROM ? 0.4F : 0F;
    }

    private static float drainUrge(AbilityProperties ability, Situation situation)
    {
        if (!situation.engaged() || situation.distance > ability.range())
            return 0F;
        return situation.health < THREATENED ? 0.6F : 0.2F;
    }

    private static float screamUrge(AbilityProperties ability, Situation situation)
    {
        if (!situation.engaged() || situation.distance > ability.range())
            return 0F;
        return situation.crowd > 1 ? 0.6F : 0.2F;
    }

    /** To get at an enemy with a blade, or away from one with a gun. */
    private static float speedUrge(Situation situation)
    {
        if (!situation.engaged())
            return 0F;
        if (situation.melee)
            return situation.distance >= PULL_FROM ? 0.35F : 0F;
        return situation.distance < CLOSE ? 0.3F : 0F;
    }

    /** Close to the enemy, as it leaves the NPC weak, and rather when it is in trouble. */
    private static float rageUrge(Situation situation)
    {
        if (!situation.engaged() || situation.melee && situation.distance > LEAP_FROM)
            return 0F;
        return situation.crowd > 1 || situation.health < THREATENED ? 0.4F : 0.1F;
    }

    private static float healUrge(Situation situation)
    {
        return situation.health < WOUNDED && situation.calm && (situation.distance < 0D || !situation.seen && situation.distance >= SAFE) ? 1F : 0F;
    }

    private static int ticks(EntityNPCInterface npc, Option option, Situation situation)
    {
        Kind kind = option.properties.kind();
        if (kind == Kind.CHOKE || kind == Kind.TELEKINESIS)
            return CHOKE + npc.getRandom().nextInt(STREAM_SPREAD);
        if (kind == Kind.BARRIER || kind == Kind.TUTAMINIS)
            return BARRIER + npc.getRandom().nextInt(BARRIER_SPREAD);
        if (kind == Kind.CLOAK)
            return CLOAK;
        if (kind == Kind.DRAIN || kind == Kind.QUAKE)
            return STREAM + npc.getRandom().nextInt(STREAM_SPREAD);
        if (kind != Kind.LIGHTNING)
            return 0;
        // A storm is for a group, or for an enemy that has the NPC in trouble.
        if ((situation.crowd > 1 || situation.health < WOUNDED) && FlansAbilities.isStormReady(npc, option.ability.ability(), option.ability.level()))
            return FlansAbilities.getStormTicks() + STORM_MARGIN;
        return STREAM + npc.getRandom().nextInt(STREAM_SPREAD);
    }

    private static boolean use(EntityNPCInterface npc, State state, Option option, @Nullable Vec3 aim, int ticks)
    {
        if (!FlansAbilities.use(npc, option.ability.ability(), option.ability.level(), aim, ticks))
            return false;
        if (option.properties.held())
        {
            state.held = option.properties.kind();
            state.storm = option.properties.kind() == Kind.LIGHTNING && ticks > FlansAbilities.getStormTicks();
            state.lurkUnseenFrom = npc.tickCount + LURK_CLOSED;
            state.lurkUntil = NpcEquipment.fightsAtRange(npc) ? npc.tickCount + LURK + npc.getRandom().nextInt(LURK_SPREAD) : 0;
        }
        else
            rest(npc, state);
        return true;
    }

    /** Keeps the hands on the target, and ends what no longer serves. */
    private static void goOn(EntityNPCInterface npc, State state)
    {
        LivingEntity target = npc.getTarget();
        boolean seen = target != null && target.isAlive() && npc.getSensing().hasLineOfSight(target);
        if (seen && state.held != Kind.HEAL)
            npc.getLookControl().setLookAt(target, 40F, 60F);
        boolean done = switch (state.held)
        {
            case HEAL -> npc.getHealth() >= npc.getMaxHealth() || seen && npc.distanceTo(target) < CLOSE;
            case CLOAK -> target == null || !target.isAlive();
            default -> !state.storm && !seen;
        };
        if (done || !FlansAbilities.isHolding(npc))
            stop(npc, state);
    }

    private static void stop(EntityNPCInterface npc, State state)
    {
        FlansAbilities.stop(npc);
        state.held = null;
        state.storm = false;
        rest(npc, state);
    }

    private static void rest(EntityNPCInterface npc, State state)
    {
        state.restUntil = npc.tickCount + PAUSE + npc.getRandom().nextInt(PAUSE_SPREAD);
    }
}
