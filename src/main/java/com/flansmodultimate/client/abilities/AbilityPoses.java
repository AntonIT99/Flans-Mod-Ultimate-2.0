package com.flansmodultimate.client.abilities;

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
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** The arms of whoever uses an ability: on their model for others, and in front of the player's own eyes. Render thread. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilityPoses
{
    private static final float RAISE_TICKS = 1.5F;
    private static final float HOLD_TICKS = 6F;
    private static final float LOWER_TICKS = 6F;

    /** How the arms move. */
    public enum Gesture
    {
        /** The free hand is thrust forward. */
        ONE_HAND,
        /** Both hands are thrust forward, except one that holds something. */
        BOTH_HANDS,
        /** Both arms are flung out to the sides. */
        BURST
    }

    private static final class Cast
    {
        private final Gesture gesture;
        private int age;

        private Cast(Gesture gesture)
        {
            this.gesture = gesture;
        }

        private float weight(float partialTick)
        {
            float time = age + partialTick;
            float raised = Mth.clamp(time / RAISE_TICKS, 0F, 1F);
            float lowered = Mth.clamp((time - RAISE_TICKS - HOLD_TICKS) / LOWER_TICKS, 0F, 1F);
            return raised * (1F - lowered * lowered * (3F - 2F * lowered));
        }
    }

    private static final Map<Integer, Cast> casts = new HashMap<>();

    public static void start(LivingEntity caster, Gesture gesture)
    {
        casts.put(caster.getId(), new Cast(gesture));
    }

    static void tick()
    {
        for (Iterator<Cast> iterator = casts.values().iterator(); iterator.hasNext();)
            if (++iterator.next().age > RAISE_TICKS + HOLD_TICKS + LOWER_TICKS)
                iterator.remove();
    }

    static void reset()
    {
        casts.clear();
    }

    /** Whether the arm takes part: a hand that holds something only does when no other is free. */
    private static boolean usesArm(LivingEntity caster, Gesture gesture, HumanoidArm arm)
    {
        if (gesture == Gesture.BURST)
            return true;
        boolean mainFree = caster.getMainHandItem().isEmpty();
        boolean offFree = caster.getOffhandItem().isEmpty();
        boolean isMain = arm == caster.getMainArm();
        if (gesture == Gesture.BOTH_HANDS && mainFree && offFree)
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

    private static boolean isOwnView(LivingEntity entity)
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
        float weight = cast.weight(ClientPlatform.partialTick());
        for (HumanoidArm arm : HumanoidArm.values())
            if (usesArm(entity, cast.gesture, arm))
                pose(model, arm, cast.gesture, weight);
    }

    private static void pose(HumanoidModel<?> model, HumanoidArm arm, Gesture gesture, float weight)
    {
        boolean right = arm == HumanoidArm.RIGHT;
        float side = right ? 1F : -1F;
        ModelPart part = right ? model.rightArm : model.leftArm;
        if (gesture == Gesture.BURST)
        {
            part.xRot = Mth.lerp(weight, part.xRot, -0.35F);
            part.yRot = Mth.lerp(weight, part.yRot, 0F);
            part.zRot = Mth.lerp(weight, part.zRot, side * 1.45F);
            return;
        }
        part.xRot = Mth.lerp(weight, part.xRot, model.head.xRot - Mth.HALF_PI);
        part.yRot = Mth.lerp(weight, part.yRot, model.head.yRot - side * 0.08F);
        part.zRot = Mth.lerp(weight, part.zRot, 0F);
    }

    /**
     * Draws the player's own casting arms in first person.
     *
     * @return whether this stands in for the empty hand the game would draw
     */
    public static boolean renderFirstPerson(PoseStack poseStack, MultiBufferSource buffers, int light, float partialTick, InteractionHand hand)
    {
        LocalPlayer player = Minecraft.getInstance().player;
        Cast cast = player == null ? null : casts.get(player.getId());
        if (cast == null || player.isInvisible() || player.isScoping())
            return false;
        PlayerRenderer renderer = renderer(player);
        // Drawn along with the main hand, which is there whatever the other one holds.
        if (renderer == null || hand != InteractionHand.MAIN_HAND)
            return false;
        float weight = cast.weight(partialTick);
        for (HumanoidArm arm : HumanoidArm.values())
            if (usesArm(player, cast.gesture, arm))
                renderArm(player, renderer, poseStack, buffers, light, arm, cast.gesture, weight);
        return usesArm(player, cast.gesture, player.getMainArm()) && player.getMainHandItem().isEmpty();
    }

    @Nullable
    private static PlayerRenderer renderer(LocalPlayer player)
    {
        EntityRenderer<?> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player);
        return renderer instanceof PlayerRenderer playerRenderer ? playerRenderer : null;
    }

    /** The empty hand as the game holds it, raised from below and pushed towards the middle of the view. */
    @SuppressWarnings("java:S107") // One argument per part of the render state
    private static void renderArm(LocalPlayer player, PlayerRenderer renderer, PoseStack poseStack, MultiBufferSource buffers, int light, HumanoidArm arm, Gesture gesture, float weight)
    {
        float side = arm == HumanoidArm.RIGHT ? 1F : -1F;
        float inwards = gesture == Gesture.BURST ? 0.12F : -0.18F;
        poseStack.pushPose();
        poseStack.translate(side * (0.64F + inwards * weight), -0.6F - 0.6F * (1F - weight) + 0.06F * weight, -0.72F - 0.28F * weight);
        poseStack.mulPose(Axis.YP.rotationDegrees(side * 45F));
        if (gesture == Gesture.BURST)
            poseStack.mulPose(Axis.ZP.rotationDegrees(side * -18F * weight));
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
