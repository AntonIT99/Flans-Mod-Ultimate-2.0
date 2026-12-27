package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GunScreenShake;
import com.flansmodultimate.client.render.effects.VehicleScreenShake;
import com.flansmodultimate.common.abilities.AbilityBehaviour;
import com.flansmodultimate.common.abilities.AbilityLink;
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
import java.util.function.BiConsumer;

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

    private static final List<AbilityEffect> effects = new ArrayList<>();
    @Nullable
    private static ClientLevel world;

    static boolean isReduced()
    {
        return ModClientConfig.get().reduceAbilityFlashes;
    }

    private static float power()
    {
        return isReduced() ? REDUCED : 1F;
    }

    /** An ability that acts at once went off. The caster is null when this client does not see them. */
    public static void cast(@Nullable Entity caster, AbilityType type, int level, int seed, Vec3 origin, Vec3 direction, int[] targets)
    {
        ClientLevel current = Minecraft.getInstance().level;
        if (current == null)
            return;
        LivingEntity living = caster instanceof LivingEntity entity ? entity : null;
        switch (type.getBehaviour())
        {
            case LEAP -> leap(current, living, type, level, seed, origin);
            case PULL -> pull(current, living, type, level, seed, origin, direction, targets);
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
        for (AbilityEffect effect : effects)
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
            boolean heals = type.getBehaviour() == AbilityBehaviour.HEAL;
            held = heals ? new HealEffect(caster, current, seed, type, level, power()) : new LightningEffect(caster, current, seed, type, level, power());
            add(current, held);
            AbilityPoses.hold(caster, heals ? AbilityPoses.Gesture.HEAL : gesture(level));
        }
        held.renew(links, stage == PacketAbilityHold.Stage.CHARGING);
    }

    /** @return what the caster holds at the moment, or null */
    @Nullable
    static HeldEffect heldBy(@Nullable Entity caster)
    {
        for (AbilityEffect effect : effects)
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

    /** A projectile was turned back at the place and now flies in the direction. */
    public static void turned(AbilityType type, int level, int seed, Vec3 at, Vec3 direction)
    {
        ClientLevel current = Minecraft.getInstance().level;
        if (current != null)
            add(current, new SparkEffect(current, seed, type.getColour(), at, direction, 0.45F + 0.08F * level, power()));
    }

    /** What an ability threw hit a wall at the velocity. */
    public static void impact(@Nullable Entity target, AbilityType type, int seed, Vec3 at, Vec3 velocity)
    {
        ClientLevel current = Minecraft.getInstance().level;
        if (current == null)
            return;
        float speed = (float) velocity.length();
        Vec3 wall = velocity.lengthSqr() < 1.0E-6D ? at : at.add(velocity.normalize().scale(target == null ? 0.4D : target.getBbWidth() * 0.6D));
        add(current, new SparkEffect(current, seed, type.getColour(), wall, velocity.reverse(), Mth.clamp(speed, 0.6F, 1.8F), power()));
        for (int i = 0; i < 3; i++)
            AbilityGround.stir(current, at, velocity.scale(-0.15D), 5, true);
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

    static void add(ClientLevel current, AbilityEffect effect)
    {
        if (world != current)
        {
            effects.clear();
            world = current;
        }
        if (effects.size() >= MAX_EFFECTS)
            effects.remove(0);
        effects.add(effect);
    }

    /** Once per client tick. */
    public static void tick()
    {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != world)
            reset();
        if (mc.isPaused())
            return;
        AbilityPoses.tick();
        // An effect can start others while it ticks, such as a storm that strikes a vehicle.
        for (AbilityEffect effect : List.copyOf(effects))
        {
            effect.age++;
            if (effect.age < effect.duration())
                effect.tick();
        }
        effects.removeIf(effect -> effect.age >= effect.duration());
    }

    public static void render(PoseStack poseStack, MultiBufferSource.BufferSource buffers, Camera camera, float partialTick)
    {
        if (effects.isEmpty() || ShaderPlatform.isRenderingShadowPass())
            return;
        GlowCanvas canvas = new GlowCanvas(poseStack, buffers, camera);
        for (AbilityEffect effect : effects)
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
        return !effects.isEmpty();
    }

    /** Hands over the place and brightness of each light the effects cast. */
    public static void lights(BiConsumer<BlockPos, Integer> consumer)
    {
        for (AbilityEffect effect : effects)
        {
            for (AbilityEffect.Glow glow : effect.glows())
                if (glow.level() > 0)
                    consumer.accept(BlockPos.containing(glow.at()), Math.min(15, glow.level()));
        }
    }

    public static void reset()
    {
        effects.clear();
        AbilityPoses.reset();
        world = Minecraft.getInstance().level;
    }
}
