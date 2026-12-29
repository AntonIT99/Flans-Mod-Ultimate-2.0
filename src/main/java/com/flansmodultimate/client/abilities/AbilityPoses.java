package com.flansmodultimate.client.abilities;

import com.flansmodultimate.common.abilities.AbilitySaberThrow;
import com.flansmodultimate.common.species.Species;
import com.flansmodultimate.platform.client.ClientPlatform;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The arms of whoever uses an ability: on their model for others, and in front of the player's own eyes. Render thread. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilityPoses
{
    private static final float RAISE_TICKS = 1.5F;
    private static final float HOLD_TICKS = 6F;
    private static final float LOWER_TICKS = 6F;
    /** Ticks the arms stay up while a storm rages. */
    private static final float SKY_TICKS = 34F;
    private static final float RAISED_TICKS = 14F;
    /** Ticks in which the hands that pull are drawn back, and those in which the arms close around a vortex */
    private static final float DRAW_TICKS = 8F;
    private static final float VORTEX_TICKS = 20F;
    /** Ticks in which the arm that throws comes forward */
    private static final float SWING_TICKS = 4F;
    private static final float SCREAM_TICKS = 16F;
    private static final float MEDITATE_TICKS = 34F;
    /** Ticks in which the hand that waves passes by */
    private static final float WAVE_TICKS = 13F;

    /** How the arms move. */
    public enum Gesture
    {
        /** The free hand is thrust forward. */
        ONE_HAND,
        /** Both hands are thrust forward, except one that holds something. */
        BOTH_HANDS,
        /** Both arms are flung out to the sides. */
        BURST,
        /** The free hand is held up in front of the chest, open. */
        HEAL,
        /** Both arms are raised to the sky. */
        SKY,
        /** The hands reach out and are drawn back to the chest. */
        PULL,
        /** Both arms are flung out to the sides and close in front of the chest. */
        VORTEX,
        /** Both arms are swept back while the body flies. */
        LEAP,
        /** The free hand is raised in front, its fingers around something that is not there. */
        CHOKE,
        /** Somebody's hands clutch at their own throat while their legs kick. */
        CHOKED,
        /** Both hands are held up in front, palms outwards. */
        SHIELD,
        /** One arm is raised to the sky. */
        RAISED,
        /** The hand that held a blade is flung forward and stays out to catch it. */
        THROW,
        /** Both arms are held low and open, palms up. */
        DRAW_IN,
        /** Both arms are pressed down towards the ground, which makes them tremble. */
        PRESS,
        /** Both arms are pulled back with clenched fists while the head is thrust forward. */
        SCREAM,
        /** The hands are held together in front of the chest, the head bowed. */
        MEDITATE,
        /** The free hand passes slowly in front of the body from one side to the other. */
        WAVE
    }

    private static final class Cast
    {
        private final Gesture gesture;
        /** When the arms start to come down, never for as long as the ability is held */
        private float lowerFrom;
        private int age;

        private Cast(Gesture gesture, float lowerFrom)
        {
            this.gesture = gesture;
            this.lowerFrom = lowerFrom;
        }

        private boolean isOver()
        {
            return age > lowerFrom + LOWER_TICKS;
        }

        private float weight(float partialTick)
        {
            float time = age + partialTick;
            float raised = Mth.clamp(time / RAISE_TICKS, 0F, 1F);
            float lowered = Mth.clamp((time - lowerFrom) / LOWER_TICKS, 0F, 1F);
            return raised * (1F - lowered * lowered * (3F - 2F * lowered));
        }

        /** How far the arm that throws has come forward, from 0 to 1. */
        private float swung(float partialTick)
        {
            float share = Mth.clamp((age + partialTick) / SWING_TICKS, 0F, 1F);
            return share * share;
        }

        /** How far the hand that waves has passed by, from 0 to 1. */
        private float waved(float partialTick)
        {
            float share = Mth.clamp((age + partialTick) / (WAVE_TICKS + RAISE_TICKS), 0F, 1F);
            return share * share * (3F - 2F * share);
        }

        /** How far the arms that pull are drawn in, from 0 to 1. */
        private float drawn(float partialTick)
        {
            float whole = gesture == Gesture.VORTEX ? VORTEX_TICKS : DRAW_TICKS;
            float share = Mth.clamp((age + partialTick - RAISE_TICKS) / (whole - RAISE_TICKS), 0F, 1F);
            return share * share;
        }
    }

    /** The gestures both arms make, whatever the hands hold. */
    private static final Set<Gesture> WITH_BOTH = EnumSet.of(Gesture.BURST, Gesture.SKY, Gesture.VORTEX, Gesture.LEAP, Gesture.CHOKED, Gesture.DRAW_IN, Gesture.PRESS, Gesture.SCREAM, Gesture.MEDITATE);
    private static final Map<Integer, Cast> casts = new HashMap<>();

    public static void start(LivingEntity caster, Gesture gesture)
    {
        casts.put(caster.getId(), new Cast(gesture, RAISE_TICKS + holdTicks(gesture)));
    }

    private static float holdTicks(Gesture gesture)
    {
        return switch (gesture)
        {
            case SKY -> SKY_TICKS;
            case RAISED -> RAISED_TICKS;
            case PULL -> DRAW_TICKS;
            case VORTEX -> VORTEX_TICKS;
            case SCREAM -> SCREAM_TICKS;
            case MEDITATE -> MEDITATE_TICKS;
            case WAVE -> WAVE_TICKS;
            default -> HOLD_TICKS;
        };
    }

    /** Keeps the arms up until they are released. */
    static void hold(LivingEntity caster, Gesture gesture)
    {
        casts.put(caster.getId(), new Cast(gesture, Float.POSITIVE_INFINITY));
    }

    static void release(LivingEntity caster)
    {
        Cast cast = casts.get(caster.getId());
        if (cast != null && Float.isInfinite(cast.lowerFrom))
            cast.lowerFrom = Math.max(RAISE_TICKS, cast.age);
    }

    /** The arms come back once a leap is over, unless something else moves them by then. */
    static void land(LivingEntity caster)
    {
        Cast cast = casts.get(caster.getId());
        if (cast != null && cast.gesture == Gesture.LEAP)
            release(caster);
    }

    static void tick()
    {
        casts.values().removeIf(cast ->
        {
            cast.age++;
            return cast.isOver();
        });
    }

    static void reset()
    {
        casts.clear();
    }

    /** Whether the arm takes part: a hand that holds something only does when no other is free. */
    private static boolean usesArm(LivingEntity caster, Gesture gesture, HumanoidArm arm)
    {
        if (WITH_BOTH.contains(gesture))
            return true;
        if (gesture == Gesture.THROW)
            return arm == caster.getMainArm();
        boolean mainFree = caster.getMainHandItem().isEmpty();
        boolean offFree = caster.getOffhandItem().isEmpty();
        boolean isMain = arm == caster.getMainArm();
        if ((gesture == Gesture.BOTH_HANDS || gesture == Gesture.PULL || gesture == Gesture.SHIELD) && mainFree && offFree)
            return true;
        // The off hand, unless only the main hand is free.
        return isMain == (mainFree && !offFree);
    }

    /** Where the hand that casts is, for the light around it. */
    static Vec3 hand(LivingEntity caster, Vec3 look, boolean both)
    {
        Vec3 right = look.cross(new Vec3(0D, 1D, 0D));
        right = right.lengthSqr() < 1.0E-4D ? new Vec3(1D, 0D, 0D) : right.normalize();
        Gesture gesture = both ? Gesture.BOTH_HANDS : Gesture.ONE_HAND;
        double side = (usesArm(caster, gesture, HumanoidArm.RIGHT) ? 0.33D : 0D) - (usesArm(caster, gesture, HumanoidArm.LEFT) ? 0.33D : 0D);
        double scale = caster.getBbHeight() / 1.8D;
        if (isOwnView(caster))
            return caster.getEyePosition().add(look.scale(1.3D)).add(right.scale(side * 1.4D)).add(0D, -0.35D, 0D);
        return new Vec3(caster.getX(), caster.getY() + 1.3D * scale, caster.getZ()).add(right.scale(side * scale)).add(look.scale(0.75D * scale));
    }

    /** Where the hands of a caster are at this part of the tick, only those that take part. */
    static List<Vec3> hands(LivingEntity caster, float partialTick, boolean both)
    {
        Vec3 look = caster.getViewVector(partialTick);
        Vec3 right = look.cross(new Vec3(0D, 1D, 0D));
        right = right.lengthSqr() < 1.0E-4D ? new Vec3(1D, 0D, 0D) : right.normalize();
        double scale = caster.getBbHeight() / 1.8D;
        boolean own = isOwnView(caster);
        Vec3 middle = own ? caster.getEyePosition(partialTick).add(look.scale(1.25D)).subtract(right.cross(look).scale(0.42D))
            : caster.getPosition(partialTick).add(0D, 1.3D * scale, 0D).add(look.scale(0.75D * scale));
        List<Vec3> hands = new ArrayList<>(2);
        for (HumanoidArm arm : HumanoidArm.values())
            if (usesArm(caster, both ? Gesture.BOTH_HANDS : Gesture.ONE_HAND, arm))
                hands.add(middle.add(right.scale((arm == HumanoidArm.RIGHT ? 1D : -1D) * (own ? 0.5D : 0.33D * scale))));
        return hands;
    }

    /** Where the hands of somebody are who presses them down at their sides. */
    static List<Vec3> lowHands(LivingEntity caster, float partialTick)
    {
        float turned = Mth.lerp(partialTick, caster.yBodyRotO, caster.yBodyRot) * Mth.DEG_TO_RAD;
        Vec3 ahead = new Vec3(-Mth.sin(turned), 0D, Mth.cos(turned));
        Vec3 right = new Vec3(-ahead.z, 0D, ahead.x);
        double scale = caster.getBbHeight() / 1.8D;
        Vec3 middle = caster.getPosition(partialTick).add(0D, 0.95D * scale, 0D).add(ahead.scale(0.5D * scale));
        return List.of(middle.add(right.scale(0.52D * scale)), middle.subtract(right.scale(0.52D * scale)));
    }

    static boolean isOwnView(Entity entity)
    {
        Minecraft mc = Minecraft.getInstance();
        return entity == mc.player && mc.options.getCameraType().isFirstPerson();
    }

    /** Moves the arms of a model towards the gesture its entity is making. Runs after everything else has posed them. */
    public static void apply(HumanoidModel<?> model, LivingEntity entity)
    {
        if (casts.isEmpty())
            return;
        Cast cast = casts.get(entity.getId());
        // In first person the model only lends its arms to what is drawn in front of the eyes.
        if (cast == null || isOwnView(entity))
            return;
        for (HumanoidArm arm : HumanoidArm.values())
            if (usesArm(entity, cast.gesture, arm))
                pose(model, arm, cast, ClientPlatform.partialTick());
        if (cast.gesture == Gesture.CHOKED)
            kick(model, cast, ClientPlatform.partialTick());
        if (cast.gesture == Gesture.SCREAM || cast.gesture == Gesture.MEDITATE)
        {
            float weight = cast.weight(ClientPlatform.partialTick());
            float bent = cast.gesture == Gesture.MEDITATE ? 0.45F : -0.35F + 0.05F * Mth.sin((cast.age + ClientPlatform.partialTick()) * 2.7F);
            turn(model.head, weight, bent, model.head.yRot, 0F);
            model.hat.copyFrom(model.head);
        }
    }

    /** Legs that find no ground, the head thrown back. */
    private static void kick(HumanoidModel<?> model, Cast cast, float partialTick)
    {
        float weight = cast.weight(partialTick);
        float time = cast.age + partialTick;
        turn(model.rightLeg, weight, 0.15F + 0.45F * Mth.sin(time * 0.55F), 0F, 0.06F);
        turn(model.leftLeg, weight, 0.1F + 0.45F * Mth.sin(time * 0.47F + 2.4F), 0F, -0.06F);
        turn(model.head, weight, -0.45F + 0.08F * Mth.sin(time * 0.8F), model.head.yRot, 0.1F * Mth.sin(time * 0.37F));
        model.hat.copyFrom(model.head);
    }

    private static void pose(HumanoidModel<?> model, HumanoidArm arm, Cast cast, float partialTick)
    {
        float weight = cast.weight(partialTick);
        float drawn = cast.drawn(partialTick);
        boolean right = arm == HumanoidArm.RIGHT;
        float side = right ? 1F : -1F;
        ModelPart part = right ? model.rightArm : model.leftArm;
        switch (cast.gesture)
        {
            case BURST -> turn(part, weight, -0.35F, 0F, side * 1.45F);
            case SKY -> turn(part, weight, -2.75F, 0F, side * 0.45F);
            case HEAL -> turn(part, weight, -1.15F, side * -0.35F, 0F);
            case LEAP -> turn(part, weight, 0.95F, 0F, side * 0.3F);
            case CHOKE -> turn(part, weight, model.head.xRot - 1.75F, model.head.yRot - side * 0.15F, 0F);
            case CHOKED -> turn(part, weight, -2.25F + 0.06F * Mth.sin(cast.age + partialTick), side * -0.75F, 0F);
            case SHIELD -> turn(part, weight, model.head.xRot * 0.5F - 1.75F, model.head.yRot + side * 0.12F, side * 0.12F);
            case RAISED -> turn(part, weight, -2.9F, 0F, side * 0.15F);
            // From over the shoulder to the front
            case THROW -> turn(part, weight, model.head.xRot - Mth.lerp(cast.swung(partialTick), 3F, Mth.HALF_PI), model.head.yRot - side * 0.05F, 0F);
            case DRAW_IN -> turn(part, weight, -0.6F + 0.05F * Mth.sin((cast.age + partialTick) * 0.3F), side * 0.35F, side * 0.75F);
            case PRESS -> turn(part, weight, -0.75F + 0.05F * Mth.sin((cast.age + partialTick) * 2.1F + side), side * -0.1F, side * 0.35F + 0.03F * Mth.sin((cast.age + partialTick) * 1.7F));
            case SCREAM -> turn(part, weight, 0.55F + 0.04F * Mth.sin((cast.age + partialTick) * 2.9F + side), 0F, side * 0.75F);
            case MEDITATE -> turn(part, weight, -0.95F + 0.02F * Mth.sin((cast.age + partialTick) * 0.15F), side * -0.62F, 0F);
            case WAVE -> turn(part, weight, model.head.xRot - 1.4F, model.head.yRot + side * Mth.lerp(cast.waved(partialTick), -0.75F, 0.55F), 0F);
            case VORTEX -> turn(part, weight, Mth.lerp(drawn, -0.35F, -1.2F), side * -0.55F * drawn, side * 1.45F * (1F - drawn));
            // Drawn back, the hands end up beside the chest.
            case PULL -> turn(part, weight, Mth.lerp(drawn, model.head.xRot - Mth.HALF_PI, -0.55F), Mth.lerp(drawn, model.head.yRot - side * 0.08F, side * -0.45F), 0F);
            default -> turn(part, weight, model.head.xRot - Mth.HALF_PI, model.head.yRot - side * 0.08F, 0F);
        }
    }

    private static void turn(ModelPart part, float weight, float xRot, float yRot, float zRot)
    {
        part.xRot = Mth.lerp(weight, part.xRot, xRot);
        part.yRot = Mth.lerp(weight, part.yRot, yRot);
        part.zRot = Mth.lerp(weight, part.zRot, zRot);
    }

    /**
     * Draws the player's own casting arms in first person.
     *
     * @return whether this stands in for the hand the game would draw
     */
    public static boolean renderFirstPerson(PoseStack poseStack, MultiBufferSource buffers, int light, float partialTick, InteractionHand hand)
    {
        LocalPlayer player = Minecraft.getInstance().player;
        Cast cast = player == null ? null : casts.get(player.getId());
        // The blade is in the air, so the hand is empty whatever else it does.
        boolean away = player != null && hand == InteractionHand.MAIN_HAND && AbilitySaberThrow.isAway(player);
        if (cast == null || cast.gesture == Gesture.LEAP || cast.gesture == Gesture.CHOKED || cast.gesture == Gesture.SCREAM || player.isInvisible() || Species.hidesBody(player) || player.isScoping()
            || cast.gesture == Gesture.THROW && !away)
            return away;
        PlayerRenderer renderer = renderer(player);
        // Drawn along with the main hand, which is there whatever the other one holds.
        if (renderer == null || hand != InteractionHand.MAIN_HAND)
            return away;
        for (HumanoidArm arm : HumanoidArm.values())
            if (usesArm(player, cast.gesture, arm))
                renderArm(player, renderer, poseStack, buffers, light, arm, cast, partialTick);
        return away || usesArm(player, cast.gesture, player.getMainArm()) && player.getMainHandItem().isEmpty();
    }

    @Nullable
    private static PlayerRenderer renderer(LocalPlayer player)
    {
        EntityRenderer<?> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player);
        return renderer instanceof PlayerRenderer playerRenderer ? playerRenderer : null;
    }

    /** The empty hand as the game holds it, raised from below and pushed towards the middle of the view. */
    @SuppressWarnings("java:S107") // One argument per part of the render state
    private static void renderArm(LocalPlayer player, PlayerRenderer renderer, PoseStack poseStack, MultiBufferSource buffers, int light, HumanoidArm arm, Cast cast, float partialTick)
    {
        Gesture gesture = cast.gesture;
        float weight = cast.weight(partialTick);
        float drawn = gesture == Gesture.PULL || gesture == Gesture.VORTEX ? cast.drawn(partialTick) : 0F;
        float side = arm == HumanoidArm.RIGHT ? 1F : -1F;
        float inwards = gesture == Gesture.BURST || gesture == Gesture.VORTEX || gesture == Gesture.DRAW_IN ? Mth.lerp(drawn, 0.12F, -0.26F) : -0.18F;
        float lift = switch (gesture)
        {
            case SKY, RAISED -> 0.3F;
            case CHOKE, SHIELD, WAVE -> 0.14F;
            case PRESS -> -0.05F;
            default -> 0.06F;
        };
        if (gesture == Gesture.WAVE)
            inwards = Mth.lerp(cast.waved(partialTick), -0.62F, 0.08F);
        poseStack.pushPose();
        poseStack.translate(side * (0.64F + inwards * weight), -0.6F - 0.6F * (1F - weight) + lift * weight, -0.72F - (0.28F - 0.4F * drawn) * weight);
        poseStack.mulPose(Axis.YP.rotationDegrees(side * 45F));
        if (gesture == Gesture.BURST || gesture == Gesture.VORTEX)
            poseStack.mulPose(Axis.ZP.rotationDegrees(side * -18F * weight * (1F - drawn)));
        poseStack.translate(side * -1F, 3.6F, 3.5F);
        poseStack.mulPose(Axis.ZP.rotationDegrees(side * 120F));
        poseStack.mulPose(Axis.XP.rotationDegrees(200F));
        poseStack.mulPose(Axis.YP.rotationDegrees(side * -135F));
        poseStack.translate(side * 5.6F, 0F, 0F);
        if (arm == HumanoidArm.RIGHT)
            renderer.renderRightHand(poseStack, buffers, light, player);
        else
            renderer.renderLeftHand(poseStack, buffers, light, player);
        poseStack.popPose();
    }
}
