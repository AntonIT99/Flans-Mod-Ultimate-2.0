package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.outside.OutsideScene;
import com.flansmodultimate.client.outside.SceneLocal;
import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GunScreenShake;
import com.flansmodultimate.client.render.effects.VehicleScreenShake;
import com.flansmodultimate.client.sound.SoundHelper;
import com.flansmodultimate.common.abilities.AbilityBehaviour;
import com.flansmodultimate.common.abilities.AbilityLink;
import com.flansmodultimate.common.abilities.AbilityRoots;
import com.flansmodultimate.common.abilities.AbilitySaberThrow;
import com.flansmodultimate.common.abilities.AbilitySense;
import com.flansmodultimate.common.abilities.AbilityVictims;
import com.flansmodultimate.common.abilities.BarrierShells;
import com.flansmodultimate.common.abilities.StoppedProjectiles;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.network.client.abilities.PacketAbilityHold;
import com.flansmodultimate.platform.render.ShaderPlatform;
import com.mojang.blaze3d.vertex.PoseStack;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.ObjIntConsumer;

/** Everything abilities show in the world at the moment. Render thread. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilityEffects
{
    private static final int MAX_EFFECTS = 96;
    private static final double MAX_DISTANCE = 128D;
    /** Strength of all light for players who asked for calmer effects. */
    private static final float REDUCED = 0.4F;
    private static final float ALL_AROUND = 180F;
    private static final double SHAKE_REACH = 2.5D;
    /** Ticks a projectile stays longer than its stasis, in case word of its end is late */
    private static final int SPARE_TICKS = 10;

    private static final SceneLocal<List<AbilityEffect>> effects = new SceneLocal<>(ArrayList::new);
    @Nullable
    private static final SceneLocal<AtomicReference<ClientLevel>> WORLD = new SceneLocal<>(AtomicReference::new);

    static boolean isReduced()
    {
        return ModClientConfig.get().reduceAbilityFlashes;
    }

    private static float power()
    {
        return isReduced() ? REDUCED : 1F;
    }

    /** An ability that acts at once went off. The caster is null when this client does not see them. */
    // One argument per field of the message
    @SuppressWarnings("java:S107")
    public static void cast(@Nullable Entity caster, int casterId, AbilityType type, int level, int seed, Vec3 origin, Vec3 direction, int[] targets)
    {
        ClientLevel current = Minecraft.getInstance().level;
        if (current == null)
            return;
        LivingEntity living = caster instanceof LivingEntity entity ? entity : null;
        switch (type.getBehaviour())
        {
            case LEAP -> leap(current, living, type, level, seed, origin);
            case PULL -> pull(current, living, type, level, seed, origin, direction, targets);
            case LIGHT -> light(current, living, type, level, seed, origin, direction, targets);
            case STASIS -> stasis(current, living, type, level, seed, origin, direction, targets);
            case SABER_THROW -> throwBlade(current, living, type, level, seed, origin, targets);
            case SCREAM -> scream(current, living, type, level, seed, origin, direction, targets);
            case SPEED, RAGE, MEDITATION -> strengthen(current, living, type, level, seed, targets);
            case MIND_TRICK -> trick(current, living, type, level, seed, origin, direction, targets);
            case TUTAMINIS -> blast(current, living, type, level, seed, origin, direction, targets);
            case DESTRUCTION -> destroy(current, living, type, level, seed, origin, direction);
            case PROJECTION -> project(current, living, type, level, seed, origin, targets);
            case FEAR -> frighten(current, living, type, level, seed, origin, direction, targets);
            case PHASE_WALK -> phaseWalk(current, living, type, level, seed, origin, direction);
            case RESCUE -> rescue(current, living, type, level, seed, origin, direction, targets);
            case PLANT_SURGE -> grow(current, caster, type, level, seed, origin, targets, casterId);
            case FORCE_SENSE -> openMind(current, living, type, level, seed, origin, targets);
            default -> push(current, living, type, level, seed, origin, direction);
        }
    }

    private static double feet(@Nullable LivingEntity caster, Vec3 origin)
    {
        return caster == null ? origin.y - 1.2D : caster.getY();
    }

    private static Vec3 hand(@Nullable LivingEntity caster, Vec3 origin, Vec3 direction, int level)
    {
        return caster == null ? origin.add(direction.scale(0.7D)) : AbilityPoses.hand(caster, direction, level >= 2);
    }

    private static void punch(@Nullable LivingEntity caster, float strength)
    {
        if (caster != null && caster == Minecraft.getInstance().player && !isReduced())
            GunScreenShake.addPunch(strength);
    }

    private static void push(ClientLevel current, @Nullable LivingEntity caster, AbilityType type, int level, int seed, Vec3 origin, Vec3 direction)
    {
        boolean allAround = type.getAngle(level) >= ALL_AROUND;
        if (caster != null)
            AbilityPoses.start(caster, allAround ? AbilityPoses.Gesture.BURST : gesture(level));
        if (allAround)
        {
            add(current, new PushBurstEffect(current, seed, type, level, origin, feet(caster, origin), power()));
            shake(origin, type.getRange(level), 1.6F);
            return;
        }
        add(current, new PushConeEffect(current, seed, type, level, origin, direction, hand(caster, origin, direction, level), power()));
        punch(caster, 8F + 6F * level);
    }

    // One argument per field of the message
    @SuppressWarnings("java:S107")
    private static void pull(ClientLevel current, @Nullable LivingEntity caster, AbilityType type, int level, int seed, Vec3 origin, Vec3 direction, int[] targets)
    {
        boolean allAround = type.getAngle(level) >= ALL_AROUND;
        if (caster != null)
            AbilityPoses.start(caster, allAround ? AbilityPoses.Gesture.VORTEX : AbilityPoses.Gesture.PULL);
        if (allAround)
            add(current, new VortexEffect(current, seed, type, level, origin, feet(caster, origin), power()));
        else
            add(current, new PullEffect(current, seed, type, level, hand(caster, origin, direction, level), direction, targets, power()));
        punch(caster, 6F + 4F * level);
    }

    // One argument per field of the message
    @SuppressWarnings("java:S107")
    private static void light(ClientLevel current, @Nullable LivingEntity caster, AbilityType type, int level, int seed, Vec3 origin, Vec3 direction, int[] targets)
    {
        if (caster != null)
            AbilityPoses.start(caster, level >= LightEffect.PILLAR_FROM ? AbilityPoses.Gesture.SKY : AbilityPoses.Gesture.RAISED);
        add(current, new LightEffect(current, seed, type, level, origin, direction, feet(caster, origin), targets, caster, power()));
        if (level >= LightEffect.PILLAR_FROM)
            shake(origin, type.getRange(level) * 0.6F, 0.5F * (level - 2));
    }

    // One argument per field of the message
    @SuppressWarnings("java:S107")
    private static void stasis(ClientLevel current, @Nullable LivingEntity caster, AbilityType type, int level, int seed, Vec3 origin, Vec3 direction, int[] targets)
    {
        boolean allAround = type.getAngle(level) >= ALL_AROUND;
        if (caster != null)
            AbilityPoses.start(caster, allAround ? AbilityPoses.Gesture.SHIELD : gesture(level));
        add(current, new StasisEffect(current, seed, type, level, origin, direction, hand(caster, origin, direction, level), feet(caster, origin), targets, caster, power()));
        if (allAround)
            shake(origin, type.getRange(level), 0.5F);
        punch(caster, 4F + 3F * level);
    }

    // One argument per field of the message
    @SuppressWarnings("java:S107")
    private static void throwBlade(ClientLevel current, @Nullable LivingEntity caster, AbilityType type, int level, int seed, Vec3 origin, int[] targets)
    {
        if (targets.length == 0)
            return;
        if (caster != null)
            AbilityPoses.hold(caster, AbilityPoses.Gesture.THROW);
        add(current, new SaberEffect(current, seed, type, level, origin, targets[0], caster, power()));
        punch(caster, 7F + 2F * level);
    }

    // One argument per field of the message
    @SuppressWarnings("java:S107")
    private static void scream(ClientLevel current, @Nullable LivingEntity caster, AbilityType type, int level, int seed, Vec3 origin, Vec3 direction, int[] targets)
    {
        if (caster != null)
            AbilityPoses.start(caster, AbilityPoses.Gesture.SCREAM);
        add(current, new ScreamEffect(current, seed, type, level, origin, direction, feet(caster, origin), targets, caster, power()));
        if (type.getAngle(level) >= ALL_AROUND)
            shake(origin, type.getRange(level), 1.5F);
        else
            punch(caster, 9F + 5F * level);
    }

    // One argument per field of the message
    @SuppressWarnings("java:S107")
    private static void blast(ClientLevel current, @Nullable LivingEntity caster, AbilityType type, int level, int seed, Vec3 origin, Vec3 direction, int[] targets)
    {
        float gathered = 1F;
        for (AbilityEffect effect : effects.get())
            if (effect instanceof TutaminisEffect catching && catching.getCaster() == caster)
                gathered = catching.getGathered();
        if (caster != null)
            AbilityPoses.start(caster, AbilityPoses.Gesture.BOTH_HANDS);
        add(current, new BlastEffect(current, seed, type, level, origin, direction, hand(caster, origin, direction, level), targets, gathered, power()));
        punch(caster, (6F + 4F * level) * gathered);
        shake(origin, 6F + 2F * level, 0.25F * level * gathered);
    }

    // One argument per field of the message
    @SuppressWarnings("java:S107")
    private static void destroy(ClientLevel current, @Nullable LivingEntity caster, AbilityType type, int level, int seed, Vec3 origin, Vec3 direction)
    {
        if (caster != null)
            AbilityPoses.start(caster, AbilityPoses.Gesture.BOTH_HANDS);
        add(current, new DestructionEffect(current, seed, type, level, origin, direction, caster, power()));
        punch(caster, 3F + 2F * level);
    }

    /** @return the orb of the caster that has not burst yet */
    @Nullable
    private static DestructionEffect orbOf(@Nullable Entity caster, AbilityType type)
    {
        for (AbilityEffect effect : effects.get())
            if (effect instanceof DestructionEffect orb && orb.isFrom(caster, type))
                return orb;
        return null;
    }

    /** An ability that acts on the caster for a while, and perhaps on others along with them. */
    private static void strengthen(ClientLevel current, @Nullable LivingEntity caster, AbilityType type, int level, int seed, int[] targets)
    {
        if (caster == null)
            return;
        endStrength(caster, type);
        switch (type.getBehaviour())
        {
            case SPEED ->
            {
                AbilityPoses.start(caster, AbilityPoses.Gesture.LEAP);
                add(current, new SpeedEffect(current, seed, type, level, caster, power()));
            }
            case RAGE ->
            {
                AbilityPoses.start(caster, AbilityPoses.Gesture.SCREAM);
                add(current, new RageEffect(current, seed, type, level, caster, power()));
                shake(caster.position(), 2F + level, 0.2F * level);
            }
            default ->
            {
                AbilityPoses.start(caster, AbilityPoses.Gesture.MEDITATE);
                add(current, new MeditationEffect(current, seed, type, level, caster, targets, power()));
            }
        }
    }

    private static void endStrength(@Nullable Entity caster, AbilityType type)
    {
        for (AbilityEffect effect : effects.get())
            if (effect instanceof SelfEffect own && own.isOf(caster, type))
                own.end();
    }

    // One argument per field of the message
    @SuppressWarnings("java:S107")
    private static void trick(ClientLevel current, @Nullable LivingEntity caster, AbilityType type, int level, int seed, Vec3 origin, Vec3 direction, int[] targets)
    {
        if (caster != null)
            AbilityPoses.start(caster, AbilityPoses.Gesture.WAVE);
        add(current, new MindTrickEffect(current, seed, type, level, origin, direction, hand(caster, origin, direction, 1), feet(caster, origin), targets, power()));
    }

    private static void project(ClientLevel current, @Nullable LivingEntity caster, AbilityType type, int level, int seed, Vec3 origin, int[] targets)
    {
        if (caster != null)
            AbilityPoses.start(caster, level >= 3 ? AbilityPoses.Gesture.BURST : AbilityPoses.Gesture.VORTEX);
        add(current, new ProjectionEffect(current, seed, type, level, origin, caster, targets, power()));
        punch(caster, 3F + 2F * level);
    }

    // One argument per field of the message
    @SuppressWarnings("java:S107")
    private static void frighten(ClientLevel current, @Nullable LivingEntity caster, AbilityType type, int level, int seed, Vec3 origin, Vec3 direction, int[] targets)
    {
        if (caster != null)
            AbilityPoses.start(caster, level >= FearEffect.SHADOW_FROM ? AbilityPoses.Gesture.BURST : AbilityPoses.Gesture.CHOKE);
        add(current, new FearEffect(current, seed, type, level, origin, direction, caster, targets, power()));
        if (level >= FearEffect.SHADOW_FROM)
            shake(origin, type.getRange(level), 0.35F * level);
    }

    private static void phaseWalk(ClientLevel current, @Nullable LivingEntity caster, AbilityType type, int level, int seed, Vec3 from, Vec3 to)
    {
        if (caster != null)
            AbilityPoses.start(caster, level >= PhaseWalkEffect.RIFT_FROM ? AbilityPoses.Gesture.BURST : AbilityPoses.Gesture.VORTEX);
        add(current, new PhaseWalkEffect(current, seed, type, level, from, to, caster, power()));
        punch(caster, 6F + 4F * level);
        if (type.hasLanding(level))
            shake(to, type.getRadius(level) * 2F, 1.3F);
    }

    // One argument per field of the message
    @SuppressWarnings("java:S107")
    private static void rescue(ClientLevel current, @Nullable LivingEntity caster, AbilityType type, int level, int seed, Vec3 origin, Vec3 direction, int[] targets)
    {
        if (caster != null)
            AbilityPoses.start(caster, type.getAngle(level) >= ALL_AROUND ? AbilityPoses.Gesture.VORTEX : AbilityPoses.Gesture.PULL);
        Vec3 hand = caster == null ? origin.add(0D, 1.3D, 0D) : hand(caster, origin, direction, level);
        RescueEffect rescue = new RescueEffect(current, seed, type, level, origin, direction, hand, targets, caster, power());
        for (LivingEntity ally : rescue.allies())
        {
            effects.get().forEach(effect -> effect.rescued(ally));
            if (ally == Minecraft.getInstance().player)
                AbilityVictims.free(ally);
        }
        add(current, rescue);
        punch(caster, 4F + 3F * level);
    }

    // One argument per field of the message
    @SuppressWarnings("java:S107")
    private static void grow(ClientLevel current, @Nullable Entity caster, AbilityType type, int level, int seed, Vec3 origin, int[] targets, int casterId)
    {
        if (caster instanceof LivingEntity living)
            AbilityPoses.start(living, level >= RootsEffect.THICKET_FROM ? AbilityPoses.Gesture.SKY : AbilityPoses.Gesture.RAISED);
        add(current, new RootsEffect(current, seed, type, level, origin, caster, casterId, targets, power()));
        if (level >= RootsEffect.THICKET_FROM)
            shake(origin, type.getRange(level), 0.25F * level);
    }

    // One argument per field of the message
    @SuppressWarnings("java:S107")
    private static void openMind(ClientLevel current, @Nullable LivingEntity caster, AbilityType type, int level, int seed, Vec3 origin, int[] targets)
    {
        if (caster != null)
            AbilityPoses.start(caster, level >= 3 ? AbilityPoses.Gesture.MEDITATE : AbilityPoses.Gesture.HEAL);
        add(current, new SenseWaveEffect(current, seed, type, level, origin, targets, caster, power()));
    }

    /** The server tells the player what they sense, or that it is over when no time is left. */
    public static void sensed(LivingEntity viewer, AbilityType type, int level, int left, List<AbilitySense.Sign> signs)
    {
        ClientLevel current = Minecraft.getInstance().level;
        if (current == null)
            return;
        SenseEffect running = null;
        for (AbilityEffect effect : effects.get())
            if (effect instanceof SenseEffect sense && sense.isRunning())
                running = sense;
        // More time than before means that it began anew.
        if (running != null && (left <= 0 || !running.isOf(viewer, type) || running.level != level || left > type.getDurationTicks(level) - running.age + SPARE_TICKS))
        {
            running.end();
            running = null;
        }
        if (left <= 0)
            return;
        if (running == null)
        {
            running = new SenseEffect(current, current.random.nextInt(), type, level, viewer, power());
            add(current, running);
        }
        running.sense(signs);
    }

    /** A mark stands at the place, for these ticks from now. */
    // One argument per field of the message
    @SuppressWarnings("java:S107")
    public static void marked(int owner, AbilityType type, int level, int seed, Vec3 at, int ticks)
    {
        ClientLevel current = Minecraft.getInstance().level;
        if (current == null)
            return;
        for (AbilityEffect effect : effects.get())
            if (effect instanceof MarkEffect mark && mark.getOwner() == owner)
            {
                if (mark.isAt(at))
                {
                    mark.renew(ticks);
                    return;
                }
                mark.end();
            }
        if (current.getEntity(owner) instanceof LivingEntity caster && caster.position().distanceTo(at) < 1D)
            AbilityPoses.start(caster, AbilityPoses.Gesture.WAVE);
        add(current, new MarkEffect(current, seed, owner, type, level, at, ticks, power()));
    }

    public static void unmarked(int owner)
    {
        for (AbilityEffect effect : effects.get())
            if (effect instanceof MarkEffect mark && mark.getOwner() == owner)
                mark.end();
    }

    /** Whether the player senses the living now, which no darkness hides from them. */
    static boolean isSensing()
    {
        for (AbilityEffect effect : effects.get())
            if (effect instanceof SenseEffect sense && sense.isRunning())
                return true;
        return false;
    }

    /** @return the ticks for which the entity can still return to its mark, or -1 without one */
    static int markOf(@Nullable Entity owner, AbilityType type)
    {
        for (AbilityEffect effect : effects.get())
            if (owner != null && effect instanceof MarkEffect mark && mark.isOf(owner.getId(), type))
                return mark.left();
        return -1;
    }

    /** Whether a cloak hides the entity so that its body is not drawn. */
    public static boolean isCloaked(LivingEntity entity)
    {
        for (AbilityEffect effect : effects.get())
            if (effect instanceof CloakEffect cloak && cloak.hides(entity))
                return true;
        return false;
    }

    /** Time goes on where the caster had stopped it, or what strengthened them is over. */
    public static void released(@Nullable Entity caster, AbilityType type, int level, int seed, Vec3 origin)
    {
        ClientLevel current = Minecraft.getInstance().level;
        if (current == null)
            return;
        if (type.getBehaviour() == AbilityBehaviour.DESTRUCTION)
        {
            DestructionEffect orb = orbOf(caster, type);
            if (orb != null)
                orb.burst(origin);
            return;
        }
        LivingEntity living = caster instanceof LivingEntity entity ? entity : null;
        for (AbilityEffect effect : effects.get())
            if (effect instanceof StasisEffect stasis && stasis.isFrom(living, type))
                stasis.release();
        endStrength(caster, type);
        if (!type.throwsAtEnd(level))
            return;
        if (living != null)
            AbilityPoses.start(living, AbilityPoses.Gesture.BURST);
        add(current, new PushBurstEffect(current, seed, type, level, origin, feet(living, origin), power()));
        shake(origin, type.getRange(level), 1.3F);
    }

    /** A projectile stops in its flight. */
    public static void stopped(@Nullable Entity projectile, AbilityType type, int level, int seed, Vec3 at, Vec3 velocity)
    {
        ClientLevel current = Minecraft.getInstance().level;
        if (current == null || projectile == null)
            return;
        StoppedProjectiles.stop(projectile, at, type.getDurationTicks(level) + SPARE_TICKS);
        if (effects.get().size() < MAX_EFFECTS / 2)
            add(current, new StoppedEffect(current, seed, type, projectile, at, velocity, power()));
    }

    /** A stopped projectile flies on, the mind of a mob is its own again, or an image is gone. */
    public static void freed(@Nullable Entity projectile, AbilityType type, int level, int seed, Vec3 at, Vec3 velocity)
    {
        if (projectile != null)
        {
            effects.get().forEach(effect -> effect.freed(projectile, type));
            StoppedProjectiles.release(projectile);
        }
        ClientLevel current = Minecraft.getInstance().level;
        if (current != null)
            add(current, new SparkEffect(current, seed, type.getColour(), at, velocity, 0.35F + 0.05F * level, power()));
    }

    private static void leap(ClientLevel current, @Nullable LivingEntity caster, AbilityType type, int level, int seed, Vec3 from)
    {
        if (caster == null)
            return;
        endLeap(caster);
        AbilityPoses.hold(caster, AbilityPoses.Gesture.LEAP);
        add(current, new LeapEffect(current, seed, type, level, caster, from, power()));
        punch(caster, 6F + 3F * level);
    }

    private static void endLeap(LivingEntity caster)
    {
        for (AbilityEffect effect : effects.get())
            if (effect instanceof LeapEffect leap && leap.isBy(caster))
                leap.land();
    }

    /** Somebody learned the ability. */
    public static void learned(@Nullable Entity learner, AbilityType type, int seed)
    {
        ClientLevel current = Minecraft.getInstance().level;
        if (current != null && learner instanceof LivingEntity living)
            add(current, new LearnEffect(current, seed, type, living, power()));
    }

    /** A leap ended in a blow that runs over the ground from the place. */
    public static void landed(@Nullable Entity caster, AbilityType type, int level, int seed, Vec3 origin)
    {
        ClientLevel current = Minecraft.getInstance().level;
        if (current == null)
            return;
        LivingEntity living = caster instanceof LivingEntity entity ? entity : null;
        if (living != null)
        {
            endLeap(living);
            AbilityPoses.start(living, AbilityPoses.Gesture.BURST);
        }
        add(current, new PushBurstEffect(current, seed, type, level, origin, feet(living, origin), power()));
        shake(origin, type.getRange(level) * 1.5F, 1.4F);
    }

    private static AbilityPoses.Gesture gesture(int level)
    {
        return level >= 2 ? AbilityPoses.Gesture.BOTH_HANDS : AbilityPoses.Gesture.ONE_HAND;
    }

    /** The server tells about an ability someone holds: that it began or goes on, with whom it reaches, or that it is over. */
    public static void hold(LivingEntity caster, AbilityType type, int level, PacketAbilityHold.Stage stage, int seed, List<AbilityLink> links)
    {
        ClientLevel current = Minecraft.getInstance().level;
        if (current == null)
            return;
        HeldEffect held = heldBy(caster);
        boolean stopped = stage == PacketAbilityHold.Stage.STOPPED;
        if (held != null && (stopped || held.seed != seed))
        {
            held.stop();
            held = null;
        }
        if (stopped)
        {
            AbilityPoses.release(caster);
            return;
        }
        if (held == null)
        {
            held = switch (type.getBehaviour())
            {
                case HEAL -> new HealEffect(caster, current, seed, type, level, power());
                case CHOKE -> new ChokeEffect(caster, current, seed, type, level, power());
                case BARRIER -> new BarrierEffect(caster, current, seed, type, level, power());
                case DRAIN -> new DrainEffect(caster, current, seed, type, level, power());
                case QUAKE -> new QuakeEffect(caster, current, seed, type, level, power());
                case TELEKINESIS -> new TelekinesisEffect(caster, current, seed, type, level, power());
                case TUTAMINIS -> new TutaminisEffect(caster, current, seed, type, level, power());
                case CLOAK -> new CloakEffect(caster, current, seed, type, level, power());
                default -> new LightningEffect(caster, current, seed, type, level, power());
            };
            add(current, held);
            // Whoever is cloaked has their hands free.
            if (type.getBehaviour() == AbilityBehaviour.CLOAK)
                AbilityPoses.start(caster, AbilityPoses.Gesture.VORTEX);
            else
                AbilityPoses.hold(caster, switch (type.getBehaviour())
            {
                case HEAL -> AbilityPoses.Gesture.HEAL;
                case CHOKE, TELEKINESIS -> AbilityPoses.Gesture.CHOKE;
                case BARRIER, TUTAMINIS -> AbilityPoses.Gesture.SHIELD;
                case QUAKE -> AbilityPoses.Gesture.PRESS;
                case DRAIN -> type.getAngle(level) >= ALL_AROUND ? AbilityPoses.Gesture.DRAW_IN : gesture(level);
                default -> gesture(level);
            });
        }
        held.renew(links, stage == PacketAbilityHold.Stage.CHARGING);
    }

    /** @return what the caster holds at the moment, or null */
    @Nullable
    static HeldEffect heldBy(@Nullable Entity caster)
    {
        for (AbilityEffect effect : effects.get())
            if (effect instanceof HeldEffect held && held.getCaster() == caster && held.isRunning())
                return held;
        return null;
    }

    /** A storm breaks loose above the place and strikes the targets in their order. */
    // One argument per field of the message
    @SuppressWarnings("java:S107")
    public static void storm(@Nullable Entity caster, AbilityType type, int level, int seed, Vec3 origin, double height, int[] targets)
    {
        ClientLevel current = Minecraft.getInstance().level;
        if (current == null)
            return;
        if (caster instanceof LivingEntity living)
            AbilityPoses.start(living, AbilityPoses.Gesture.SKY);
        add(current, new StormEffect(current, seed, type, level, origin, height, targets, power()));
        shake(origin, type.getRange(level) * 0.5F, 2F);
    }

    /** A projectile was turned back at the place and now flies in the direction, or a thrown blade met something there. */
    public static void turned(@Nullable Entity caster, AbilityType type, int level, int seed, Vec3 at, Vec3 direction)
    {
        ClientLevel current = Minecraft.getInstance().level;
        if (type.getBehaviour() == AbilityBehaviour.DESTRUCTION)
        {
            DestructionEffect orb = orbOf(caster, type);
            if (orb != null)
                orb.stopAt(at);
            return;
        }
        boolean blade = type.getBehaviour() == AbilityBehaviour.SABER_THROW && caster instanceof LivingEntity;
        int colour = blade ? SaberEffect.colourOf(((LivingEntity) caster).getMainHandItem(), type) : type.getColour();
        if (current != null)
            add(current, new SparkEffect(current, seed, colour, at, direction, 0.45F + 0.08F * level, power()));
    }

    /** What an ability threw hit a wall at the velocity. */
    public static void impact(@Nullable Entity target, AbilityType type, int seed, Vec3 at, Vec3 velocity)
    {
        ClientLevel current = Minecraft.getInstance().level;
        if (current == null)
            return;
        float speed = (float) velocity.length();
        double depth = target == null ? 0.4D : target.getBbWidth() * 0.6D;
        Vec3 wall = velocity.lengthSqr() < 1.0E-6D ? at : at.add(velocity.normalize().scale(depth));
        add(current, new SparkEffect(current, seed, type.getColour(), wall, velocity.reverse(), Mth.clamp(speed, 0.6F, 1.8F), power()));
        for (int i = 0; i < 3; i++)
            AbilityGround.stir(current, at, velocity.scale(-0.15D), 5, true);
    }

    /** The caster's barrier took a hit at the place and has this share of its strength left. */
    public static void absorbed(@Nullable Entity caster, AbilityType type, int seed, Vec3 at, float share)
    {
        ClientLevel current = Minecraft.getInstance().level;
        if (current == null)
            return;
        HeldEffect held = caster == null ? null : heldBy(caster);
        if (held instanceof BarrierEffect barrier)
            barrier.hit(at, share);
        else if (held instanceof TutaminisEffect catching)
            catching.caught(at, share);
        SoundHelper.playSound(type.getStrikeSound(seed), at, type.getSoundRange(), true, false, false, UUID.randomUUID(), null);
        add(current, new SparkEffect(current, seed, type.getColour(), at, caster == null ? Vec3.ZERO : at.subtract(BarrierShells.centreOf(caster)), 0.4F, power()));
    }

    /** A barrier around the place had taken all it could. */
    public static void shattered(@Nullable Entity caster, AbilityType type, int level, int seed, Vec3 centre, Vec3 look)
    {
        ClientLevel current = Minecraft.getInstance().level;
        if (current == null)
            return;
        add(current, new ShatterEffect(current, seed, type, level, centre, look, power()));
        if (caster == Minecraft.getInstance().player)
            shake(centre, type.getRadius(level), 0.7F);
    }

    /** Shakes the view of a player near a burst, less the farther away they are. */
    static void shake(Vec3 at, float range, float strength)
    {
        Entity viewer = Minecraft.getInstance().getCameraEntity();
        if (viewer == null || isReduced())
            return;
        float near = (float) (1D - viewer.position().distanceTo(at) / (range * SHAKE_REACH));
        if (near <= 0F)
            return;
        VehicleScreenShake.add(strength * near * 6F, 0.9F, Util.getMillis());
        GunScreenShake.addPunch(45F * near);
    }

    /** A tremor that goes on, much weaker than the shake of a burst. */
    static void tremble(Vec3 at, float range, float strength)
    {
        Entity viewer = Minecraft.getInstance().getCameraEntity();
        if (viewer == null || isReduced())
            return;
        float near = (float) (1D - viewer.position().distanceTo(at) / (range * SHAKE_REACH));
        if (near > 0F)
            VehicleScreenShake.add(strength * near * 6F, 0.5F, Util.getMillis());
    }

    static void add(ClientLevel current, AbilityEffect effect)
    {
        if (WORLD.get().get() != current)
        {
            clear();
            WORLD.get().set(current);
        }
        if (effects.get().size() >= MAX_EFFECTS)
            effects.get().remove(0).dropped();
        effects.get().add(effect);
    }

    /** Once per client tick. */
    public static void tick()
    {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != WORLD.get().get())
            reset();
        if (mc.isPaused())
            return;
        if (!OutsideScene.isActive())
            AbilityPoses.tick();
        // An effect can start others while it ticks, such as a storm that strikes a vehicle.
        for (AbilityEffect effect : List.copyOf(effects.get()))
        {
            effect.age++;
            if (effect.age < effect.duration())
                effect.tick();
        }
        effects.get().removeIf(effect -> effect.age >= effect.duration());
    }

    public static void render(PoseStack poseStack, MultiBufferSource.BufferSource buffers, Camera camera, float partialTick)
    {
        if (effects.get().isEmpty() || ShaderPlatform.isRenderingShadowPass())
            return;
        boolean solid = false;
        for (AbilityEffect effect : effects.get())
            if (effect.hasSolids() && effect.centre().distanceTo(camera.getPosition()) < MAX_DISTANCE)
            {
                effect.renderSolids(poseStack, buffers, camera, effect.age + partialTick);
                solid = true;
            }
        if (solid)
            buffers.endBatch();
        GlowCanvas canvas = new GlowCanvas(poseStack, buffers, camera);
        for (AbilityEffect effect : effects.get())
        {
            double distance = effect.centre().distanceTo(camera.getPosition());
            if (distance < MAX_DISTANCE)
                effect.render(canvas, effect.age + partialTick, AbilityEffect.detail(distance));
        }
        canvas.finish();
    }

    /** @return whether any effect casts light on its surroundings */
    public static boolean isGlowing()
    {
        return !effects.get().isEmpty();
    }

    /** Hands over the place and brightness of each light the effects cast. */
    public static void lights(ObjIntConsumer<BlockPos> consumer)
    {
        for (AbilityEffect effect : effects.get())
        {
            for (AbilityEffect.Glow glow : effect.glows())
                if (glow.level() > 0)
                    consumer.accept(BlockPos.containing(glow.at()), Math.min(15, glow.level()));
        }
    }

    private static void clear()
    {
        effects.get().clear();
        // The rest is kept for both worlds together.
        if (OutsideScene.isActive())
            return;
        BarrierShells.clearClient();
        AbilityVictims.clear(true);
        AbilityRoots.clear(true);
        StoppedProjectiles.clear(true);
        AbilitySaberThrow.clear(true);
        ImageFigure.clear();
    }

    public static void reset()
    {
        clear();
        if (!OutsideScene.isActive())
            AbilityPoses.reset();
        WORLD.get().set(Minecraft.getInstance().level);
    }
}
