package com.flansmodultimate.client.render.effects;

import com.flansmod.client.model.GunAnimations;
import com.flansmod.client.model.ModelGun;
import com.flansmodultimate.client.ModClient;
import com.flansmodultimate.client.render.CustomRenderType;
import com.flansmodultimate.client.render.WhiteTexture;
import com.flansmodultimate.client.render.light.ColouredLights;
import com.flansmodultimate.client.render.preview.WorldModelPreview;
import com.flansmodultimate.common.types.BladeEffects;
import com.flansmodultimate.platform.client.ClientPlatform;
import com.flansmodultimate.platform.render.ShaderPlatform;
import com.flansmodultimate.platform.render.VertexPlatform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Draws the {@link BladeEffects} of a weapon: the light and the lightning around its blade, the streak behind a swing, and
 * the scaling with which the toggle parts extend. The light is added to what is behind it and has no texture, so it fades out smoothly.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class BladeEffectRenderer
{
    /** Distance from the blade, as a share of the glow's size, and the strength of the light there. */
    private static final float[] GLOW_RADII = {0F, 0.12F, 0.28F, 0.5F, 0.75F, 1F};
    private static final float[] GLOW_STRENGTHS = {0.85F, 0.62F, 0.34F, 0.14F, 0.04F, 0F};
    /** Sides of each rounded end */
    private static final int CAP_SEGMENTS = 8;
    private static final float TRAIL_STRENGTH = 0.7F;
    /** Strength of the trail at the hilt, compared with the tip, which moves faster */
    private static final float TRAIL_BASE_SHARE = 0.25F;
    /** Share of the trail's sections, from the oldest, over which it fades in */
    private static final float TRAIL_TAPER = 0.6F;
    private static final float MILLIS_PER_TICK = 50F;
    private static final float MIN_LENGTH = 1.0E-4F;

    /** Shortens what is drawn next along the blade between these ends, towards the hilt; without them it stays as it is. */
    public static void applyExtension(@Nullable com.flansmod.common.vector.Vector3f base, @Nullable com.flansmod.common.vector.Vector3f tip, float extension, PoseStack poseStack)
    {
        if (extension < 1F && base != null && tip != null)
            VertexPlatform.mulPose(poseStack, extensionMatrix(new Vector3f(base.x, base.y, base.z), new Vector3f(tip.x, tip.y, tip.z), extension));
    }

    /** Scales by the factor along the line from the base to the tip and leaves the base and the directions across the line alone. */
    static Matrix4f extensionMatrix(Vector3f base, Vector3f tip, float factor)
    {
        Vector3f axis = new Vector3f(tip).sub(base);
        if (axis.length() < MIN_LENGTH)
            return new Matrix4f();
        axis.normalize();
        float shrink = factor - 1F;
        Matrix4f scaling = new Matrix4f().m00(1F + shrink * axis.x * axis.x).m01(shrink * axis.x * axis.y).m02(shrink * axis.x * axis.z).m10(shrink * axis.y * axis.x)
            .m11(1F + shrink * axis.y * axis.y).m12(shrink * axis.y * axis.z).m20(shrink * axis.z * axis.x).m21(shrink * axis.z * axis.y).m22(1F + shrink * axis.z * axis.z);
        return new Matrix4f().translation(base).mul(scaling).translate(-base.x, -base.y, -base.z);
    }

    /**
     * Draws the glow, the lightning and the swing trail of each blade in the gun's scaled space.
     *
     * @param context where the weapon is drawn, or null inside another model
     */
    public static void render(ModelGun model, ItemStack stack, GunAnimations animations, @Nullable ItemDisplayContext context, PoseStack poseStack, MultiBufferSource buffers)
    {
        BladeEffects effects = model.getType().getBladeEffects(stack);
        if (!effects.visible() || context == ItemDisplayContext.GUI || ShaderPlatform.isRenderingShadowPass())
            return;

        float extension = animations.getToggleExtension(ClientPlatform.partialTick());
        List<HeldBlades.Ends> blades = HeldBlades.of(model, stack).blades();
        int swung = 0;
        for (HeldBlades.Ends blade : blades)
        {
            // The two main blades leave a trail; the short ones beside them, such as those of a crossguard, are drowned by it.
            BladeTrail history = blade.side() ? null : switch (swung++)
            {
                case 0 -> animations.getBladeTrail();
                case 1 -> animations.getSecondBladeTrail();
                default -> null;
            };
            renderBlade(effects, blade, history, extension, context, poseStack, buffers);
        }
    }

    private static void renderBlade(BladeEffects effects, HeldBlades.Ends blade, @Nullable BladeTrail history, float extension, @Nullable ItemDisplayContext context, PoseStack poseStack,
        MultiBufferSource buffers)
    {
        com.flansmod.common.vector.Vector3f modelBase = blade.base();
        com.flansmod.common.vector.Vector3f modelTip = blade.tip();
        Matrix4f pose = poseStack.last().pose();
        Vector3f base = pose.transformPosition(modelBase.x, modelBase.y, modelBase.z, new Vector3f());
        Vector3f tip = pose.transformPosition(modelTip.x, modelTip.y, modelTip.z, new Vector3f());
        tip.sub(base).mul(extension).add(base);

        boolean perspective = WorldModelPreview.perspectiveProjection(RenderSystem.getProjectionMatrix());
        if (effects.trail().visible() && perspective && history != null)
            renderTrail(effects.trail(), history, context, extension > 0F, base, tip, buffers);
        if (effects.glow().visible() && extension > 0F)
        {
            float modelUnit = (float) Math.cbrt(Math.abs(pose.determinant3x3())) / 16F;
            LivingEntity holder = holder(context);
            float strength = flicker(effects.glow().flicker(), Util.getMillis(), holder == null ? 0 : holder.getId());
            if (perspective && holder != null && !blade.side())
                ColouredLights.addBlade(effects, base, tip, strength, context != null && context.firstPerson());
            renderGlow(effects.glow(), strength, base, tip, effects.glow().size() * blade.width() * effects.width() * modelUnit * Mth.sqrt(Math.min(1F, extension)), perspective, buffers);
        }
        if (effects.lightning().visible() && extension > 0F)
        {
            Vector3f from = new Vector3f(modelBase.x, modelBase.y, modelBase.z);
            Vector3f to = new Vector3f(modelTip.x, modelTip.y, modelTip.z).sub(from).mul(extension).add(from);
            LivingEntity holder = holder(context);
            // The two ends of a staff do not spark alike
            int seed = 31 * (holder == null ? 0 : holder.getId()) + Float.hashCode(to.x + 2F * to.y + 3F * to.z);
            BladeLightning.render(effects.lightning(), from, to, seed, Util.getMillis(), Math.min(1F, extension), perspective, pose, buffers);
        }
    }

    /** Share of the light left at this time: an uneven quick tremble, different for every holder. */
    static float flicker(float amount, long millis, int seed)
    {
        double time = millis / 1000D + (seed & 1023);
        double wave = 0.5D + 0.22D * Math.sin(time * 47D) + 0.16D * Math.sin(time * 83.7D + 1.3D) + 0.12D * Math.sin(time * 17.3D + 2.1D);
        return (float) (1D - amount * Mth.clamp(wave, 0D, 1D));
    }

    /** A capsule around the blade in the plane that faces the camera, which is at the origin of every pose stack with perspective. */
    private static void renderGlow(BladeEffects.Glow glow, float strength, Vector3f base, Vector3f tip, float size, boolean perspective, MultiBufferSource buffers)
    {
        Vector3f axis = new Vector3f(tip).sub(base);
        Vector3f baseView = perspective ? new Vector3f(base).negate() : new Vector3f(0F, 0F, 1F);
        Vector3f tipView = perspective ? new Vector3f(tip).negate() : new Vector3f(0F, 0F, 1F);
        if (size <= 0F || baseView.length() < MIN_LENGTH || tipView.length() < MIN_LENGTH)
            return;
        baseView.normalize();
        tipView.normalize();
        Vector3f side = new Vector3f(axis).cross(baseView);
        if (side.length() < MIN_LENGTH * Math.max(MIN_LENGTH, axis.length()))
            side = new Vector3f(baseView).cross(Math.abs(baseView.y) < 0.9F ? new Vector3f(0F, 1F, 0F) : new Vector3f(1F, 0F, 0F));
        side.normalize();
        Vector3f baseAlong = new Vector3f(baseView).cross(side).normalize();
        Vector3f tipAlong = new Vector3f(tipView).cross(side).normalize();

        VertexConsumer consumer = buffers.getBuffer(CustomRenderType.entityEmissiveAdditiveNoDepthWrite(WhiteTexture.get()));
        // Around the tip from one side to the other, then around the base back to the start
        int corners = 2 * (CAP_SEGMENTS + 1);
        Vector3f[] centres = new Vector3f[corners];
        Vector3f[] directions = new Vector3f[corners];
        for (int i = 0; i <= CAP_SEGMENTS; i++)
        {
            float angle = Mth.PI * i / CAP_SEGMENTS;
            centres[i] = tip;
            directions[i] = new Vector3f(side).mul(Mth.cos(angle)).add(new Vector3f(tipAlong).mul(Mth.sin(angle)));
            centres[CAP_SEGMENTS + 1 + i] = base;
            directions[CAP_SEGMENTS + 1 + i] = new Vector3f(side).mul(-Mth.cos(angle)).add(new Vector3f(baseAlong).mul(-Mth.sin(angle)));
        }
        for (int ring = 0; ring + 1 < GLOW_RADII.length; ring++)
        {
            float inner = GLOW_RADII[ring] * size;
            float outer = GLOW_RADII[ring + 1] * size;
            float innerStrength = GLOW_STRENGTHS[ring] * strength;
            float outerStrength = GLOW_STRENGTHS[ring + 1] * strength;
            for (int i = 0; i < corners; i++)
            {
                int next = (i + 1) % corners;
                vertex(consumer, centres[i], directions[i], inner, glow.red(), glow.green(), glow.blue(), innerStrength);
                vertex(consumer, centres[i], directions[i], outer, glow.red(), glow.green(), glow.blue(), outerStrength);
                vertex(consumer, centres[next], directions[next], outer, glow.red(), glow.green(), glow.blue(), outerStrength);
                vertex(consumer, centres[next], directions[next], inner, glow.red(), glow.green(), glow.blue(), innerStrength);
            }
        }
    }

    private static void renderTrail(BladeEffects.Trail trail, BladeTrail history, @Nullable ItemDisplayContext context, boolean lit, Vector3f base, Vector3f tip, MultiBufferSource buffers)
    {
        boolean firstPerson = context != null && context.firstPerson();
        boolean thirdPerson = context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
        LivingEntity holder = holder(context);
        if (!firstPerson && !thirdPerson || holder == null)
            return;

        // A trail stays where it was: in the world for others, in front of the eyes for the player's own view
        Matrix3f toSpace = firstPerson ? new Matrix3f(RenderSystem.getModelViewMatrix()) : VertexPlatform.poseToWorld();
        Vec3 origin = firstPerson ? Vec3.ZERO : Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        boolean leftHand = context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        long now = Util.getMillis();
        long duration = (long) (trail.ticks() * MILLIS_PER_TICK);
        history.track(now, toSpace(base, toSpace, origin), toSpace(tip, toSpace, origin), lit && isSwinging(holder, leftHand), firstPerson, duration);

        List<BladeTrail.Section> sections = history.sections(now, duration);
        if (sections.isEmpty())
            return;
        Matrix3f toPose = toSpace.invert(new Matrix3f());
        VertexConsumer consumer = buffers.getBuffer(CustomRenderType.entityEmissiveAdditiveNoDepthWrite(WhiteTexture.get()));
        for (int i = 0; i + 1 < sections.size(); i++)
        {
            BladeTrail.Section older = sections.get(i);
            BladeTrail.Section newer = sections.get(i + 1);
            float olderStrength = trailStrength(older.age(), i, sections.size());
            float newerStrength = trailStrength(newer.age(), i + 1, sections.size());
            trailVertex(consumer, trail, toPose(older.base(), toPose, origin), olderStrength * TRAIL_BASE_SHARE);
            trailVertex(consumer, trail, toPose(older.tip(), toPose, origin), olderStrength);
            trailVertex(consumer, trail, toPose(newer.tip(), toPose, origin), newerStrength);
            trailVertex(consumer, trail, toPose(newer.base(), toPose, origin), newerStrength * TRAIL_BASE_SHARE);
        }
    }

    @Nullable
    private static LivingEntity holder(@Nullable ItemDisplayContext context)
    {
        return context != null && context.firstPerson() ? Minecraft.getInstance().player : ModClient.entityRenderContext.get();
    }

    /** Whether the weapon in this arm is being swung, by a vanilla attack or a custom melee swing. */
    private static boolean isSwinging(LivingEntity holder, boolean leftHand)
    {
        InteractionHand hand = (holder.getMainArm() == HumanoidArm.LEFT) == leftHand ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        if (ModClient.getGunAnimations(holder, hand).getMeleeAnimationProgress() > 0)
            return true;
        InteractionHand swingingHand = holder.swingingArm == null ? InteractionHand.MAIN_HAND : holder.swingingArm;
        return swingingHand == hand && holder.getAttackAnim(ClientPlatform.partialTick()) > 0F;
    }

    private static Vec3 toSpace(Vector3f point, Matrix3f rotation, Vec3 origin)
    {
        Vector3f rotated = rotation.transform(point, new Vector3f());
        return origin.add(rotated.x, rotated.y, rotated.z);
    }

    private static Vector3f toPose(Vec3 point, Matrix3f rotation, Vec3 origin)
    {
        return rotation.transform(new Vector3f((float) (point.x - origin.x), (float) (point.y - origin.y), (float) (point.z - origin.z)));
    }

    /** Fades with age, and towards the oldest section too, so that a swing which has just begun does not trail a hard edge. */
    static float trailStrength(float age, int section, int sectionCount)
    {
        float left = 1F - age;
        float taper = Mth.clamp((float) section / Math.max(1, sectionCount - 1) / TRAIL_TAPER, 0F, 1F);
        return TRAIL_STRENGTH * left * left * taper;
    }

    private static void trailVertex(VertexConsumer consumer, BladeEffects.Trail trail, Vector3f point, float strength)
    {
        vertex(consumer, point, point, 0F, trail.red(), trail.green(), trail.blue(), strength);
    }

    /** Fades the colour and not the opacity, because the shaders leave out every pixel below a tenth of it, which would cut the light off. */
    // One argument per vertex attribute
    @SuppressWarnings("java:S107")
    static void vertex(VertexConsumer consumer, Vector3f centre, Vector3f direction, float distance, float red, float green, float blue, float strength)
    {
        VertexPlatform.vertex(consumer, centre.x + direction.x * distance, centre.y + direction.y * distance, centre.z + direction.z * distance, red * strength, green * strength, blue * strength, 1F, 0.5F, 0.5F,
            OverlayTexture.NO_OVERLAY, LightTexture.FULL_BRIGHT, 0F, 1F, 0F);
    }
}
