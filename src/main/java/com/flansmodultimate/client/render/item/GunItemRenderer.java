package com.flansmodultimate.client.render.item;

import com.flansmod.client.model.*;
import com.flansmod.client.tmt.ModelRendererTurbo;
import com.flansmod.common.vector.Vector3f;
import com.flansmodultimate.client.ModClient;
import com.flansmodultimate.client.debug.AimOffsetDebugCommand;
import com.flansmodultimate.client.debug.ThirdPersonOffsetDebugCommand;
import com.flansmodultimate.client.model.ModelBase;
import com.flansmodultimate.client.model.ModelCache;
import com.flansmodultimate.client.model.SpeciesModels;
import com.flansmodultimate.client.particle.WeaponShotEffects;
import com.flansmodultimate.client.render.EnumRenderPass;
import com.flansmodultimate.client.render.PoseScaling;
import com.flansmodultimate.client.render.effects.BladeEffectRenderer;
import com.flansmodultimate.client.render.effects.FirstPersonGunEffects;
import com.flansmodultimate.client.render.effects.HeldBlades;
import com.flansmodultimate.client.render.effects.MuzzleFlashRenderer;
import com.flansmodultimate.client.render.effects.RenderedMuzzles;
import com.flansmodultimate.client.render.gpu.GpuModelCache;
import com.flansmodultimate.common.entity.ProneSupport;
import com.flansmodultimate.common.guns.*;
import com.flansmodultimate.common.item.BulletItem;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.item.ShootableItem;
import com.flansmodultimate.common.species.Species;
import com.flansmodultimate.common.types.*;
import com.flansmodultimate.common.types.keyframe.EnumKeyframeBone;
import com.flansmodultimate.common.types.keyframe.GunKeyframeConfig;
import com.flansmodultimate.common.types.keyframe.KeyframeAnimation;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.platform.client.ClientPlatform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Objects;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class GunItemRenderer
{
    private static final Vector3f VEC3_ZERO = new Vector3f(0F, 0F, 0F);
    private static final Vector3f VEC3_SWITCH_POS1 = new Vector3f(0, -0.4f, 0);
    private static final Vector3f VEC3_SWITCH_POS2 = new Vector3f(0, 0, 0);
    private static final Vector3f VEC3_SWITCH_START_ANGLES = new Vector3f(90, 30, -40);
    private static final Vector3f VEC3_SWITCH_END_ANGLES = new Vector3f(0, 0, 0);
    private static final Vector3f VEC3_SPRINT_DEFAULT_TRANSLATE = new Vector3f(0, 0F, -0.2F);
    private static final Vector3f VEC3_SPRINT_DEFAULT_ROTATION = new Vector3f(-15F, 45F, -10F);
    /** Default first-person guard: how far the grip moves up and towards the middle of the view, in the units of the held frame, and the tilt in degrees */
    private static final float FIRST_PERSON_GUARD_RAISE = 0.3F;
    private static final float FIRST_PERSON_GUARD_INWARD = 0.47F;
    private static final float FIRST_PERSON_GUARD_TILT = 65F;
    private static final float FIRST_PERSON_GUN_FRAME_GUARD_TILT = 35F;
    private static final Vector3f VEC3_LOOK_IDLE_POS = new Vector3f(0.0f, 0.0f, 0.0f);
    private static final Vector3f VEC3_LOOK1_POS = new Vector3f(0.25f, 0.25f, 0.0f);
    private static final Vector3f VEC3_LOOK2_POS = new Vector3f(0.25f, 0.25f, -0.5f);
    private static final Vector3f VEC3_LOOK_IDLE_ANGLES = new Vector3f(0.0f, 0.0f, 0.0f);
    private static final Vector3f VEC3_LOOK1_ANGLES = new Vector3f(0.0f, 70.0f, 0.0f);
    private static final Vector3f VEC3_LOOK2_ANGLES = new Vector3f(0.0f, -60.0f, 60.0f);

    public static void renderItem(ItemStack stack, ItemDisplayContext context, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay)
    {
        if (stack.getItem() instanceof GunItem gunItem && gunItem.useCustomRenderer(context))
        {
            if (ModelCache.getOrLoadTypeModel(gunItem.getConfigType()) instanceof ModelGun modelGun)
            {
                GunItemRenderer.renderItem(modelGun, stack, context, poseStack, buffer, packedLight, packedOverlay);
                return;
            }
            if (DeployableGunItemRenderer.renderItem(gunItem.getConfigType(), context, poseStack, buffer, packedLight, packedOverlay))
                return;
        }

        ICustomItemRenderer.renderItemFallback(stack, context, poseStack, buffer, packedLight, packedOverlay);
    }

    public static void renderItem(ModelGun model, ItemStack stack, ItemDisplayContext ctx, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay)
    {
        poseStack.pushPose();
        GunAnimations animations = ModClient.getGunAnimations(ctx);
        model.setReloadRotate(0F);
        if (model.isBow())
            updateDraw(animations, stack, ctx);
        if (model.hasBipod())
            updateBipod(animations, model, ctx);

        if (shouldRenderGun(model, ctx, stack))
        {
            switch (ctx)
            {
                case FIRST_PERSON_LEFT_HAND, FIRST_PERSON_RIGHT_HAND -> applyFirstPersonAdjustments(model, animations, stack, poseStack, ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND);
                case THIRD_PERSON_LEFT_HAND, THIRD_PERSON_RIGHT_HAND -> applyThirdPersonAdjustments(model, animations, stack, poseStack, ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND);
                case FIXED -> applyFixedEntityAdjustments(model, poseStack);
                case GROUND -> applyGroundAdjustments(model, poseStack);
                default -> {
                    // no-op
                }
            }
            if ((ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND) && model.getType().isMirrorInLeftHand())
                // Legacy gun models point along X; Z is their side axis.
                PoseScaling.scale(poseStack, 1F, 1F, -1F);
            renderGunContents(model, stack, animations, ctx, poseStack, buffer, packedLight, packedOverlay);
        }
        poseStack.popPose();
    }

    /**
     * Render a gun inside another model's transform hierarchy. Unlike normal
     * item rendering, this deliberately applies no player, GUI or dropped-item
     * transform, while retaining paintjobs, attachments and animated model parts.
     */
    public static void renderEmbedded(ModelGun model, ItemStack stack, GunAnimations animations, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay)
    {
        if (model == null || stack.isEmpty() || !(stack.getItem() instanceof GunItem))
            return;

        poseStack.pushPose();
        model.setReloadRotate(0F);
        renderGunContents(model, stack, animations == null ? new GunAnimations() : animations, null, poseStack, buffer, packedLight, packedOverlay);
        poseStack.popPose();
    }

    private static void renderGunContents(ModelGun model, ItemStack stack, GunAnimations animations, @Nullable ItemDisplayContext ctx, PoseStack poseStack, MultiBufferSource buffer, int packedLight,
        int packedOverlay)
    {
        int color = model.getType().getColour();
        float red = (color >> 16 & 255) / 255F;
        float green = (color >> 8 & 255) / 255F;
        float blue = (color & 255) / 255F;
        float modelScale = model.getType().getModelScale();
        ResourceLocation gunTexture = model.getType().getPaintjob(stack).getTexture();

        animations.followToggle(model.getType(), model.getType().isToggledOn(stack));
        final int numRounds = countRoundsInGun(stack);
        if (model.isSlideLockOnEmpty())
        {
            if (numRounds == 0)
                animations.onGunEmpty(true);
            else if (!animations.isReloading())
                animations.onGunEmpty(false);
        }

        boolean firstPerson = ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND || ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND;
        boolean firstPersonRight = ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND;
        // Keyframe animations play in first person only, like in Tyrants and Plebeians
        GunKeyframeAnimator.Frame keyframes = firstPerson ? GunKeyframeAnimator.frame(model, animations, stack, ClientPlatform.partialTick()) : null;
        poseStack.pushPose();
        if (firstPerson)
        {
            applyFirstPersonRecoil(model, animations, stack, firstPersonRight, poseStack);

            if (firstPersonRight)
                renderFirstPersonArm(model, animations, keyframes, poseStack, buffer, packedLight);

            // This allows you to offset your gun with a sight attached to properly align the aiming reticle
            AttachmentType scopeAttachment = model.getType().getScope(stack);
            if (model.getGunOffset() != 0 && isScopeGun(!firstPersonRight) && ModClient.getZoomProgress() >= 0.5F && scopeAttachment != null
                && ModelCache.getOrLoadTypeModel(scopeAttachment) instanceof ModelAttachment scopeModel)
            {
                poseStack.translate(0F, -scopeModel.getRenderOffset() + model.getGunOffset() / 16F, 0F);
            }
        }
        poseStack.pushPose();
        poseStack.scale(modelScale, modelScale, modelScale);
        boolean translucent = ModClientConfig.get().useTranslucentRendering(model.getType());
        boolean cull = useCulling(model.getType(), poseStack);
        var renderPasses = ModelCache.getRenderPasses(model);
        for (int passIndex = 0; passIndex < renderPasses.size(); passIndex++)
        {
            EnumRenderPass renderPass = renderPasses.get(passIndex);
            var consumer = GpuModelCache.begin(buffer, renderPass, gunTexture, translucent, cull, ctx != ItemDisplayContext.GUI && !stack.hasFoil());
            try
            {
                renderGunAndComponents(model, stack, animations, keyframes, numRounds, poseStack, consumer, packedLight, packedOverlay, red, green, blue, 1F, 1F, renderPass);
            }
            finally
            {
                GpuModelCache.end(consumer);
            }
        }
        WeaponPartRenderer.render(model, stack, animations, ctx != ItemDisplayContext.GUI && !stack.hasFoil(), poseStack, buffer, packedLight, packedOverlay);
        renderScaledEffects(model, stack, animations, keyframes, numRounds, ctx, poseStack, buffer, packedLight, packedOverlay);
        poseStack.popPose();

        // Attachments apply the gun's model scale themselves, but must still follow the recoil and sight offset
        renderUnscaledEffects(model, stack, animations, keyframes, numRounds, firstPerson, gunTexture, poseStack, buffer, packedLight, packedOverlay);
        poseStack.popPose();
        renderChamberSmoke(model, stack, animations, firstPerson, poseStack, buffer, packedLight);

        renderFlash(model, stack, animations, ctx, poseStack, buffer, packedOverlay);
    }

    /** Arm, attachment ammo, blade effects, muzzle smoke and casing ejection, drawn in the gun's scaled space. */
    @SuppressWarnings("java:S107") // Matches the other render helpers, which pass the render state explicitly
    private static void renderScaledEffects(ModelGun model, ItemStack stack, GunAnimations animations, @Nullable GunKeyframeAnimator.Frame keyframes, int numRounds,
        @Nullable ItemDisplayContext ctx, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay)
    {
        boolean firstPerson = ctx != null && ctx.firstPerson();
        if (ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND)
            renderAnimArm(model, animations, keyframes, poseStack, buffer, packedLight);
        renderAttachmentAmmo(model, stack, animations, numRounds, poseStack, buffer, packedLight, packedOverlay);
        BladeEffectRenderer.render(model, stack, animations, ctx, poseStack, buffer);
        renderMuzzleSmoke(model, stack, animations, firstPerson, poseStack, buffer, packedLight);
        if (!firstPerson || !model.isFancyCasings())
            renderCasingEjection(model, animations, poseStack, buffer, packedLight, packedOverlay);
    }

    /** Custom attachments and fancy casings, drawn outside the gun's scaled space. */
    @SuppressWarnings("java:S107") // Matches the other render helpers, which pass the render state explicitly
    private static void renderUnscaledEffects(ModelGun model, ItemStack stack, GunAnimations animations, @Nullable GunKeyframeAnimator.Frame keyframes, int numRounds, boolean firstPerson,
        ResourceLocation gunTexture, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay)
    {
        renderCustomAttachments(model, stack, animations, keyframes, poseStack, buffer, packedLight, packedOverlay);
        if (firstPerson && model.isFancyCasings())
            renderFancyCasings(model, stack, animations, numRounds, gunTexture, poseStack, buffer, packedLight);
    }

    /** Tyrants and Plebeians muzzle smoke: a puff per shot that stays on the muzzle, in the gun's scaled space (first person only). */
    private static void renderMuzzleSmoke(ModelGun model, ItemStack stack, GunAnimations animations, boolean firstPerson, PoseStack poseStack, MultiBufferSource buffer, int packedLight)
    {
        if (!firstPerson || model.getType().getSecondaryFire(stack))
            return;
        if (animations.consumeMuzzleSmoke())
        {
            AttachmentType barrel = model.getType().getBarrel(stack);
            ModelAttachment barrelModel = barrel != null && ModelCache.getOrLoadTypeModel(barrel) instanceof ModelAttachment attachment ? attachment : null;
            FirstPersonGunEffects.spawnMuzzleSmoke(model, animations, MuzzleFlashRenderer.muzzlePosition(model, barrelModel, StringUtils.isNotBlank(model.getType().getFlashModelClassName())));
        }
        if (model.isHasSmoke())
            FirstPersonGunEffects.renderMuzzleSmoke(animations, poseStack, buffer, packedLight);
    }

    /** Tyrants and Plebeians chamber smoke: puffs that drift away from the chamber after each shot (first person only). */
    private static void renderChamberSmoke(ModelGun model, ItemStack stack, GunAnimations animations, boolean firstPerson, PoseStack poseStack, MultiBufferSource buffer, int packedLight)
    {
        if (!firstPerson)
            return;
        if (animations.consumeChamberSmoke() && !model.getType().getSecondaryFire(stack))
            FirstPersonGunEffects.spawnChamberSmoke(model);
        if (model.isHasChamberSmoke() && !model.getType().getSecondaryFire(stack))
            FirstPersonGunEffects.renderDetachedSmoke(poseStack, buffer, packedLight);
    }

    /** Tyrants and Plebeians {@code fancyCasings}: casings, and the en-bloc clip with the last round, thrown with simple physics. */
    @SuppressWarnings("java:S107") // Matches the other render helpers, which pass the render state explicitly
    private static void renderFancyCasings(ModelGun model, ItemStack stack, GunAnimations animations, int numRounds, ResourceLocation gunTexture, PoseStack poseStack, MultiBufferSource buffer,
        int packedLight)
    {
        if (animations.consumeCasing() && ModClientConfig.get().showCasingEjections && model.getType().isEjectCasings() && !model.getType().getSecondaryFire(stack))
            FirstPersonGunEffects.spawnCasing(model, animations, numRounds, gunTexture);
        FirstPersonGunEffects.renderCasings(poseStack, buffer, packedLight);
    }

    private static boolean shouldRenderGun(ModelGun model, ItemDisplayContext itemDisplayContext, ItemStack item)
    {
        if (itemDisplayContext.firstPerson())
            return !(isScopeGun(itemDisplayContext == ItemDisplayContext.FIRST_PERSON_LEFT_HAND) && ModClient.getZoomProgress() > 0.9F && model.getType().getCurrentScope(item).hasZoomOverlay()
                && !model.isStillRenderGunWhenScopedOverlay());
        return true;
    }

    /** Whether the first-person gun in this arm is the one being looked down, which alone moves to the sights. */
    private static boolean isScopeGun(boolean leftHand)
    {
        return ModClient.isScopeArm(leftHand ? HumanoidArm.LEFT : HumanoidArm.RIGHT);
    }

    /** A reflected pose reverses face winding, so its model parts need two-sided rendering. */
    static boolean useCulling(InfoType type, PoseStack poseStack)
    {
        return ModClientConfig.get().useCullingRendering(type) && poseStack.last().pose().determinant() > 0F;
    }

    private static boolean shouldRenderAmmo(GunAnimations animations, EnumAnimationType anim, int numRounds)
    {
        return numRounds != 0 || animations.isReloading() || (anim != EnumAnimationType.END_LOADED && anim != EnumAnimationType.CROSSBOW && anim != EnumAnimationType.BACK_LOADED);
    }

    private static void applyFixedEntityAdjustments(ModelGun model, PoseStack poseStack)
    {
        boolean facingOut = model.isFacingOutOfFrame();
        // Guns point sideways and are moved along their barrel to be centred
        poseStack.translate((facingOut ? 0F : 0.2F) + model.getItemFrameOffset().x, -0.2F + model.getItemFrameOffset().y, model.getItemFrameOffset().z);
        poseStack.mulPose(Axis.YP.rotationDegrees(facingOut ? 90F : 180F));
    }

    private static void applyGroundAdjustments(ModelGun model, PoseStack poseStack)
    {
        if (model.isBow())
            BowHeldFrames.ground(poseStack);
        else if (isGripHeld(model))
            GripHeldFrames.ground(poseStack);
        else
            poseStack.translate(model.getItemFrameOffset().x, model.getItemFrameOffset().y, model.getItemFrameOffset().z);
    }

    /** Whether this is a blade or spear modelled about its grip, rather than a gun. */
    private static boolean isGripHeld(ModelGun model)
    {
        return model.getTipHeight() > 0F;
    }

    private static boolean isStandard(ModelGun model)
    {
        return model.getStandardLift() > 0F;
    }

    @Nullable
    private static LivingEntity holder(boolean firstPerson)
    {
        return firstPerson ? Minecraft.getInstance().player : ModClient.entityRenderContext.get();
    }

    /** The hand a context shows, which is the off hand on the side opposite the holder's main arm. */
    private static InteractionHand hand(LivingEntity holder, boolean leftHand)
    {
        return (holder.getMainArm() == HumanoidArm.LEFT) == leftHand ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
    }

    /** Lets a held bow follow its holder's draw. */
    private static void updateDraw(GunAnimations animations, ItemStack stack, ItemDisplayContext ctx)
    {
        boolean leftHand = ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        boolean held = leftHand || ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND || ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
        LivingEntity holder = held ? holder(ctx.firstPerson()) : null;
        if (holder == null || !(stack.getItem() instanceof GunItem))
            return;
        InteractionHand hand = hand(holder, leftHand);
        float partialTick = ClientPlatform.partialTick();
        boolean drawing = BowDraw.drawingHand(holder) == hand;
        animations.updateDraw(drawing ? BowDraw.power(holder, hand, partialTick) : -1F, holder.getTicksUsingItem() + partialTick, holder.level().getGameTime() + (double) partialTick);
    }

    /** Lets the bipod of a held gun unfold while its holder crouches or lies prone. It stays folded everywhere else. */
    private static void updateBipod(GunAnimations animations, ModelGun model, ItemDisplayContext ctx)
    {
        boolean held = switch (ctx)
        {
            case FIRST_PERSON_LEFT_HAND, FIRST_PERSON_RIGHT_HAND, THIRD_PERSON_LEFT_HAND, THIRD_PERSON_RIGHT_HAND -> true;
            default -> false;
        };
        LivingEntity holder = held ? holder(ctx.firstPerson()) : null;
        animations.followBipod(model.getType(), holder != null && ProneSupport.isBraced(holder));
    }

    private static boolean isArmRaised(boolean leftHand)
    {
        LivingEntity holder = holder(false);
        if (holder == null)
            return false;
        GunArmPoses.Arm arm = GunArmPoses.resolve(holder).get(hand(holder, leftHand));
        return arm != GunArmPoses.Arm.NONE && arm != GunArmPoses.Arm.RELAXED;
    }

    private static boolean isChargingThrow(ItemStack stack, boolean firstPerson)
    {
        LivingEntity holder = holder(firstPerson);
        return holder != null && stack.getItem() instanceof GunItem gunItem && gunItem.isChargingThrow(holder, stack);
    }

    private static void applyThirdPersonAdjustments(ModelGun model, GunAnimations animations, ItemStack stack, PoseStack poseStack, boolean leftHand)
    {
        LegacyHeldItemFrames.beginHand(poseStack, leftHand);
        if (model.isBow())
        {
            BowHeldFrames.thirdPerson(poseStack, isArmRaised(leftHand));
            LegacyHeldItemFrames.endHand(poseStack, leftHand);
            return;
        }
        Matrix4f hand = new Matrix4f(poseStack.last().pose());
        LegacyHeldItemFrames.thirdPerson(poseStack);

        // 1.7.10 RenderGun third-person placement
        poseStack.mulPose(Axis.ZP.rotationDegrees(35F));
        poseStack.mulPose(Axis.YP.rotationDegrees(-5F));
        poseStack.translate(0.75F, -0.22F, -0.08F);
        PoseScaling.scale(poseStack, 1F, 1F, -1F);
        Vector3f thirdPersonOffset = ThirdPersonOffsetDebugCommand.resolve(model);
        poseStack.translate(thirdPersonOffset.x, thirdPersonOffset.y, thirdPersonOffset.z);

        if (ModClientConfig.get().enableGunAnimationsInThirdPerson)
        {
            renderMeleeMovement(model.getType(), animations, poseStack);
            renderBlockStance(model.getType(), animations, poseStack);
            renderSpinningCocking(model, animations, poseStack);
            if (animations.isReloading())
            {
                PoseStack reload = new PoseStack();
                renderReloadMovement(model, animations, stack, reload);
                LegacyHeldItemFrames.turnInHand(poseStack, hand, reload.last().pose());
            }
        }
        if (isStandard(model))
            GripHeldFrames.carryStandard(poseStack, model.getStandardLift());
        else if (isGripHeld(model))
            GripHeldFrames.leanThirdPerson(poseStack, isChargingThrow(stack, false));
        LegacyHeldItemFrames.endHand(poseStack, leftHand);
    }

    private static void applyFirstPersonAdjustments(ModelGun model, GunAnimations animations, ItemStack stack, PoseStack poseStack, boolean leftHand)
    {
        boolean gripHeld = isGripHeld(model);
        // A blade or spear has no sights to look down
        boolean scopeGun = !gripHeld && !model.isBow() && isScopeGun(leftHand);
        float zoomProgress = scopeGun ? ModClient.getZoomProgress() : 0F;
        float aimProgress = scopeGun ? ModClient.getLastZoomProgress() + (ModClient.getZoomProgress() - ModClient.getLastZoomProgress()) * ClientPlatform.partialTick() : 0F;
        // Like 1.7.10, the multiplier scales only the aiming movement, so a value below one stops short of the sights
        float adsSwitch = aimProgress * model.getAdsEffectMultiplier();
        boolean crouching = zoomProgress + 0.1F > 0.9F && Minecraft.getInstance().player != null && Minecraft.getInstance().player.isCrouching() && !animations.isReloading();
        boolean sprinting = zoomProgress + 0.1F < 0.2F && Minecraft.getInstance().player != null && Minecraft.getInstance().player.isSprinting() && !animations.isReloading() && model.isFancyStance();

        // The left gun mirrors the right one, which also brings its sights to the center while aiming
        LegacyHeldItemFrames.beginHand(poseStack, leftHand);
        EnumGunFirstPersonFrame frame = AimOffsetDebugCommand.resolveFrame();
        if (model.isBow())
        {
            BowHeldFrames.firstPerson(poseStack, animations.getBowRaised());
        }
        else if (gripHeld)
        {
            GripHeldFrames.firstPerson(poseStack);
        }
        else if (frame == EnumGunFirstPersonFrame.FLANS_TAP)
        {
            // Tyrants and Plebeians (Labjac fork) RenderGun frame (1.7.10 base, retuned)
            LegacyHeldItemFrames.firstPerson(poseStack);
            poseStack.mulPose(Axis.ZP.rotationDegrees(25F - 5F * adsSwitch));
            poseStack.mulPose(Axis.XP.rotationDegrees(-5F));
            poseStack.mulPose(Axis.XP.rotationDegrees(5F));
            poseStack.mulPose(Axis.YP.rotationDegrees(-5F));
            poseStack.translate(0F, -0.03F * adsSwitch, 0F);
            poseStack.translate(0.15F + model.getOffsetX(), 0.2F + model.getOffsetY() + (0.205F - model.getOffsetY()) * adsSwitch, -0.8F + model.getOffsetZ() - (0.205F + model.getOffsetZ()) * adsSwitch);
            poseStack.mulPose(Axis.ZP.rotationDegrees(4.5F * adsSwitch));
            poseStack.translate(model.getCrouchZoom() * adsSwitch, -0.03F * adsSwitch, 0F);
            if (model.getType().hasZoomOverlay() && !model.isStillRenderGunWhenScopedOverlay())
                poseStack.translate(-0.35F * adsSwitch, -0.05F * adsSwitch, 0F);
        }
        else if (frame == EnumGunFirstPersonFrame.FLANS_1122)
        {
            // Flan's Mod 1.12.2 RenderGun first-person frame (no Forge 1.5x equipped-item frame)
            poseStack.mulPose(Axis.YP.rotationDegrees(45F));
            poseStack.scale(0.4F, 0.4F, 0.4F);
            poseStack.mulPose(Axis.YP.rotationDegrees(45F));
            poseStack.mulPose(Axis.ZP.rotationDegrees(-5F * adsSwitch));
            poseStack.translate(-1F, 0.675F + 0.180F * adsSwitch, -1F - 0.395F * adsSwitch);
            if (model.getType().hasZoomOverlay() && !model.isStillRenderGunWhenScopedOverlay())
                poseStack.translate(-0.7F * adsSwitch, -0.12F * adsSwitch, -0.05F * adsSwitch);
            poseStack.mulPose(Axis.ZP.rotationDegrees(4.5F * adsSwitch));
            poseStack.translate(crouching ? model.getCrouchZoom() : 0F, -0.03F * adsSwitch, 0F);
        }
        else
        {
            LegacyHeldItemFrames.firstPerson(poseStack);

            // 1.7.10 RenderGun resting and aiming movement
            poseStack.mulPose(Axis.ZP.rotationDegrees(25F - 5F * adsSwitch));
            poseStack.mulPose(Axis.YP.rotationDegrees(-5F));
            poseStack.translate(0.15F, 0.2F + 0.175F * adsSwitch, -0.6F - 0.405F * adsSwitch);
            if (model.getType().hasZoomOverlay() && !model.isStillRenderGunWhenScopedOverlay())
                poseStack.translate(-0.3F * adsSwitch, 0F, 0F);
            poseStack.mulPose(Axis.ZP.rotationDegrees(4.5F * adsSwitch));
            poseStack.translate(crouching ? model.getCrouchZoom() : 0F, -0.03F * adsSwitch, 0F);
        }

        // Tyrants and Plebeians model aiming corrections, zero for every other pack
        poseStack.translate(model.getZoomModifier() * adsSwitch, model.getZoomOffsetY() * adsSwitch, model.getZoomOffsetZ() * adsSwitch);

        // Keep sights authored for another placement centred sideways while aiming
        poseStack.translate(0F, 0F, frame.aimZCorrectionFrom(AimOffsetDebugCommand.authoredFrame(model)) * adsSwitch);

        Vector3f aimOffset = AimOffsetDebugCommand.resolve(model);
        float aimOffsetScale = aimProgress * model.getType().getModelScale() / 16F;
        poseStack.translate(aimOffset.x * aimOffsetScale, aimOffset.y * aimOffsetScale, aimOffset.z * aimOffsetScale);

        com.flansmod.common.vector.Vector3f sightOffset = model.getType().getIronSightOffset();
        poseStack.translate(sightOffset.x, sightOffset.y, sightOffset.z);
        poseStack.mulPose(Axis.ZP.rotationDegrees(model.getType().getIronSightPitch() * aimProgress));

        GunKeyframeConfig keyframes = model.getType().getKeyframes();
        // A keyframe draw animation replaces the legacy weapon switch movement
        if (!keyframes.isEnabled() || !GunKeyframeAnimator.isSwitching(keyframes, animations))
            renderWeaponSwitchMovement(animations, poseStack);
        // A keyframe secondary-mode switch replaces the legacy dip
        if (model.getType().isSecondarySwitchMovement() && !(keyframes.isEnabled() && GunKeyframeAnimator.isSecondarySwitching(model, animations, stack)))
        {
            float movement = GunHandlingTiming.switchMovement(animations.getSecondarySwitchRemaining(), animations.getSecondarySwitchLength(), ClientPlatform.partialTick());
            poseStack.translate(0D, -0.1D * movement, 0D);
            poseStack.mulPose(Axis.XP.rotationDegrees(12F * movement));
        }
        renderSprintingMovement(model, animations, sprinting, poseStack);
        renderMeleeMovement(model.getType(), animations, poseStack);
        renderFirstPersonGuard(model.getType(), animations, gripHeld, poseStack);
        renderLookAtGunMovement(animations, poseStack);
        renderSpinningCocking(model, animations, poseStack);
        if (keyframes.isEnabled())
        {
            // Keyframe draw and reload animations replace the legacy reload movement
            GunKeyframeAnimator.Playback playback = GunKeyframeAnimator.playback(keyframes, model, animations, stack, ClientPlatform.partialTick());
            if (playback != null)
                GunKeyframeAnimator.applyGun(poseStack, playback, model.getType().getModelScale());
        }
        else
        {
            renderReloadMovement(model, animations, stack, poseStack);
        }
        if (gripHeld)
            GripHeldFrames.leanFirstPerson(poseStack, HeldBlades.of(model, stack).tipHeight(), isChargingThrow(stack, true));
        LegacyHeldItemFrames.endHand(poseStack, leftHand);
    }

    private static void renderWeaponSwitchMovement(GunAnimations animations, PoseStack poseStack)
    {
        if (animations.getSwitchAnimationProgress() <= 0F || animations.getSwitchAnimationLength() <= 0F)
            return;

        float frameTime = ClientPlatform.partialTick();
        float interp = (animations.getSwitchAnimationProgress() + frameTime) / animations.getSwitchAnimationLength();

        poseStack.translate(VEC3_SWITCH_POS2.x + (VEC3_SWITCH_POS2.x - VEC3_SWITCH_POS1.x) * interp, VEC3_SWITCH_POS1.y + (VEC3_SWITCH_POS2.y - VEC3_SWITCH_POS1.y) * interp,
            VEC3_SWITCH_POS1.z + (VEC3_SWITCH_POS2.z - VEC3_SWITCH_POS1.z) * interp);
        poseStack.mulPose(Axis.YP.rotationDegrees(VEC3_SWITCH_START_ANGLES.y + (VEC3_SWITCH_END_ANGLES.y - VEC3_SWITCH_START_ANGLES.y) * interp));
        poseStack.mulPose(Axis.ZP.rotationDegrees(VEC3_SWITCH_START_ANGLES.z + (VEC3_SWITCH_END_ANGLES.z - VEC3_SWITCH_START_ANGLES.z) * interp));
    }

    private static void renderSprintingMovement(ModelGun model, GunAnimations animations, boolean sprinting, PoseStack poseStack)
    {
        boolean timed = model.getType().getRunPosTime() >= 0F;
        float timedProgress = Mth.lerp(ClientPlatform.partialTick(), animations.getLastSprintTransitionProgress(), animations.getSprintTransitionProgress());
        boolean visible = timed ? timedProgress > 0F && model.isFancyStance() : sprinting && animations.getStanceTimer() == 0;
        if (visible && ModClientConfig.get().enableWeaponSprintStance)
        {
            if (animations.getRunningStanceAnimationProgress() == 0F)
                animations.setRunningStanceAnimationProgress(1F);

            Vector3f configuredTranslate = model.getSprintStanceTranslate();
            Vector3f configuredRotation = model.getSprintStanceRotate();

            float frameTime = ClientPlatform.partialTick();
            float progress = (animations.getRunningStanceAnimationProgress() + frameTime) / animations.getRunningStanceAnimationLength();
            if (animations.getRunningStanceAnimationProgress() == animations.getRunningStanceAnimationLength())
                progress = 1;
            if (timed)
                progress = timedProgress;

            Vector3f translateToUse = VEC3_SPRINT_DEFAULT_TRANSLATE;
            Vector3f rotationToUse = VEC3_SPRINT_DEFAULT_ROTATION;

            if (ModClientConfig.get().enableRandomSprintStance)
            {
                animations.updateSprintStance(model.getType());
                rotationToUse = animations.getSprintingStance();
            }

            boolean hasCustomTranslate = !Objects.equals(configuredTranslate, VEC3_ZERO);
            boolean hasCustomRotation = !Objects.equals(configuredRotation, VEC3_ZERO);

            if (hasCustomTranslate)
                poseStack.translate(configuredTranslate.x * progress, configuredTranslate.y * progress, configuredTranslate.z * progress);
            else
                poseStack.translate(translateToUse.x * progress, translateToUse.y * progress, translateToUse.z * progress);

            Vector3f rot = hasCustomRotation ? configuredRotation : rotationToUse;
            poseStack.mulPose(Axis.XP.rotationDegrees(rot.x * progress));
            poseStack.mulPose(Axis.YP.rotationDegrees(rot.y * progress));
            poseStack.mulPose(Axis.ZP.rotationDegrees(rot.z * progress));
        }
        else
        {
            animations.setRunningStanceAnimationProgress(0F);
        }
    }

    /** Raises the weapon into its {@code BlockStanceTranslate} and {@code BlockStanceRotate} guard while a melee block is up */
    private static void renderBlockStance(GunType gunType, GunAnimations animations, PoseStack poseStack)
    {
        float progress = blockStanceProgress(gunType, animations);
        if (progress <= 0F)
            return;
        Vector3f translate = gunType.getBlockStanceTranslate();
        Vector3f rotate = gunType.getBlockStanceRotate();
        poseStack.translate(translate.x * progress, translate.y * progress, translate.z * progress);
        poseStack.mulPose(Axis.XP.rotationDegrees(rotate.x * progress));
        poseStack.mulPose(Axis.YP.rotationDegrees(rotate.y * progress));
        poseStack.mulPose(Axis.ZP.rotationDegrees(rotate.z * progress));
    }

    /** @return how far the weapon is raised into its guard, eased in and out so that it does not snap into place */
    private static float blockStanceProgress(GunType gunType, GunAnimations animations)
    {
        if (!gunType.isCanBlock())
            return 0F;
        float progress = Mth.lerp(ClientPlatform.partialTick(), animations.getLastMeleeBlockProgress(), animations.getMeleeBlockProgress());
        return progress * progress * (3F - 2F * progress);
    }

    /**
     * Holds the weapon across the view while blocking, tip to the far side. The default guard leans it back over the shoulder, which
     * looks right from outside but takes it out of the holder's own view. A stance of the pack's own is used as it is.
     */
    private static void renderFirstPersonGuard(GunType gunType, GunAnimations animations, boolean gripHeld, PoseStack poseStack)
    {
        if (gunType.isCustomBlockStance())
        {
            renderBlockStance(gunType, animations, poseStack);
            return;
        }
        float progress = blockStanceProgress(gunType, animations);
        if (progress <= 0F)
            return;
        // The gun frame already holds other weapons higher and closer to the middle than a sword in the fist
        if (gripHeld)
            poseStack.translate(0F, FIRST_PERSON_GUARD_RAISE * progress, -FIRST_PERSON_GUARD_INWARD * progress);
        poseStack.mulPose(Axis.XP.rotationDegrees(-(gripHeld ? FIRST_PERSON_GUARD_TILT : FIRST_PERSON_GUN_FRAME_GUARD_TILT) * progress));
    }

    private static void renderMeleeMovement(GunType gunType, GunAnimations animations, PoseStack poseStack)
    {
        int progress = animations.getMeleeAnimationProgress();
        MeleeSwing swing = gunType.getMeleeSwing(animations.getMeleeAnimationDirection());
        List<Vector3f> path = swing.path();
        List<Vector3f> pathAngles = swing.pathAngles();
        if (progress <= 0 || progress >= path.size() || !swing.hasPath())
            return;

        float t = Mth.clamp(ClientPlatform.partialTick(), 0.0f, 1.0f);

        Vector3f p0 = path.get(progress);
        Vector3f p1 = (progress + 1 < path.size()) ? path.get(progress + 1) : new Vector3f();

        float x = Mth.lerp(t, p0.x, p1.x);
        float y = Mth.lerp(t, p0.y, p1.y);
        float z = Mth.lerp(t, p0.z, p1.z);

        poseStack.translate(x, y, z);

        Vector3f a0 = pathAngles.get(progress);
        Vector3f a1 = (progress + 1 < pathAngles.size()) ? pathAngles.get(progress + 1) : new Vector3f();

        float yaw = Mth.lerp(t, a0.y, a1.y);
        float roll = Mth.lerp(t, a0.z, a1.z);
        float pitch = Mth.lerp(t, a0.x, a1.x);

        poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
        poseStack.mulPose(Axis.ZP.rotationDegrees(roll));
        poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
    }

    private static void renderLookAtGunMovement(GunAnimations animations, PoseStack poseStack)
    {
        float frameTime = ClientPlatform.partialTick();
        float interp = animations.getLookAtTimer() + frameTime;
        interp /= animations.getLookAt().getTime();

        Vector3f startPos;
        Vector3f endPos;
        Vector3f startAngles;
        Vector3f endAngles;

        switch (animations.getLookAt())
        {
            case NONE -> {
                startPos = endPos = VEC3_LOOK_IDLE_POS;
                startAngles = endAngles = VEC3_LOOK_IDLE_ANGLES;
            }
            case LOOK1 -> {
                startPos = endPos = VEC3_LOOK1_POS;
                startAngles = endAngles = VEC3_LOOK1_ANGLES;
            }
            case LOOK2 -> {
                startPos = endPos = VEC3_LOOK2_POS;
                startAngles = endAngles = VEC3_LOOK2_ANGLES;
            }
            case TILT1 -> {
                startPos = VEC3_LOOK_IDLE_POS;
                startAngles = VEC3_LOOK_IDLE_ANGLES;
                endPos = VEC3_LOOK1_POS;
                endAngles = VEC3_LOOK1_ANGLES;
            }
            case TILT2 -> {
                startPos = VEC3_LOOK1_POS;
                startAngles = VEC3_LOOK1_ANGLES;
                endPos = VEC3_LOOK2_POS;
                endAngles = VEC3_LOOK2_ANGLES;
            }
            case UNTILT -> {
                startPos = VEC3_LOOK2_POS;
                startAngles = VEC3_LOOK2_ANGLES;
                endPos = VEC3_LOOK_IDLE_POS;
                endAngles = VEC3_LOOK_IDLE_ANGLES;
            }
            default -> {
                return;
            }
        }

        poseStack.mulPose(Axis.YP.rotationDegrees(startAngles.y + (endAngles.y - startAngles.y) * interp));
        poseStack.mulPose(Axis.ZP.rotationDegrees(startAngles.z + (endAngles.z - startAngles.z) * interp));
        poseStack.translate(startPos.x + (endPos.x - startPos.x) * interp, startPos.y + (endPos.y - startPos.y) * interp, startPos.z + (endPos.z - startPos.z) * interp);
    }

    private static void renderSpinningCocking(ModelGun model, GunAnimations animations, PoseStack poseStack)
    {
        if (!model.isSpinningCocking())
            return;

        poseStack.translate(model.getSpinPoint().x, model.getSpinPoint().y, model.getSpinPoint().z);
        float pumped = (animations.getLastPumped() + (animations.getPumped() - animations.getLastPumped()) * ClientPlatform.partialTick());
        poseStack.mulPose(Axis.ZP.rotationDegrees(pumped * 180F + 180F));
        poseStack.translate(-model.getSpinPoint().x, -model.getSpinPoint().y, -model.getSpinPoint().z);
    }

    private static void renderReloadMovement(ModelGun model, GunAnimations animations, ItemStack stack, PoseStack poseStack)
    {
        if (!animations.isReloading())
            return;

        EnumAnimationType anim = model.getAnimationType();
        AttachmentType gripAttachment = model.getType().getGrip(stack);
        ModelAttachment gripModel = gripAttachment != null && ModelCache.getOrLoadTypeModel(gripAttachment) instanceof ModelAttachment attachment ? attachment : null;

        if (gripModel != null && model.getType().getSecondaryFire(stack))
            anim = gripModel.getSecondaryAnimType();

        // Calculate the amount of tilt required for the reloading animation
        float reloadRotate = getReloadRotate(model, animations);

        // Rotate/translate the GUN dependent on the animation type
        switch (anim)
        {
            case BOTTOM_CLIP, PISTOL_CLIP, SHOTGUN, END_LOADED -> {
                poseStack.mulPose(Axis.ZP.rotationDegrees(60F * reloadRotate));
                poseStack.mulPose(Axis.XP.rotationDegrees(30F * reloadRotate));
                poseStack.translate(0.25F * reloadRotate, 0F, 0F);
            }
            case CROSSBOW -> {
                poseStack.mulPose(Axis.ZP.rotationDegrees(-60F * reloadRotate));
                poseStack.translate(0.25F * reloadRotate, 0F, 0F);
            }
            case CUSTOMBOTTOM_CLIP, CUSTOMPISTOL_CLIP, CUSTOMSHOTGUN, CUSTOMEND_LOADED, CUSTOMBACK_LOADED, CUSTOMBULLPUP, CUSTOMRIFLE, CUSTOMRIFLE_TOP, CUSTOMREVOLVER, CUSTOMREVOLVER2,
                CUSTOMALT_PISTOL_CLIP, CUSTOMSTRIKER, CUSTOMGENERIC, CUSTOM -> {
                poseStack.mulPose(Axis.ZP.rotationDegrees(model.getRotateGunVertical() * reloadRotate));
                poseStack.mulPose(Axis.YP.rotationDegrees(model.getRotateGunHorizontal() * reloadRotate));
                poseStack.mulPose(Axis.XP.rotationDegrees(model.getTiltGun() * reloadRotate));
                poseStack.translate(model.getTranslateGun().x * reloadRotate, model.getTranslateGun().y * reloadRotate, model.getTranslateGun().z * reloadRotate);
            }
            case BACK_LOADED -> {
                poseStack.mulPose(Axis.ZP.rotationDegrees(-75F * reloadRotate));
                poseStack.mulPose(Axis.XP.rotationDegrees(-30F * reloadRotate));
                poseStack.translate(0.5F * reloadRotate, 0F, 0F);
            }
            case BULLPUP -> {
                poseStack.mulPose(Axis.ZP.rotationDegrees(70F * reloadRotate));
                poseStack.mulPose(Axis.XP.rotationDegrees(10F * reloadRotate));
                poseStack.translate(0.5F * reloadRotate, -0.2F * reloadRotate, 0F);
            }
            case RIFLE -> {
                poseStack.mulPose(Axis.ZP.rotationDegrees(30F * reloadRotate));
                poseStack.mulPose(Axis.XP.rotationDegrees(-30F * reloadRotate));
                poseStack.translate(0.5F * reloadRotate, 0F, -0.5F * reloadRotate);
            }
            case RIFLE_TOP, REVOLVER -> {
                poseStack.mulPose(Axis.ZP.rotationDegrees(30F * reloadRotate));
                poseStack.mulPose(Axis.YP.rotationDegrees(10F * reloadRotate));
                poseStack.mulPose(Axis.XP.rotationDegrees(-10F * reloadRotate));
                poseStack.translate(0.1F * reloadRotate, -0.2F * reloadRotate, -0.1F * reloadRotate);
            }
            case REVOLVER2 -> {
                poseStack.mulPose(Axis.ZP.rotationDegrees(20F * reloadRotate));
                poseStack.mulPose(Axis.XP.rotationDegrees(-10F * reloadRotate));
            }
            case ALT_PISTOL_CLIP -> {
                poseStack.mulPose(Axis.YP.rotationDegrees(60F * reloadRotate));
                poseStack.translate(0.15F * reloadRotate, 0.25F * reloadRotate, 0F);
            }
            case STRIKER -> {
                poseStack.mulPose(Axis.XP.rotationDegrees(-35F * reloadRotate));
                poseStack.translate(0.2F * reloadRotate, 0F, -0.1F * reloadRotate);
            }
            case GENERIC -> {
                // Gun reloads partly or completely off-screen.
                poseStack.mulPose(Axis.ZP.rotationDegrees(45F * reloadRotate));
                poseStack.translate(-0.2F * reloadRotate, -0.5F * reloadRotate, 0F);
            }
            default -> {
                // no-op
            }
        }
    }

    private static void applyFirstPersonRecoil(ModelGun model, GunAnimations animations, ItemStack stack, boolean rightHand, PoseStack poseStack)
    {
        if (!playShootAnimation(model, animations, rightHand, poseStack))
            handleGunRecoil(model, animations, stack, poseStack);
    }

    /**
     * Plays the keyframe shoot animation in place of the legacy recoil movement, using the aiming variant while aimed.
     *
     * @return false when the gun has no shoot animation and recoils the legacy way
     */
    private static boolean playShootAnimation(ModelGun model, GunAnimations animations, boolean rightHand, PoseStack poseStack)
    {
        GunKeyframeConfig keyframes = model.getType().getKeyframes();
        KeyframeAnimation shoot = keyframes.isEnabled() ? keyframes.getAnimation(keyframes.getShootAnimation()) : null;
        if (shoot == null)
            return false;

        boolean aimed = isScopeGun(!rightHand) && ModClient.getZoomProgress() > 0.5F;
        KeyframeAnimation aimingShoot = keyframes.getAnimation(keyframes.getAimingShootAnimation());
        float smoothing = ClientPlatform.partialTick();
        float progress = animations.getLastKeyframeRecoilProgress() + (animations.getKeyframeRecoilProgress() - animations.getLastKeyframeRecoilProgress()) * smoothing;
        GunKeyframeAnimator.apply(poseStack, aimed && aimingShoot != null ? aimingShoot : shoot, EnumKeyframeBone.GUN, progress, true, 1F, null);

        // Keep the legacy pump tilt once the shot has played out
        if (model.getAnimationType() == EnumAnimationType.SHOTGUN && !animations.isReloading() && progress >= 1F)
        {
            float pumped = animations.getLastPumped() + (animations.getPumped() - animations.getLastPumped()) * smoothing;
            poseStack.mulPose(Axis.YP.rotationDegrees(-(1 - Math.abs(pumped)) * -5F));
            poseStack.mulPose(Axis.XP.rotationDegrees(-(1 - Math.abs(pumped)) * 5F));
        }
        return true;
    }

    private static void handleGunRecoil(ModelGun model, GunAnimations animations, ItemStack stack, PoseStack poseStack)
    {
        float recoilDistance = getRecoilDistance(model, stack);
        float recoilAngle = getRecoilAngle(model, stack);
        float min = -1.5f;
        float max = 1.5f;
        float randomNum = GunAnimations.random.nextFloat();
        float result = min + (randomNum * (max - min));
        float smoothing = ClientPlatform.partialTick();

        poseStack.translate(-(animations.getLastGunRecoil() + (animations.getGunRecoil() - animations.getLastGunRecoil()) * smoothing) * recoilDistance, 0F, 0F);
        poseStack.mulPose(Axis.ZP.rotationDegrees(-(animations.getLastGunRecoil() + (animations.getGunRecoil() - animations.getLastGunRecoil()) * smoothing) * recoilAngle));
        poseStack.mulPose(
            Axis.YP.rotationDegrees(((-animations.getLastGunRecoil() + (animations.getGunRecoil() - animations.getLastGunRecoil()) * smoothing) * result * smoothing * model.getShakeDistance())));
        poseStack.mulPose(
            Axis.XP.rotationDegrees(((-animations.getLastGunRecoil() + (animations.getGunRecoil() - animations.getLastGunRecoil()) * smoothing) * result * smoothing * model.getShakeDistance())));

        // Do not move gun when there's a pump in the reload
        if (model.getAnimationType() == EnumAnimationType.SHOTGUN && !animations.isReloading())
        {
            poseStack.mulPose(Axis.YP.rotationDegrees(-(1 - Math.abs(animations.getLastPumped() + (animations.getPumped() - animations.getLastPumped()) * smoothing)) * -5F));
            poseStack.mulPose(Axis.XP.rotationDegrees(-(1 - Math.abs(animations.getLastPumped() + (animations.getPumped() - animations.getLastPumped()) * smoothing)) * 5F));
        }

        if (model.isSingleAction())
        {
            poseStack.mulPose(Axis.ZP.rotationDegrees(-(1 - Math.abs(animations.getLastGunPullback() + (animations.getGunPullback() - animations.getLastGunPullback()) * smoothing)) * -5F));
            poseStack.mulPose(Axis.XP.rotationDegrees(-(1 - Math.abs(animations.getLastGunPullback() + (animations.getGunPullback() - animations.getLastGunPullback()) * smoothing)) * 2.5F));
        }
    }

    /** Get the recoil distance, based on ammo type to reload */
    private static float getRecoilDistance(ModelGun model, ItemStack gunStack)
    {
        AttachmentType grip = model.getType().getGrip(gunStack);
        if (grip != null && model.getType().getSecondaryFire(gunStack) && ModelCache.getOrLoadTypeModel(grip) instanceof ModelAttachment gripModel)
            return gripModel.getRecoilDistance();
        else
            return model.getRecoilSlideDistance();
    }

    /** Get the recoil angle, based on ammo type to reload */
    private static float getRecoilAngle(ModelGun model, ItemStack gunStack)
    {
        AttachmentType grip = model.getType().getGrip(gunStack);
        if (grip != null && model.getType().getSecondaryFire(gunStack) && ModelCache.getOrLoadTypeModel(grip) instanceof ModelAttachment gripModel)
            return gripModel.getRecoilAngle();
        else
            return model.getRotateSlideDistance();
    }

    /** Render the gun and default attachment models */
    private static void renderGunAndComponents(ModelGun model, ItemStack stack, GunAnimations animations, @Nullable GunKeyframeAnimator.Frame keyframes, int numRounds, PoseStack poseStack,
        VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green, float blue, float alpha, float scale, EnumRenderPass renderPass)
    {
        poseStack.pushPose();

        // Get all the attachments that we may need to render
        AttachmentType scopeAttachment = model.getType().getScope(stack);
        AttachmentType barrelAttachment = model.getType().getBarrel(stack);
        AttachmentType stockAttachment = model.getType().getStock(stack);
        AttachmentType gripAttachment = model.getType().getGrip(stack);
        AttachmentType gadgetAttachment = model.getType().getGadget(stack);
        AttachmentType slideAttachment = model.getType().getSlide(stack);
        AttachmentType pumpAttachment = model.getType().getPump(stack);

        model.render(model.getGunModel(), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderToggleModel(model, animations, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        if (model.hasBipod() && !animations.isBipodHidden())
            renderBipod(model, animations, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        model.renderCustom(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, animations, renderPass);

        // Render the guns default parts if no attachment is installed
        if (scopeAttachment == null && !model.isScopeIsOnSlide() && !model.isScopeIsOnBreakAction())
            model.render(model.getDefaultScopeModel(), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        if (barrelAttachment == null)
            model.render(model.getDefaultBarrelModel(), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        if (stockAttachment == null)
            model.render(model.getDefaultStockModel(), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        if (gripAttachment == null && !model.isGripIsOnPump())
            model.render(model.getDefaultGripModel(), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        if (gadgetAttachment == null && !model.isGadgetIsOnPump())
            model.render(model.getDefaultGadgetModel(), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);

        renderBulletCounterModels(model, numRounds, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderSlideModels(model, stack, animations, keyframes, slideAttachment, scopeAttachment, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderBreakAction(model, keyframes, scopeAttachment, getReloadRotate(model, animations), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderHammer(model, animations, keyframes, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderPumpAction(model, animations, keyframes, pumpAttachment, gripAttachment, gadgetAttachment, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale,
            renderPass);
        renderBoltAction(model, animations, keyframes, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderChargeHandle(model, animations, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderMinigunBarrels(model, animations, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderRevolverBarrel(model, keyframes, getReloadRotate(model, animations), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderAmmo(model, animations, keyframes, stack, numRounds, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderStaticAmmo(model, stack, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        int displayedRounds = displayedFeedRounds(model, animations, numRounds, maxRoundsInGun(stack));
        if (model.isHasFeedStrip())
            renderFeedStrip(model, keyframes, displayedRounds, maxRoundsInGun(stack), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        renderAmmoCounter(model, keyframes, displayedRounds, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        if (animations.isReloading())
            renderReloadOnlyAmmo(model, keyframes, poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);

        poseStack.popPose();
    }

    /** Parts of a weapon that is switched on, such as an energy blade, which may still be extending or retracting. */
    @SuppressWarnings("java:S107") // Matches the other render helpers, which pass the render state explicitly
    private static void renderToggleModel(ModelGun model, GunAnimations animations, PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green,
        float blue, float alpha, float scale, EnumRenderPass renderPass)
    {
        float extension = animations.getToggleExtension(ClientPlatform.partialTick());
        if (extension <= 0F)
            return;
        if (model.getToggleModel().length > 0)
        {
            poseStack.pushPose();
            BladeEffectRenderer.applyExtension(model.getBladeBase(), model.getBladeTip(), extension, poseStack);
            model.render(model.getToggleModel(), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
            poseStack.popPose();
        }
        if (model.getSecondToggleModel().length > 0)
        {
            poseStack.pushPose();
            BladeEffectRenderer.applyExtension(model.getSecondBladeBase(), model.getSecondBladeTip(), extension, poseStack);
            model.render(model.getSecondToggleModel(), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
            poseStack.popPose();
        }
    }

    @SuppressWarnings("java:S107") // Matches the other render helpers, which pass the render state explicitly
    private static void renderBipod(ModelGun model, GunAnimations animations, PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green,
        float blue, float alpha, float scale, EnumRenderPass renderPass)
    {
        float deployed = animations.getBipodDeployment(ClientPlatform.partialTick());
        poseStack.pushPose();
        model.applyBipodPose(poseStack, false, deployed);
        model.render(model.getBipodLeftModel(), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        poseStack.popPose();

        poseStack.pushPose();
        model.applyBipodPose(poseStack, true, deployed);
        model.render(model.getBipodRightModel(), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        poseStack.popPose();
    }

    private static void renderBulletCounterModels(ModelGun model, int numRounds, PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green,
        float blue, float alpha, float scale, EnumRenderPass renderPass)
    {
        if (renderPass != EnumRenderPass.GLOW_ALPHA || (!model.isBulletCounterActive() && !model.isAdvBulletCounterActive()))
            return;

        if (model.isBulletCounterActive() && numRounds < model.getBulletCounterModel().length)
        {
            poseStack.pushPose();
            ModelRendererTurbo part = model.getBulletCounterModel()[numRounds];
            part.glow = true;
            part.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
            part.glow = false;
            poseStack.popPose();
        }

        if (model.isAdvBulletCounterActive())
        {
            poseStack.pushPose();

            // Number of digit positions available in the model
            final int places = model.getAdvBulletCounterModel().length;

            // Render each digit position
            for (int i = 0; i < places; i++)
            {
                // Pick which decimal place this slot shows
                // If countOnRightHandSide == false: i=0 is most-significant (left)
                // If true: i=0 is least-significant (right)
                final int placeIndex = model.isCountOnRightHandSide() ? i : (places - 1 - i);

                // Extract digit at 10^placeIndex
                int digit = numRounds;
                for (int k = 0; k < placeIndex; k++)
                    digit /= 10;
                digit %= 10;

                ModelRendererTurbo part = model.getAdvBulletCounterModel()[i][digit];
                part.glow = true;
                part.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
                part.glow = false;
            }

            poseStack.popPose();
        }
    }

    /** Capacity of the ammunition currently in the gun. */
    private static int maxRoundsInGun(ItemStack gunStack)
    {
        final GunItem gunItem = (GunItem) gunStack.getItem();
        int rounds = 0;
        for (int i = 0; i < gunItem.getConfigType().getNumAmmoItemsInGun(gunStack); i++)
        {
            ItemStack bullet = gunItem.getAmmoItemStack(gunStack, i, Minecraft.getInstance().level.registryAccess());
            if (bullet != null)
                rounds += ShootableItem.getMaxRounds(bullet);
        }
        return rounds;
    }

    /** The ammo variant the loaded rounds show in this gun ({@code AmmoModelType}), or 0 when nothing is loaded. */
    private static int loadedAmmoVariant(GunType type, ItemStack gunStack)
    {
        final GunItem gunItem = (GunItem) gunStack.getItem();
        for (int i = 0; i < type.getNumAmmoItemsInGun(gunStack); i++)
        {
            ItemStack bullet = gunItem.getAmmoItemStack(gunStack, i, Minecraft.getInstance().level.registryAccess());
            if (bullet != null && bullet.getItem() instanceof ShootableItem && ShootableItem.hasRoundsLeft(bullet))
                return bullet.getItem() instanceof BulletItem bulletItem ? bulletItem.getConfigType().getAmmoModelTypeForGun(type) : 1;
        }
        return 0;
    }

    /**
     * The ammo variant to draw: an emptied gun keeps showing the last one, and a reload shows the outgoing variant
     * until the magazines swap.
     */
    private static int ammoVariant(ModelGun model, GunAnimations animations, ItemStack stack, int numRounds, boolean swapped)
    {
        int loaded = loadedAmmoVariant(model.getType(), stack);
        int variant;
        if (animations.isReloading() && !swapped)
            variant = animations.getPreReloadAmmoModelType();
        else
            variant = loaded > 0 && (numRounds > 0 || animations.isReloading()) ? loaded : animations.getLastAmmoModelType();
        animations.setLastAmmoModelType(variant);
        return variant;
    }

    /** Rounds the feed strip and ammo counter show: a reload shows the full load once the magazines swap, or at once from empty. */
    private static int displayedFeedRounds(ModelGun model, GunAnimations animations, int numRounds, int maxRounds)
    {
        int capacity = Math.max(maxRounds, model.getAmmoCounterModel().length);
        if (capacity <= 0 || !animations.isReloading())
            return numRounds;
        float progress = animations.getLastReloadAnimationProgress() + (animations.getReloadAnimationProgress() - animations.getLastReloadAnimationProgress()) * ClientPlatform.partialTick();
        return numRounds <= 0 || progress >= model.getAmmoSwapAnimationTime() ? capacity : numRounds;
    }

    /** A feed strip that moves along {@code feedStripMoveVector} by {@code feedStripMovePerRound} for every round fired. */
    @SuppressWarnings("java:S107") // Matches the other part renderers, which pass the render state explicitly
    private static void renderFeedStrip(ModelGun model, @Nullable GunKeyframeAnimator.Frame keyframes, int numRounds, int maxRounds, PoseStack poseStack, VertexConsumer vertexConsumer,
        int packedLight, int packedOverlay, float red, float green, float blue, float alpha, float scale, EnumRenderPass renderPass)
    {
        int capacity = Math.max(maxRounds, model.getAmmoCounterModel().length);
        if (numRounds <= 0 || capacity <= 0)
            return;
        float distance = model.getFeedStripMovePerRound() * Math.max(0, capacity - numRounds);
        poseStack.pushPose();
        if (keyframes != null && keyframes.partsAnimated())
            keyframes.applyPart(poseStack, EnumKeyframeBone.AMMO, model.getRevolverFlipPoint());
        poseStack.translate(model.getFeedStripMoveVector().x * distance, model.getFeedStripMoveVector().y * distance, model.getFeedStripMoveVector().z * distance);
        model.render(model.getFeedStripModel(), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        poseStack.popPose();
    }

    /**
     * One {@code ammoCounterModel} entry per round left, counted from the first entry, or from the last with
     * {@code countOnRightHandSide}.
     */
    @SuppressWarnings("java:S107") // Matches the other part renderers, which pass the render state explicitly
    private static void renderAmmoCounter(ModelGun model, @Nullable GunKeyframeAnimator.Frame keyframes, int numRounds, PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight,
        int packedOverlay, float red, float green, float blue, float alpha, float scale, EnumRenderPass renderPass)
    {
        ModelRendererTurbo[][] counter = model.getAmmoCounterModel();
        int shown = Math.min(Math.max(0, numRounds), counter.length);
        if (shown == 0)
            return;
        poseStack.pushPose();
        if (keyframes != null && keyframes.partsAnimated())
            keyframes.applyPart(poseStack, EnumKeyframeBone.AMMO, model.getRevolverFlipPoint());
        int first = model.isCountOnRightHandSide() ? counter.length - shown : 0;
        for (int i = first; i < first + shown; i++)
        {
            if (counter[i] == null)
                continue;
            for (ModelRendererTurbo part : counter[i])
                if (part != null)
                    part.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        }
        poseStack.popPose();
    }

    private static int countRoundsInGun(ItemStack gunStack)
    {
        final GunItem gunItem = (GunItem) gunStack.getItem();
        final GunType type = gunItem.getConfigType();
        final int slots = type.getNumAmmoItemsInGun(gunStack);
        int rounds = 0;

        for (int i = 0; i < slots; i++)
        {
            final ItemStack bullet = gunItem.getAmmoItemStack(gunStack, i, Minecraft.getInstance().level.registryAccess());
            if (bullet == null || !(bullet.getItem() instanceof ShootableItem))
                continue;

            rounds += ShootableItem.getRoundsRemaining(bullet);
        }

        return rounds;
    }

    private static void renderSlideModels(ModelGun model, ItemStack stack, GunAnimations animations, @Nullable GunKeyframeAnimator.Frame keyframes, AttachmentType slideAttachment,
        AttachmentType scopeAttachment, PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green, float blue, float alpha, float scale,
        EnumRenderPass renderPass)
    {
        if (slideAttachment == null)
        {
            poseStack.pushPose();
            if (!model.getType().getSecondaryFire(stack))
            {
                poseStack.translate(-(animations.getLastGunSlide() + (animations.getGunSlide() - animations.getLastGunSlide()) * ClientPlatform.partialTick()) * model.getGunSlideDistance(), 0F, 0F);
                poseStack.translate(
                    -(1 - Math.abs(animations.getLastCharged() + (animations.getCharged() - animations.getLastCharged()) * ClientPlatform.partialTick())) * model.getChargeHandleDistance(), 0F, 0F);
            }
            if (keyframes != null)
                keyframes.applyPart(poseStack, EnumKeyframeBone.SLIDE, model.getSlideAttachPoint());
            model.render(model.getSlideModel(), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
            if (scopeAttachment == null && model.isScopeIsOnSlide())
                model.render(model.getDefaultScopeModel(), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
            poseStack.popPose();

            if (!model.getType().getSecondaryFire(stack))
            {
                poseStack.pushPose();
                poseStack.translate(-(animations.getLastGunSlide() + (animations.getGunSlide() - animations.getLastGunSlide()) * ClientPlatform.partialTick()) * model.getAltgunSlideDistance(), 0F,
                    0F);
                model.render(model.getAltslideModel(), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
                poseStack.popPose();
            }
        }
    }

    private static void renderBreakAction(ModelGun model, @Nullable GunKeyframeAnimator.Frame keyframes, AttachmentType scopeAttachment, float reloadRotate, PoseStack poseStack,
        VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green, float blue, float alpha, float scale, EnumRenderPass renderPass)
    {
        poseStack.pushPose();
        if (keyframes != null && keyframes.partsAnimated())
        {
            keyframes.applyPart(poseStack, EnumKeyframeBone.BREAK_ACTION, model.getBarrelBreakPoint());
        }
        else
        {
            poseStack.translate(model.getBarrelBreakPoint().x, model.getBarrelBreakPoint().y, model.getBarrelBreakPoint().z);
            poseStack.mulPose(Axis.ZP.rotationDegrees(reloadRotate * -model.getBreakAngle()));
            poseStack.translate(-model.getBarrelBreakPoint().x, -model.getBarrelBreakPoint().y, -model.getBarrelBreakPoint().z);
        }
        model.render(model.getBreakActionModel(), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        if (scopeAttachment == null && model.isScopeIsOnBreakAction())
            model.render(model.getDefaultScopeModel(), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        poseStack.popPose();

        poseStack.pushPose();
        poseStack.translate(model.getAltbarrelBreakPoint().x, model.getAltbarrelBreakPoint().y, model.getAltbarrelBreakPoint().z);
        poseStack.mulPose(Axis.ZP.rotationDegrees(reloadRotate * -model.getAltbreakAngle()));
        poseStack.translate(-model.getAltbarrelBreakPoint().x, -model.getAltbarrelBreakPoint().y, -model.getAltbarrelBreakPoint().z);
        model.render(model.getAltbreakActionModel(), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        poseStack.popPose();
    }

    private static void renderHammer(ModelGun model, GunAnimations animations, @Nullable GunKeyframeAnimator.Frame keyframes, PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight,
        int packedOverlay, float red, float green, float blue, float alpha, float scale, EnumRenderPass renderPass)
    {
        poseStack.pushPose();
        if (keyframes != null && keyframes.partsAnimated())
        {
            keyframes.applyPart(poseStack, EnumKeyframeBone.HAMMER, model.getHammerSpinPoint());
        }
        else
        {
            poseStack.translate(model.getHammerSpinPoint().x, model.getHammerSpinPoint().y, model.getHammerSpinPoint().z);
            poseStack.mulPose(Axis.ZP.rotationDegrees(-animations.getHammerRotation()));
            poseStack.translate(-model.getHammerSpinPoint().x, -model.getHammerSpinPoint().y, -model.getHammerSpinPoint().z);
        }
        model.render(model.getHammerModel(), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        poseStack.popPose();

        poseStack.pushPose();
        poseStack.translate(model.getAlthammerSpinPoint().x, model.getAlthammerSpinPoint().y, model.getAlthammerSpinPoint().z);
        poseStack.mulPose(Axis.ZP.rotationDegrees(-animations.getAlthammerRotation()));
        poseStack.translate(-model.getAlthammerSpinPoint().x, -model.getAlthammerSpinPoint().y, -model.getAlthammerSpinPoint().z);
        model.render(model.getAlthammerModel(), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        poseStack.popPose();
    }

    private static void renderPumpAction(ModelGun model, GunAnimations animations, @Nullable GunKeyframeAnimator.Frame keyframes, AttachmentType pumpAttachment, AttachmentType gripAttachment,
        AttachmentType gadgetAttachment, PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green, float blue, float alpha, float scale,
        EnumRenderPass renderPass)
    {
        if (pumpAttachment == null)
        {
            poseStack.pushPose();
            if (keyframes == null || !keyframes.applyAction(poseStack, EnumKeyframeBone.PUMP, model.getPumpHandlePoint()))
                poseStack.translate(
                    -model.getBoltTravel(1 - Math.abs(animations.getLastPumped() + (animations.getPumped() - animations.getLastPumped()) * ClientPlatform.partialTick())) * model.getPumpHandleDistance(),
                    0F, 0F);
            model.render(model.getPumpModel(), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
            if (gripAttachment == null && model.isGripIsOnPump())
                model.render(model.getDefaultGripModel(), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
            if (gadgetAttachment == null && model.isGadgetIsOnPump())
                model.render(model.getDefaultGadgetModel(), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
            poseStack.popPose();
        }
    }

    private static void renderBoltAction(ModelGun model, GunAnimations animations, @Nullable GunKeyframeAnimator.Frame keyframes, PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight,
        int packedOverlay, float red, float green, float blue, float alpha, float scale, EnumRenderPass renderPass)
    {
        poseStack.pushPose();
        if (keyframes == null || !keyframes.applyAction(poseStack, EnumKeyframeBone.BOLT, model.getBoltRotationOffset()))
        {
            float cycle = 1 - Math.abs(animations.getLastPumped() + (animations.getPumped() - animations.getLastPumped()) * ClientPlatform.partialTick());
            poseStack.translate(-model.getBoltTravel(cycle) * model.getBoltCycleDistance(), 0F, 0F);
            poseStack.translate(model.getBoltRotationOffset().x, model.getBoltRotationOffset().y, model.getBoltRotationOffset().z);
            poseStack.mulPose(Axis.XP.rotationDegrees(-model.getBoltTurn(cycle) * model.getBoltRotationAngle()));
            poseStack.translate(-model.getBoltRotationOffset().x, -model.getBoltRotationOffset().y, -model.getBoltRotationOffset().z);
        }
        model.render(model.getBoltActionModel(), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        poseStack.popPose();
    }

    private static void renderChargeHandle(ModelGun model, GunAnimations animations, PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green,
        float blue, float alpha, float scale, EnumRenderPass renderPass)
    {
        if (model.getChargeHandleDistance() != 0F)
        {
            poseStack.pushPose();
            poseStack.translate(-(1 - Math.abs(animations.getLastCharged() + (animations.getCharged() - animations.getLastCharged()) * ClientPlatform.partialTick())) * model.getChargeHandleDistance(),
                0F, 0F);
            model.render(model.getChargeModel(), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
            poseStack.popPose();
        }
    }

    private static void renderMinigunBarrels(ModelGun model, GunAnimations animations, PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green,
        float blue, float alpha, float scale, EnumRenderPass renderPass)
    {
        if (model.getType().getMode() == EnumFireMode.MINIGUN)
        {
            poseStack.pushPose();
            poseStack.translate(model.getMinigunBarrelOrigin().x, model.getMinigunBarrelOrigin().y, model.getMinigunBarrelOrigin().z);
            org.joml.Vector3f axis = new org.joml.Vector3f(model.getMinigunBarrelSpinDirection().x, model.getMinigunBarrelSpinDirection().y, model.getMinigunBarrelSpinDirection().z).normalize();
            poseStack.mulPose(Axis.of(axis).rotationDegrees(animations.getMinigunBarrelRotation() * model.getMinigunBarrelSpinSpeed()));
            poseStack.translate(-model.getMinigunBarrelOrigin().x, -model.getMinigunBarrelOrigin().y, -model.getMinigunBarrelOrigin().z);
            model.render(model.getMinigunBarrelModel(), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
            poseStack.popPose();
        }
    }

    private static void renderRevolverBarrel(ModelGun model, @Nullable GunKeyframeAnimator.Frame keyframes, float reloadRotate, PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight,
        int packedOverlay, float red, float green, float blue, float alpha, float scale, EnumRenderPass renderPass)
    {
        poseStack.pushPose();
        poseStack.translate(model.getRevolverFlipPoint().x, model.getRevolverFlipPoint().y, model.getRevolverFlipPoint().z);
        poseStack.mulPose(Axis.XP.rotationDegrees(reloadRotate * model.getRevolverFlipAngle()));
        poseStack.translate(-model.getRevolverFlipPoint().x, -model.getRevolverFlipPoint().y, -model.getRevolverFlipPoint().z);
        if (keyframes != null && keyframes.partsAnimated())
            keyframes.applyPart(poseStack, EnumKeyframeBone.REVOLVER_BARREL, model.getRevolverFlipPoint());
        model.render(model.getRevolverBarrelModel(), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        poseStack.popPose();

        poseStack.pushPose();
        poseStack.translate(model.getRevolverFlipPoint().x, model.getRevolverFlipPoint().y, model.getRevolverFlipPoint().z);
        poseStack.mulPose(Axis.XP.rotationDegrees(-reloadRotate * model.getRevolverFlipAngle()));
        poseStack.translate(-model.getRevolverFlipPoint().x, -model.getRevolverFlipPoint().y, -model.getRevolverFlipPoint().z);
        model.render(model.getRevolver2BarrelModel(), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        poseStack.popPose();
    }

    private static void renderStaticAmmo(ModelGun model, ItemStack stack, PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green, float blue,
        float alpha, float scale, EnumRenderPass renderPass)
    {
        if (model.getType().getSecondaryFire(stack))
        {
            poseStack.pushPose();
            model.render(model.getAmmoModel(), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
            poseStack.popPose();
        }
    }

    private static void renderAmmo(ModelGun model, GunAnimations animations, @Nullable GunKeyframeAnimator.Frame keyframes, ItemStack stack, int numRounds, PoseStack poseStack,
        VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green, float blue, float alpha, float scale, EnumRenderPass renderPass)
    {
        poseStack.pushPose();

        AttachmentType gripAttachment = model.getType().getGrip(stack);
        ModelAttachment gripModel = gripAttachment != null && ModelCache.getOrLoadTypeModel(gripAttachment) instanceof ModelAttachment attachment ? attachment : null;
        EnumAnimationType anim = model.getAnimationType();

        if (gripModel != null && model.getType().getSecondaryFire(stack))
            anim = gripModel.getSecondaryAnimType();

        boolean shouldRender = shouldRenderAmmo(animations, anim, numRounds);

        // If it should be rendered, do the transformations required; a keyframe reload animation replaces them
        if (shouldRender && animations.isReloading() && keyframes != null)
        {
            keyframes.applyPart(poseStack, EnumKeyframeBone.AMMO, model.getRevolverFlipPoint());
        }
        else if (shouldRender && animations.isReloading())
        {
            // Calculate the amount of tilt required for the reloading animation
            float effectiveReloadAnimationProgress = animations.getLastReloadAnimationProgress()
                + (animations.getReloadAnimationProgress() - animations.getLastReloadAnimationProgress()) * ClientPlatform.partialTick();
            float clipPosition = getClipPosition(model, stack, effectiveReloadAnimationProgress);
            float loadOnlyClipPosition = Math.max(0F, Math.min(1F, 1F - ((effectiveReloadAnimationProgress - model.getTiltGunTime()) / (model.getUnloadClipTime() + model.getLoadClipTime()))));

            // Rotate the gun dependent on the animation type
            switch (model.getAnimationType())
            {
                case BREAK_ACTION, CUSTOMBREAK_ACTION -> {
                    poseStack.translate(model.getBarrelBreakPoint().x, model.getBarrelBreakPoint().y, model.getBarrelBreakPoint().z);
                    poseStack.mulPose(Axis.ZP.rotationDegrees(model.getReloadRotate() * -model.getBreakAngle()));
                    poseStack.translate(-model.getBarrelBreakPoint().x, -model.getBarrelBreakPoint().y, -model.getBarrelBreakPoint().z);
                    poseStack.translate(-model.getBreakActionAmmoDistance() * clipPosition / model.getType().getModelScale(), 0F, 0F);
                }
                case REVOLVER, CUSTOMREVOLVER -> {
                    poseStack.translate(model.getRevolverFlipPoint().x, model.getRevolverFlipPoint().y, model.getRevolverFlipPoint().z);
                    poseStack.mulPose(Axis.XP.rotationDegrees(model.getReloadRotate() * model.getRevolverFlipAngle()));
                    poseStack.translate(-model.getRevolverFlipPoint().x, -model.getRevolverFlipPoint().y, -model.getRevolverFlipPoint().z);
                    poseStack.translate(-1F * clipPosition / model.getType().getModelScale(), 0F, 0F);
                }
                case REVOLVER2, CUSTOMREVOLVER2 -> {
                    poseStack.translate(model.getRevolver2FlipPoint().x, model.getRevolver2FlipPoint().y, model.getRevolver2FlipPoint().z);
                    poseStack.mulPose(Axis.XP.rotationDegrees(model.getReloadRotate() * model.getRevolver2FlipAngle()));
                    poseStack.translate(-model.getRevolver2FlipPoint().x, -model.getRevolver2FlipPoint().y, -model.getRevolver2FlipPoint().z);
                    poseStack.translate(-1F * clipPosition / model.getType().getModelScale(), 0F, 0F);
                }
                case BOTTOM_CLIP, CUSTOMBOTTOM_CLIP -> {
                    poseStack.mulPose(Axis.ZP.rotationDegrees(-180F * clipPosition));
                    poseStack.mulPose(Axis.XP.rotationDegrees(60F * clipPosition));
                    poseStack.translate(0.5F * clipPosition / model.getType().getModelScale(), 0F, 0F);
                }
                case PISTOL_CLIP, CUSTOMPISTOL_CLIP -> {
                    poseStack.mulPose(Axis.ZP.rotationDegrees(-90F * clipPosition * clipPosition));
                    poseStack.translate(0F, -1F * clipPosition / model.getType().getModelScale(), 0F);
                }
                case ALT_PISTOL_CLIP, CUSTOMALT_PISTOL_CLIP -> {
                    poseStack.mulPose(Axis.ZP.rotationDegrees(5F * clipPosition));
                    poseStack.translate(0F, -3F * clipPosition / model.getType().getModelScale(), 0F);
                }
                case SIDE_CLIP, CUSTOMSIDE_CLIP -> {
                    poseStack.mulPose(Axis.YP.rotationDegrees(180F * clipPosition));
                    poseStack.mulPose(Axis.YP.rotationDegrees(60F * clipPosition));
                    poseStack.translate(0.5F * clipPosition / model.getType().getModelScale(), 0F, 0F);
                }
                case BULLPUP, CUSTOMBULLPUP -> {
                    poseStack.mulPose(Axis.ZP.rotationDegrees(-150F * clipPosition));
                    poseStack.mulPose(Axis.XP.rotationDegrees(60F * clipPosition));
                    poseStack.translate(clipPosition, -0.5F * clipPosition / model.getType().getModelScale(), 0F);
                }
                case P90, CUSTOMP90 -> {
                    poseStack.mulPose(Axis.ZP.rotationDegrees(-15F * model.getReloadRotate() * model.getReloadRotate()));
                    poseStack.translate(0F, 0.075F * model.getReloadRotate(), 0F);
                    poseStack.translate(-2F * clipPosition / model.getType().getModelScale(), -0.3F * clipPosition / model.getType().getModelScale(),
                        0.5F * clipPosition / model.getType().getModelScale());
                }
                case RIFLE -> {
                    float ammoPosition = clipPosition * getNumBulletsInReload(model, animations);
                    int bulletNum = Mth.floor(ammoPosition);
                    float bulletProgress = ammoPosition - bulletNum;

                    poseStack.mulPose(Axis.YP.rotationDegrees(bulletProgress * 15F));
                    poseStack.mulPose(Axis.ZP.rotationDegrees(bulletProgress * 15F));
                    poseStack.translate(bulletProgress * -1F / model.getType().getModelScale(), 0F, bulletProgress * 0.5F / model.getType().getModelScale());
                }
                case CUSTOMRIFLE -> {
                    float maxBullets = getNumBulletsInReload(model, animations);
                    float ammoPosition = clipPosition * maxBullets;
                    int bulletNum = Mth.floor(ammoPosition);
                    float bulletProgress = ammoPosition - bulletNum;

                    poseStack.mulPose(Axis.YP.rotationDegrees(bulletProgress * model.getRotateClipVertical()));
                    poseStack.mulPose(Axis.ZP.rotationDegrees(bulletProgress * model.getRotateClipHorizontal()));
                    poseStack.mulPose(Axis.XP.rotationDegrees(bulletProgress * model.getTiltClip()));
                    poseStack.translate(bulletProgress * model.getTranslateClip().x / model.getType().getModelScale(), bulletProgress * model.getTranslateClip().y / model.getType().getModelScale(),
                        bulletProgress * model.getTranslateClip().z / model.getType().getModelScale());
                }
                case RIFLE_TOP, CUSTOMRIFLE_TOP -> {
                    float ammoPosition = clipPosition * getNumBulletsInReload(model, animations);
                    int bulletNum = Mth.floor(ammoPosition);
                    float bulletProgress = ammoPosition - bulletNum;

                    poseStack.mulPose(Axis.YP.rotationDegrees(bulletProgress * 55F));
                    poseStack.mulPose(Axis.ZP.rotationDegrees(bulletProgress * 95F));
                    poseStack.translate(bulletProgress * -0.1F / model.getType().getModelScale(), bulletProgress / model.getType().getModelScale(),
                        bulletProgress * 0.5F / model.getType().getModelScale());
                }
                case SHOTGUN, STRIKER, CUSTOMSHOTGUN, CUSTOMSTRIKER -> {
                    float maxBullets = getNumBulletsInReload(model, animations);
                    float ammoPosition = clipPosition * maxBullets;
                    int bulletNum = Mth.floor(ammoPosition);
                    float bulletProgress = ammoPosition - bulletNum;

                    poseStack.mulPose(Axis.ZP.rotationDegrees(bulletProgress * -30F));
                    poseStack.translate(bulletProgress * -0.5F * 1 / model.getType().getModelScale(), bulletProgress * -1F * 1 / model.getType().getModelScale(), 0F);
                }
                case CUSTOM -> {
                    // Staged reload allows you to change the animation route halfway through
                    if (effectiveReloadAnimationProgress > 0.5 && model.isStagedReload())
                    {
                        poseStack.mulPose(Axis.ZP.rotationDegrees(model.getStagedrotateClipVertical() * clipPosition));
                        poseStack.mulPose(Axis.YP.rotationDegrees(model.getStagedrotateClipHorizontal() * clipPosition));
                        poseStack.mulPose(Axis.XP.rotationDegrees(model.getStagedtiltClip() * clipPosition));
                        poseStack.translate(model.getStagedtranslateClip().x * clipPosition / model.getType().getModelScale(),
                            model.getStagedtranslateClip().y * clipPosition / model.getType().getModelScale(), model.getStagedtranslateClip().z * clipPosition / model.getType().getModelScale());
                    }
                    else
                    {
                        poseStack.mulPose(Axis.ZP.rotationDegrees(model.getRotateClipVertical() * clipPosition));
                        poseStack.mulPose(Axis.YP.rotationDegrees(model.getRotateClipHorizontal() * clipPosition));
                        poseStack.mulPose(Axis.XP.rotationDegrees(model.getTiltClip() * clipPosition));
                        poseStack.translate(model.getTranslateClip().x * clipPosition / model.getType().getModelScale(), model.getTranslateClip().y * clipPosition / model.getType().getModelScale(),
                            model.getTranslateClip().z * clipPosition / model.getType().getModelScale());
                    }
                }
                case END_LOADED, CUSTOMEND_LOADED -> {
                    float dYaw = (loadOnlyClipPosition > 0.5F ? loadOnlyClipPosition * 2F - 1F : 0F);
                    poseStack.mulPose(Axis.ZP.rotationDegrees(-45F * dYaw));
                    poseStack.translate(-getEndLoadedDistance(model, gripAttachment, stack) * dYaw, -0.5F * dYaw, 0F);

                    float xDisplacement = (loadOnlyClipPosition < 0.5F ? loadOnlyClipPosition * 2F : 1F);
                    poseStack.translate(getEndLoadedDistance(model, gripAttachment, stack) * xDisplacement, 0F, 0F);
                }
                case CROSSBOW -> {
                    float dYaw = (loadOnlyClipPosition > 0.5F ? loadOnlyClipPosition * 2F - 1F : 0F);
                    poseStack.mulPose(Axis.ZP.rotationDegrees(45F * dYaw));
                    poseStack.translate(-getEndLoadedDistance(model, gripAttachment, stack) * dYaw, 0.5F * dYaw, 0F);

                    float xDisplacement = (loadOnlyClipPosition < 0.5F ? loadOnlyClipPosition * 2F : 1F);
                    poseStack.translate(getEndLoadedDistance(model, gripAttachment, stack) * xDisplacement, 0F, 0F);
                }
                case BACK_LOADED, CUSTOMBACK_LOADED -> {
                    float dYaw = (loadOnlyClipPosition > 0.5F ? loadOnlyClipPosition * 2F - 1F : 0F);
                    poseStack.translate(getEndLoadedDistance(model, gripAttachment, stack) * dYaw, -0.5F * dYaw, 0F);

                    float xDisplacement = (loadOnlyClipPosition < 0.5F ? loadOnlyClipPosition * 2F : 1F);
                    poseStack.translate(-getEndLoadedDistance(model, gripAttachment, stack) * xDisplacement, 0F, 0F);
                }
                default -> {
                    // no-op
                }
            }
        }

        float effectiveReloadAnimationProgress = animations.getLastReloadAnimationProgress()
            + (animations.getReloadAnimationProgress() - animations.getLastReloadAnimationProgress()) * ClientPlatform.partialTick();
        boolean swapped = animations.isReloading() && effectiveReloadAnimationProgress >= Mth.clamp(model.getAmmoSwapAnimationTime(), 0F, 1F);
        int variant = ammoVariant(model, animations, stack, numRounds, swapped);
        if (model.isRotateAmmo())
        {
            // Tyrants and Plebeians rotating magazines turn as they empty and reset once the new one is in
            int maxRounds = maxRoundsInGun(stack);
            float rotation = maxRounds > 0 && !swapped ? (1F - (float) numRounds / maxRounds) * 360F * model.getRotateAmmoRevolutions() : 0F;
            poseStack.translate(model.getRevolverFlipPoint().x, model.getRevolverFlipPoint().y, model.getRevolverFlipPoint().z);
            poseStack.mulPose(Axis.YP.rotationDegrees(rotation));
            poseStack.translate(-model.getRevolverFlipPoint().x, -model.getRevolverFlipPoint().y, -model.getRevolverFlipPoint().z);
        }

        if (shouldRender && gripAttachment == null || !model.getType().getSecondaryFire(stack) || gripAttachment != null && gripAttachment.isHasSecondaryModeAnimations())
            model.render(model.getAmmoModel(variant), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);

        // Renders fullammo model for the rest of the reload animation once the magazines swap; keyframe-animated
        // (Tyrants and Plebeians) guns also keep it while loaded
        boolean keyframed = model.getType().getKeyframes().isEnabled();
        if (effectiveReloadAnimationProgress > Mth.clamp(model.getAmmoSwapAnimationTime(), 0F, 1F) && (animations.isReloading() || !keyframed)
            || keyframed && !animations.isReloading() && !animations.isGunEmpty() && numRounds > 0)
            model.render(model.getFullammoModel(variant), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);

        poseStack.popPose();
    }

    /** Ammo parts only shown while reloading (Tyrants and Plebeians), moved by their own keyframe bones. */
    // Passes the render state like the other part renderers in this class
    @SuppressWarnings("java:S107")
    private static void renderReloadOnlyAmmo(ModelGun model, @Nullable GunKeyframeAnimator.Frame keyframes, PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay,
        float red, float green, float blue, float alpha, float scale, EnumRenderPass renderPass)
    {
        poseStack.pushPose();
        if (keyframes != null)
            keyframes.applyPart(poseStack, EnumKeyframeBone.EXTRA_AMMO, model.getRevolverFlipPoint());
        model.render(model.getExtraAmmoModel(), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        poseStack.popPose();

        poseStack.pushPose();
        if (keyframes != null)
            keyframes.applyPart(poseStack, EnumKeyframeBone.PARTIAL_AMMO, model.getRevolverFlipPoint());
        model.render(model.getPartialAmmoModel(), poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        poseStack.popPose();
    }

    public static float getClipPosition(ModelGun model, ItemStack stack, float effectiveReloadAnimationProgress)
    {
        AttachmentType gripAttachment = model.getType().getGrip(stack);
        ModelAttachment gripModel = gripAttachment != null && ModelCache.getOrLoadTypeModel(gripAttachment) instanceof ModelAttachment attachment ? attachment : null;

        float tiltGunTime = model.getTiltGunTime();
        float unloadClipTime = model.getUnloadClipTime();
        float loadClipTime = model.getLoadClipTime();

        if (gripModel != null && model.getType().getSecondaryFire(stack))
        {
            tiltGunTime = gripModel.getTiltGunTime();
            unloadClipTime = gripModel.getUnloadClipTime();
            loadClipTime = gripModel.getLoadClipTime();
        }

        float clipPosition = 0F;
        if (effectiveReloadAnimationProgress > tiltGunTime && effectiveReloadAnimationProgress < tiltGunTime + unloadClipTime)
            clipPosition = (effectiveReloadAnimationProgress - tiltGunTime) / unloadClipTime;
        if (effectiveReloadAnimationProgress >= tiltGunTime + unloadClipTime && effectiveReloadAnimationProgress < tiltGunTime + unloadClipTime + loadClipTime)
            clipPosition = 1F - (effectiveReloadAnimationProgress - (tiltGunTime + unloadClipTime)) / loadClipTime;
        return clipPosition;
    }

    /** Get the end loaded distance, based on ammo type to reload */
    public static float getEndLoadedDistance(ModelGun model, @Nullable AttachmentType grip, ItemStack gunStack)
    {
        if (grip != null && model.getType().getSecondaryFire(gunStack) && ModelCache.getOrLoadTypeModel(grip) instanceof ModelAttachment gripModel)
            return gripModel.getEndLoadedAmmoDistance();
        else
            return model.getEndLoadedAmmoDistance();
    }

    /** Get the number of bullets to reload in animation, based on ammo type to reload */
    public static float getNumBulletsInReload(ModelGun model, GunAnimations animations)
    {
        // If this is a singles reload, we want to know the number of bullets already in the gun
        if (animations.isSinglesReload())
            return animations.getReloadAmmoCount();
        else
            return model.getNumBulletsInReloadAnimation();
    }

    public static float getReloadRotate(ModelGun model, GunAnimations animations)
    {
        float reloadRotate = 1F;

        // Snap to zero if reload is finished. Otherwise, weird behaviour.
        if (!animations.isReloading())
            return 0F;

        float effectiveReloadAnimationProgress = animations.getLastReloadAnimationProgress()
            + (animations.getReloadAnimationProgress() - animations.getLastReloadAnimationProgress()) * ClientPlatform.partialTick();

        if (effectiveReloadAnimationProgress < model.getTiltGunTime())
            reloadRotate = effectiveReloadAnimationProgress / model.getTiltGunTime();
        if (effectiveReloadAnimationProgress > model.getTiltGunTime() + model.getUnloadClipTime() + model.getLoadClipTime())
            reloadRotate = 1F - (effectiveReloadAnimationProgress - (model.getTiltGunTime() + model.getUnloadClipTime() + model.getLoadClipTime())) / model.getUntiltGunTime();

        return reloadRotate;
    }

    private static void renderFlash(ModelGun model, ItemStack item, GunAnimations animations, @Nullable ItemDisplayContext context, PoseStack poseStack, MultiBufferSource buffer, int packedOverlay)
    {
        AttachmentType barrelAttachment = model.getType().getBarrel(item);
        ModelAttachment barrelModel = barrelAttachment != null && ModelCache.getOrLoadTypeModel(barrelAttachment) instanceof ModelAttachment attachment ? attachment : null;
        boolean flashCoordinates = StringUtils.isNotBlank(model.getType().getFlashModelClassName());
        Vector3f point = MuzzleFlashRenderer.muzzlePosition(model, barrelModel, flashCoordinates);
        float modelScale = model.getType().getModelScale();
        if (context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND)
        {
            boolean leftHand = context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
            LivingEntity holder = holder(false);
            if (holder != null)
                RenderedMuzzles.thirdPerson(holder, hand(holder, leftHand), isArmRaised(leftHand), poseStack, point.x * modelScale, point.y * modelScale, point.z * modelScale);
        }
        if (context != null && context.firstPerson())
            WeaponShotEffects.firstPersonMuzzle(model.getType(), context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND, poseStack, point.x * modelScale, point.y * modelScale, point.z * modelScale);
        if (animations.getMuzzleFlashTime() <= 0 || model.getType().getSecondaryFire(item) || barrelAttachment != null && barrelAttachment.isDisableMuzzleFlash())
            return;

        ModelBase flash = MuzzleFlashRenderer.select(model.getType(), false);
        if (flash == null)
            return;
        poseStack.pushPose();
        poseStack.translate(point.x * modelScale, point.y * modelScale, point.z * modelScale);
        MuzzleFlashRenderer.render(flash, model.getType(), animations.getFlashInt(), modelScale * model.getFlashScale(), poseStack, buffer, packedOverlay);
        poseStack.popPose();
    }

    private static void renderAttachmentAmmo(ModelGun model, ItemStack stack, GunAnimations animations, int numRounds, PoseStack poseStack, MultiBufferSource buffer, int packedLight,
        int packedOverlay)
    {
        AttachmentType gripAttachment = model.getType().getGrip(stack);
        ItemStack gripItemStack = model.getType().getGripItemStack(stack);

        if (gripAttachment != null && !gripAttachment.isHasSecondaryModeAnimations()
            && GunHandlingTiming.attachmentVisible(gripAttachment.isRenderOnlyOnMode(), model.getType().getSecondaryFire(stack), animations.getSecondarySwitchRemaining() > 0)
            && ModelCache.getOrLoadTypeModel(gripAttachment) instanceof ModelAttachment gripModel)
        {
            int color = gripAttachment.getColour();
            float red = (color >> 16 & 255) / 255F;
            float green = (color >> 8 & 255) / 255F;
            float blue = (color & 255) / 255F;
            float modelScale = gripAttachment.getModelScale();
            ResourceLocation ammoTexture = gripAttachment.getPaintjob(gripItemStack).getTexture();

            if (shouldRenderAmmo(animations, model.getAnimationType(), numRounds) || !model.getType().getSecondaryFire(stack))
            {
                boolean translucent = ModClientConfig.get().useTranslucentRendering(gripAttachment);
                boolean cull = useCulling(gripAttachment, poseStack);
                for (EnumRenderPass renderPass : ModelCache.getRenderPasses(gripModel))
                    gripModel.renderAttachmentAmmo(poseStack, buffer.getBuffer(renderPass.getRenderType(ammoTexture, translucent, cull)), packedLight, packedOverlay, red, green, blue, 1F, modelScale,
                        renderPass);
            }
        }
    }

    private static void renderCasingEjection(ModelGun model, GunAnimations animations, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay)
    {
        if (!ModClientConfig.get().showCasingEjections || model.getType() == null || !model.getType().isEjectCasings())
            return;

        ModelCasing casing = ModelCache.getOrLoadCasingModel(model.getType());
        if (casing != null)
        {
            float casingProg = (animations.getLastCasingStage() + (animations.getCasingStage() - animations.getLastCasingStage()) * ClientPlatform.partialTick()) / model.getCasingAnimTime();
            if (casingProg >= 1)
                casingProg = 0;
            float moveX = model.getCasingAnimDistance().x + (animations.getCasingRandom().x * model.getCasingAnimSpread().x);
            float moveY = model.getCasingAnimDistance().y + (animations.getCasingRandom().y * model.getCasingAnimSpread().y);
            float moveZ = model.getCasingAnimDistance().z + (animations.getCasingRandom().z * model.getCasingAnimSpread().z);
            poseStack.pushPose();
            poseStack.scale(model.getCaseScale(), model.getCaseScale(), model.getCaseScale());
            poseStack.translate(model.getCasingAttachPoint().x + (casingProg * moveX), model.getCasingAttachPoint().y + (casingProg * moveY), model.getCasingAttachPoint().z + (casingProg * moveZ));
            poseStack.mulPose(Axis.of(new org.joml.Vector3f(model.getCasingRotateVector().x, model.getCasingRotateVector().y, model.getCasingRotateVector().z)).rotationDegrees(casingProg * 180));
            ResourceLocation casingTexture = model.getType().getCasingTexture();
            boolean translucent = ModClientConfig.get().useTranslucentRendering(model.getType());
            boolean cull = useCulling(model.getType(), poseStack);
            for (EnumRenderPass renderPass : ModelCache.getRenderPasses(casing))
                casing.renderCasing(poseStack, buffer.getBuffer(renderPass.getRenderType(casingTexture, translucent, cull)), packedLight, packedOverlay, 1F, 1F, 1F, 1F, 1F, renderPass);
            poseStack.popPose();
        }
    }

    @SuppressWarnings("java:S107") // Matches the other render helpers, which pass the render state explicitly
    private static void renderCustomAttachments(ModelGun model, ItemStack item, GunAnimations animations, @Nullable GunKeyframeAnimator.Frame keyframes, PoseStack poseStack,
        MultiBufferSource buffer, int packedLight, int packedOverlay)
    {
        float smoothing = ClientPlatform.partialTick();

        ItemStack scopeItemStack = model.getType().getScopeItemStack(item);
        ItemStack barrelItemStack = model.getType().getBarrelItemStack(item);
        ItemStack stockItemStack = model.getType().getStockItemStack(item);
        ItemStack gripItemStack = model.getType().getGripItemStack(item);
        ItemStack gadgetItemStack = model.getType().getGadgetItemStack(item);
        ItemStack slideItemStack = model.getType().getSlideItemStack(item);
        ItemStack pumpItemStack = model.getType().getPumpItemStack(item);
        ItemStack accessoryItemStack = model.getType().getAccessoryItemStack(item);

        List<AttachmentType> attachments = model.getType().getCurrentAttachments(item);
        boolean toggledOn = model.getType().isToggledOn(item);
        // Get all the attachments that we may need to render
        for (AttachmentType attachment : attachments)
        {
            // The parts of a weapon are drawn with it.
            if (attachment.isPart() || attachment.getEnumAttachmentType() == EnumAttachmentType.GRIP
                && !GunHandlingTiming.attachmentVisible(attachment.isRenderOnlyOnMode(), model.getType().getSecondaryFire(item), animations.getSecondarySwitchRemaining() > 0))
                continue;
            poseStack.pushPose();

            switch (attachment.getEnumAttachmentType())
            {
                case SIGHTS :
                    preRenderAttachment(attachment, model.getScopeAttachPoint(), poseStack, model.getType().getModelScale());
                    if (model.isScopeIsOnBreakAction() && keyframes != null && keyframes.partsAnimated())
                    {
                        // Tyrants and Plebeians pivots the scope bone about the break point, offset by two units
                        keyframes.applyPart(poseStack, EnumKeyframeBone.ATTACHMENT_SCOPE, new Vector3f(model.getBarrelBreakPoint().x - model.getScopeAttachPoint().x + 2F,
                            model.getBarrelBreakPoint().y - model.getScopeAttachPoint().y, model.getBarrelBreakPoint().z - model.getScopeAttachPoint().z));
                    }
                    else if (model.isScopeIsOnBreakAction())
                    {
                        poseStack.translate(model.getBarrelBreakPoint().x, model.getBarrelBreakPoint().y, model.getBarrelBreakPoint().z);
                        poseStack.mulPose(Axis.ZP.rotationDegrees(getReloadRotate(model, animations) * -model.getBreakAngle()));
                        poseStack.translate(-model.getBarrelBreakPoint().x, -model.getBarrelBreakPoint().y, -model.getBarrelBreakPoint().z);
                    }
                    if (model.isScopeIsOnSlide())
                        poseStack.translate(-(animations.getLastGunSlide() + (animations.getGunSlide() - animations.getLastGunSlide()) * smoothing) * model.getGunSlideDistance(), 0F, 0F);
                    renderAttachment(attachment, scopeItemStack, poseStack, buffer, packedLight, packedOverlay, toggledOn);
                    break;
                case GRIP :
                    preRenderAttachment(attachment, model.getGripAttachPoint(), poseStack, model.getType().getModelScale());
                    if (attachment.isHasSecondaryModeAnimations() || model.getType().isBayonetMode(item))
                        renderAnimatedGrip(model, keyframes, attachment, gripItemStack, poseStack, buffer, packedLight, packedOverlay);
                    if (model.isGripIsOnPump())
                        poseStack.translate(-(1 - Math.abs(animations.getLastPumped() + (animations.getPumped() - animations.getLastPumped()) * smoothing)) * model.getPumpHandleDistance(), 0F, 0F);
                    renderAttachment(attachment, gripItemStack, poseStack, buffer, packedLight, packedOverlay, toggledOn);
                    break;
                case BARREL :
                    preRenderAttachment(attachment, model.getBarrelAttachPoint(), poseStack, model.getType().getModelScale());
                    renderAttachment(attachment, barrelItemStack, poseStack, buffer, packedLight, packedOverlay, toggledOn);
                    break;
                case STOCK :
                    preRenderAttachment(attachment, model.getStockAttachPoint(), poseStack, model.getType().getModelScale());
                    renderAttachment(attachment, stockItemStack, poseStack, buffer, packedLight, packedOverlay, toggledOn);
                    break;
                case SLIDE :
                    preRenderAttachment(attachment, model.getSlideAttachPoint(), poseStack, model.getType().getModelScale());
                    poseStack.translate(-(animations.getLastGunSlide() + (animations.getGunSlide() - animations.getLastGunSlide()) * smoothing) * model.getGunSlideDistance(), 0F, 0F);
                    renderAttachment(attachment, slideItemStack, poseStack, buffer, packedLight, packedOverlay, toggledOn);
                    break;
                case GADGET :
                    preRenderAttachment(attachment, model.getGadgetAttachPoint(), poseStack, model.getType().getModelScale());
                    if (model.isGadgetIsOnPump())
                        poseStack.translate(-(1 - Math.abs(animations.getLastPumped() + (animations.getPumped() - animations.getLastPumped()) * smoothing)) * model.getPumpHandleDistance(), 0F, 0F);
                    renderAttachment(attachment, gadgetItemStack, poseStack, buffer, packedLight, packedOverlay, toggledOn);
                    break;
                case ACCESSORY :
                    preRenderAttachment(attachment, model.getAccessoryAttachPoint(), poseStack, model.getType().getModelScale());
                    renderAttachment(attachment, accessoryItemStack, poseStack, buffer, packedLight, packedOverlay, toggledOn);
                    break;
                case PUMP :
                    preRenderAttachment(attachment, model.getPumpAttachPoint(), poseStack, model.getType().getModelScale());
                    poseStack.translate(-(1 - Math.abs(animations.getLastPumped() + (animations.getPumped() - animations.getLastPumped()) * smoothing)) * model.getPumpHandleDistance(), 0F, 0F);
                    renderAttachment(attachment, pumpItemStack, poseStack, buffer, packedLight, packedOverlay, toggledOn);
                    break;
                default :
                    break;
            }
            poseStack.popPose();
        }
    }

    /**
     * A grip with secondary-mode animations, or a mounted bayonet: the grip moves by its keyframe bone, and its ammo is drawn here,
     * in the grip's space, moved by its own bone, instead of with the gun's ammo.
     */
    @SuppressWarnings("java:S107") // Matches the other render helpers, which pass the render state explicitly
    private static void renderAnimatedGrip(ModelGun model, @Nullable GunKeyframeAnimator.Frame keyframes, AttachmentType grip, ItemStack gripStack, PoseStack poseStack, MultiBufferSource buffer,
        int packedLight, int packedOverlay)
    {
        if (keyframes != null)
            keyframes.applyPart(poseStack, EnumKeyframeBone.ATTACHMENT_GRIP, model.getGripAttachPoint());
        if (!grip.isHasSecondaryModeAnimations() || !(ModelCache.getOrLoadTypeModel(grip) instanceof ModelAttachment gripModel))
            return;

        poseStack.pushPose();
        if (keyframes != null)
            keyframes.applyPart(poseStack, EnumKeyframeBone.ATTACHMENT_AMMO, model.getGripAttachPoint());
        int color = grip.getColour();
        float red = (color >> 16 & 255) / 255F;
        float green = (color >> 8 & 255) / 255F;
        float blue = (color & 255) / 255F;
        ResourceLocation ammoTexture = grip.getPaintjob(gripStack).getTexture();
        boolean translucent = ModClientConfig.get().useTranslucentRendering(grip);
        boolean cull = useCulling(grip, poseStack);
        for (EnumRenderPass renderPass : ModelCache.getRenderPasses(gripModel))
            gripModel.renderAttachmentAmmo(poseStack, buffer.getBuffer(renderPass.getRenderType(ammoTexture, translucent, cull)), packedLight, packedOverlay, red, green, blue, 1F, 1F, renderPass);
        poseStack.popPose();
    }

    private static void preRenderAttachment(AttachmentType attachment, Vector3f attachPoint, PoseStack poseStack, float gunModelScale)
    {
        float modelScale = attachment.getModelScale();
        poseStack.translate(attachPoint.x * gunModelScale, attachPoint.y * gunModelScale, attachPoint.z * gunModelScale);
        poseStack.scale(modelScale, modelScale, modelScale);
    }

    public static void renderAttachment(AttachmentType attachment, ItemStack stack, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay)
    {
        renderAttachment(attachment, stack, poseStack, buffer, packedLight, packedOverlay, true);
    }

    /** {@code toggledOn} is the gun's toggle state; it hides the attachment's toggle parts while switched off */
    public static void renderAttachment(AttachmentType attachment, ItemStack stack, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay, boolean toggledOn)
    {
        if (ModelCache.getOrLoadTypeModel(attachment) instanceof ModelAttachment modelAttachment)
        {
            int color = attachment.getColour();
            float red = (color >> 16 & 255) / 255F;
            float green = (color >> 8 & 255) / 255F;
            float blue = (color & 255) / 255F;
            ResourceLocation attachmentTexture = attachment.getPaintjob(stack).getTexture();
            boolean translucent = ModClientConfig.get().useTranslucentRendering(modelAttachment.getType());
            boolean cull = useCulling(modelAttachment.getType(), poseStack);
            for (EnumRenderPass renderPass : ModelCache.getRenderPasses(modelAttachment))
                modelAttachment.renderAttachment(poseStack, buffer.getBuffer(renderPass.getRenderType(attachmentTexture, translucent, cull)), packedLight, packedOverlay, red, green, blue, 1F, 1F,
                    renderPass, toggledOn);
        }
    }

    /** Draws an arm of the player on the gun, as the player's species has it. */
    private static void renderPlayerArm(LocalPlayer player, PlayerModel<AbstractClientPlayer> playerModel, HumanoidArm side, PoseStack poseStack, MultiBufferSource buffer, int packedLight)
    {
        ModelPart arm = side == HumanoidArm.LEFT ? playerModel.leftArm : playerModel.rightArm;
        if (!Species.hidesBody(player))
            arm.render(poseStack, buffer.getBuffer(RenderType.entitySolid(ClientPlatform.skinTexture(player))), packedLight, OverlayTexture.NO_OVERLAY);
        SpeciesModels.renderArm(player, side, arm, poseStack, buffer, packedLight);
    }

    private static void renderFirstPersonArm(ModelGun model, GunAnimations anim, @Nullable GunKeyframeAnimator.Frame keyframes, PoseStack poseStack, MultiBufferSource buffer, int packedLight)
    {
        if (!ModClientConfig.get().enableArms || !model.isHasArms())
            return;

        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null)
            return;

        float smoothing = ClientPlatform.partialTick();
        PlayerRenderer playerRenderer = (PlayerRenderer) mc.getEntityRenderDispatcher().getRenderer(player);
        PlayerModel<AbstractClientPlayer> playerModel = playerRenderer.getModel();

        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);

        playerModel.rightArmPose = HumanoidModel.ArmPose.EMPTY;
        playerModel.leftArmPose = HumanoidModel.ArmPose.EMPTY;
        playerModel.crouching = false;
        playerModel.swimAmount = 0.0F;
        playerModel.attackTime = 0.0F;
        playerModel.setupAnim(player, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);

        poseStack.pushPose();
        if (placeKeyframeArm(keyframes, true, poseStack))
        {
            // Placed by its keyframe animation
        }
        else if (!anim.isReloading() && model.isRighthandPump())
            renderArmPump(model, anim, smoothing, model.getRightArmRot(), model.getRightArmPos(), poseStack);
        else if (anim.getCharged() < 0.9 && model.isLeftHandAmmo() && model.isRightHandCharge() && anim.getCharged() != -1.0F)
            renderArmCharge(model, anim, smoothing, model.getRightArmChargeRot(), model.getRightArmChargePos(), poseStack);
        else if (anim.getPumped() < 0.9 && model.isRightHandBolt() && model.isLeftHandAmmo())
            renderArmBolt(model, anim, smoothing, model.getRightArmChargeRot(), model.getRightArmChargePos(), poseStack);
        else if (!anim.isReloading())
            renderArmRest(model, keyframes, true, model.getRightArmRot(), model.getRightArmPos(), poseStack);
        else
            renderArmDefault(model, model.getRightArmReloadRot(), model.getRightArmReloadPos(), poseStack);
        poseStack.scale(model.getRightArmScale().x, model.getRightArmScale().y, model.getRightArmScale().z);
        if (!model.isRightHandAmmo())
            renderPlayerArm(player, playerModel, HumanoidArm.RIGHT, poseStack, buffer, packedLight);
        poseStack.popPose();

        poseStack.pushPose();
        if (placeKeyframeArm(keyframes, false, poseStack))
        {
            // Placed by its keyframe animation
        }
        else if (!anim.isReloading() && model.isLefthandPump())
            renderArmPump(model, anim, smoothing, model.getLeftArmRot(), model.getLeftArmPos(), poseStack);
        else if (anim.getCharged() < 0.9 && model.isRightHandCharge() && model.isLeftHandAmmo() && anim.getCharged() != -1.0F)
            renderArmCharge(model, anim, smoothing, model.getLeftArmChargeRot(), model.getLeftArmChargePos(), poseStack);
        else if (anim.getPumped() < 0.9 && model.isRightHandBolt() && model.isLeftHandAmmo())
            renderArmBolt(model, anim, smoothing, model.getLeftArmChargeRot(), model.getLeftArmChargePos(), poseStack);
        else if (!anim.isReloading())
            renderArmRest(model, keyframes, false, model.getLeftArmRot(), model.getLeftArmPos(), poseStack);
        else
            renderArmDefault(model, model.getLeftArmReloadRot(), model.getLeftArmReloadPos(), poseStack);
        poseStack.scale(model.getLeftArmScale().x, model.getLeftArmScale().y, model.getLeftArmScale().z);
        if (!model.isLeftHandAmmo())
            renderPlayerArm(player, playerModel, HumanoidArm.LEFT, poseStack, buffer, packedLight);
        poseStack.popPose();
    }

    private static void renderAnimArm(ModelGun model, GunAnimations animations, @Nullable GunKeyframeAnimator.Frame keyframes, PoseStack poseStack, MultiBufferSource buffer, int packedLight)
    {
        if (!ModClientConfig.get().enableArms || !model.isHasArms())
            return;

        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null)
            return;

        float smoothing = ClientPlatform.partialTick();
        PlayerRenderer playerRenderer = (PlayerRenderer) mc.getEntityRenderDispatcher().getRenderer(player);
        PlayerModel<AbstractClientPlayer> playerModel = playerRenderer.getModel();

        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);

        playerModel.rightArmPose = HumanoidModel.ArmPose.EMPTY;
        playerModel.leftArmPose = HumanoidModel.ArmPose.EMPTY;
        playerModel.crouching = false;
        playerModel.swimAmount = 0.0F;
        playerModel.attackTime = 0.0F;
        playerModel.setupAnim(player, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);

        poseStack.pushPose();
        poseStack.scale(1F / model.getType().getModelScale(), 1F / model.getType().getModelScale(), 1F / model.getType().getModelScale());

        poseStack.pushPose();
        float effectiveReloadAnimationProgress = animations.getLastReloadAnimationProgress() + (animations.getReloadAnimationProgress() - animations.getLastReloadAnimationProgress()) * smoothing;
        if (placeKeyframeArm(keyframes, true, poseStack))
        {
            // Placed by its keyframe animation
        }
        else if (animations.getCharged() < 0.9 && model.isRightHandCharge() && model.isRightHandAmmo() && animations.getCharged() != -1.0F)
            renderArmPump(model, animations, smoothing, model.getRightArmRot(), model.getRightArmPos(), poseStack);
        else if (animations.getPumped() < 0.9 && model.isRightHandBolt() && model.isRightHandAmmo())
            renderArmBolt(model, animations, smoothing, model.getRightArmChargeRot(), model.getRightArmChargePos(), poseStack);
        else if (!animations.isReloading())
            renderArmRest(model, keyframes, true, model.getRightArmRot(), model.getRightArmPos(), poseStack);
        else
            renderArmDefault(model, model.getRightArmReloadRot(), model.getRightArmReloadPos(), poseStack);
        poseStack.scale(model.getRightArmScale().x, model.getRightArmScale().y, model.getRightArmScale().z);
        if (model.isRightHandAmmo())
            renderPlayerArm(player, playerModel, HumanoidArm.RIGHT, poseStack, buffer, packedLight);
        poseStack.popPose();

        poseStack.pushPose();
        if (placeKeyframeArm(keyframes, false, poseStack))
        {
            // Placed by its keyframe animation
        }
        else if (animations.getCharged() < 0.9 && model.isLeftHandCharge() && model.isLeftHandAmmo() && animations.getCharged() != -1.0F)
            renderArmCharge(model, animations, smoothing, model.getLeftArmChargeRot(), model.getLeftArmChargePos(), poseStack);
        else if (!animations.isReloading() && model.isLefthandPump())
            renderArmPump(model, animations, smoothing, model.getLeftArmRot(), model.getLeftArmPos(), poseStack);
        else if (!animations.isReloading())
            renderAmmoHandLeftArmRest(model, keyframes, poseStack);
        else if (effectiveReloadAnimationProgress < 0.5 && model.getStagedleftArmReloadPos().x != 0)
            renderArmDefault(model, model.getLeftArmReloadRot(), model.getLeftArmReloadPos(), poseStack);
        else if (effectiveReloadAnimationProgress > 0.5 && model.getStagedleftArmReloadPos().x != 0)
            renderArmDefault(model, model.getStagedleftArmReloadRot(), model.getStagedleftArmReloadPos(), poseStack);
        else
        {
            ItemStack stack = player.getMainHandItem();
            float clipPosition = getClipPosition(model, stack, effectiveReloadAnimationProgress);
            renderArmDefault(model, model.getLeftArmReloadRot(), model.getLeftArmReloadPos(), poseStack);

            AttachmentType gripAttachment = model.getType().getGrip(stack);
            float loadOnlyClipPosition = Math.max(0F, Math.min(1F, 1F - ((effectiveReloadAnimationProgress - model.getTiltGunTime()) / (model.getUnloadClipTime() + model.getLoadClipTime()))));

            // Rotate the gun dependent on the animation type
            switch (model.getAnimationType())
            {
                case BREAK_ACTION, CUSTOMBREAK_ACTION -> {
                    poseStack.translate(model.getBarrelBreakPoint().x, model.getBarrelBreakPoint().y, model.getBarrelBreakPoint().z);
                    poseStack.mulPose(Axis.ZP.rotationDegrees(model.getReloadRotate() * -model.getBreakAngle()));
                    poseStack.translate(-model.getBarrelBreakPoint().x, -model.getBarrelBreakPoint().y, -model.getBarrelBreakPoint().z);
                    poseStack.translate(-model.getBreakActionAmmoDistance() * clipPosition / model.getType().getModelScale(), 0F, 0F);
                }
                case REVOLVER, CUSTOMREVOLVER -> {
                    poseStack.translate(model.getRevolverFlipPoint().x, model.getRevolverFlipPoint().y, model.getRevolverFlipPoint().z);
                    poseStack.mulPose(Axis.XP.rotationDegrees(model.getReloadRotate() * model.getRevolverFlipAngle()));
                    poseStack.translate(-model.getRevolverFlipPoint().x, -model.getRevolverFlipPoint().y, -model.getRevolverFlipPoint().z);
                    poseStack.translate(-1F * clipPosition / model.getType().getModelScale(), 0F, 0F);
                }
                case REVOLVER2, CUSTOMREVOLVER2 -> {
                    poseStack.translate(model.getRevolver2FlipPoint().x, model.getRevolver2FlipPoint().y, model.getRevolver2FlipPoint().z);
                    poseStack.mulPose(Axis.XP.rotationDegrees(model.getReloadRotate() * model.getRevolver2FlipAngle()));
                    poseStack.translate(-model.getRevolver2FlipPoint().x, -model.getRevolver2FlipPoint().y, -model.getRevolver2FlipPoint().z);
                    poseStack.translate(-1F * clipPosition / model.getType().getModelScale(), 0F, 0F);
                }
                case BOTTOM_CLIP, CUSTOMBOTTOM_CLIP -> {
                    poseStack.mulPose(Axis.ZP.rotationDegrees(-180F * clipPosition));
                    poseStack.mulPose(Axis.XP.rotationDegrees(60F * clipPosition));
                    poseStack.translate(0.5F * clipPosition / model.getType().getModelScale(), 0F, 0F);
                }
                case PISTOL_CLIP, CUSTOMPISTOL_CLIP -> {
                    poseStack.mulPose(Axis.ZP.rotationDegrees(-90F * clipPosition * clipPosition));
                    poseStack.translate(0F, -1F * clipPosition / model.getType().getModelScale(), 0F);
                }
                case ALT_PISTOL_CLIP, CUSTOMALT_PISTOL_CLIP -> {
                    poseStack.mulPose(Axis.ZP.rotationDegrees(5F * clipPosition));
                    poseStack.translate(0F, -3F * clipPosition / model.getType().getModelScale(), 0F);
                }
                case SIDE_CLIP, CUSTOMSIDE_CLIP -> {
                    poseStack.mulPose(Axis.YP.rotationDegrees(180F * clipPosition));
                    poseStack.mulPose(Axis.YP.rotationDegrees(60F * clipPosition));
                    poseStack.translate(0.5F * clipPosition / model.getType().getModelScale(), 0F, 0F);
                }
                case BULLPUP, CUSTOMBULLPUP -> {
                    poseStack.mulPose(Axis.ZP.rotationDegrees(-150F * clipPosition));
                    poseStack.mulPose(Axis.XP.rotationDegrees(60F * clipPosition));
                    poseStack.translate(clipPosition, -0.5F * clipPosition / model.getType().getModelScale(), 0F);
                }
                case P90, CUSTOMP90 -> {
                    poseStack.mulPose(Axis.ZP.rotationDegrees(-15F * model.getReloadRotate() * model.getReloadRotate()));
                    poseStack.translate(0F, 0.075F * model.getReloadRotate(), 0F);
                    poseStack.translate(-2F * clipPosition / model.getType().getModelScale(), -0.3F * clipPosition / model.getType().getModelScale(),
                        0.5F * clipPosition / model.getType().getModelScale());
                }
                case RIFLE -> {
                    float ammoPosition = clipPosition * getNumBulletsInReload(model, animations);
                    int bulletNum = Mth.floor(ammoPosition);
                    float bulletProgress = ammoPosition - bulletNum;

                    poseStack.mulPose(Axis.YP.rotationDegrees(bulletProgress * 15F));
                    poseStack.mulPose(Axis.ZP.rotationDegrees(bulletProgress * 15F));
                    poseStack.translate(bulletProgress * -1F / model.getType().getModelScale(), 0F, bulletProgress * 0.5F / model.getType().getModelScale());
                }
                case CUSTOMRIFLE -> {
                    float maxBullets = getNumBulletsInReload(model, animations);
                    float ammoPosition = clipPosition * maxBullets;
                    int bulletNum = Mth.floor(ammoPosition);
                    float bulletProgress = ammoPosition - bulletNum;

                    poseStack.mulPose(Axis.YP.rotationDegrees(bulletProgress * model.getRotateClipVertical()));
                    poseStack.mulPose(Axis.ZP.rotationDegrees(bulletProgress * model.getRotateClipHorizontal()));
                    poseStack.mulPose(Axis.XP.rotationDegrees(bulletProgress * model.getTiltClip()));
                    poseStack.translate(bulletProgress * model.getTranslateClip().x / model.getType().getModelScale(), bulletProgress * model.getTranslateClip().y / model.getType().getModelScale(),
                        bulletProgress * model.getTranslateClip().z / model.getType().getModelScale());
                }
                case RIFLE_TOP, CUSTOMRIFLE_TOP -> {
                    float ammoPosition = clipPosition * getNumBulletsInReload(model, animations);
                    int bulletNum = Mth.floor(ammoPosition);
                    float bulletProgress = ammoPosition - bulletNum;

                    poseStack.mulPose(Axis.YP.rotationDegrees(bulletProgress * 55F));
                    poseStack.mulPose(Axis.ZP.rotationDegrees(bulletProgress * 95F));
                    poseStack.translate(bulletProgress * -0.1F / model.getType().getModelScale(), bulletProgress / model.getType().getModelScale(),
                        bulletProgress * 0.5F / model.getType().getModelScale());
                }
                case SHOTGUN, STRIKER, CUSTOMSHOTGUN, CUSTOMSTRIKER -> {
                    float maxBullets = getNumBulletsInReload(model, animations);
                    float ammoPosition = clipPosition * maxBullets;
                    int bulletNum = Mth.floor(ammoPosition);
                    float bulletProgress = ammoPosition - bulletNum;

                    poseStack.mulPose(Axis.ZP.rotationDegrees(bulletProgress * -30F));
                    poseStack.translate(bulletProgress * -0.5F * 1 / model.getType().getModelScale(), bulletProgress * -1F * 1 / model.getType().getModelScale(), 0F);
                }
                case CUSTOM -> {
                    // Staged reload allows you to change the animation route halfway through
                    if (effectiveReloadAnimationProgress > 0.5 && model.isStagedReload())
                    {
                        poseStack.mulPose(Axis.ZP.rotationDegrees(model.getStagedrotateClipVertical() * clipPosition));
                        poseStack.mulPose(Axis.YP.rotationDegrees(model.getStagedrotateClipHorizontal() * clipPosition));
                        poseStack.mulPose(Axis.XP.rotationDegrees(model.getStagedtiltClip() * clipPosition));
                        poseStack.translate(model.getStagedtranslateClip().x * clipPosition / model.getType().getModelScale(),
                            model.getStagedtranslateClip().y * clipPosition / model.getType().getModelScale(), model.getStagedtranslateClip().z * clipPosition / model.getType().getModelScale());
                    }
                    else
                    {
                        poseStack.mulPose(Axis.XP.rotationDegrees(-model.getRotateClipVertical() * clipPosition));
                        poseStack.mulPose(Axis.YP.rotationDegrees(model.getRotateClipHorizontal() * clipPosition));
                        poseStack.mulPose(Axis.ZP.rotationDegrees(model.getTiltClip() * clipPosition));
                        poseStack.translate(-model.getTranslateClip().z * clipPosition / model.getType().getModelScale(), model.getTranslateClip().y * clipPosition / model.getType().getModelScale(),
                            model.getTranslateClip().x * clipPosition / model.getType().getModelScale());
                    }
                }
                case END_LOADED, CUSTOMEND_LOADED -> {
                    float dYaw = (loadOnlyClipPosition > 0.5F ? loadOnlyClipPosition * 2F - 1F : 0F);
                    poseStack.mulPose(Axis.ZP.rotationDegrees(-45F * dYaw));
                    poseStack.translate(-getEndLoadedDistance(model, gripAttachment, stack) * dYaw, -0.5F * dYaw, 0F);

                    float xDisplacement = (loadOnlyClipPosition < 0.5F ? loadOnlyClipPosition * 2F : 1F);
                    poseStack.translate(getEndLoadedDistance(model, gripAttachment, stack) * xDisplacement, 0F, 0F);
                }
                case CROSSBOW -> {
                    float dYaw = (loadOnlyClipPosition > 0.5F ? loadOnlyClipPosition * 2F - 1F : 0F);
                    poseStack.mulPose(Axis.ZP.rotationDegrees(45F * dYaw));
                    poseStack.translate(-getEndLoadedDistance(model, gripAttachment, stack) * dYaw, 0.5F * dYaw, 0F);

                    float xDisplacement = (loadOnlyClipPosition < 0.5F ? loadOnlyClipPosition * 2F : 1F);
                    poseStack.translate(getEndLoadedDistance(model, gripAttachment, stack) * xDisplacement, 0F, 0F);
                }
                case BACK_LOADED, CUSTOMBACK_LOADED -> {
                    float dYaw = (loadOnlyClipPosition > 0.5F ? loadOnlyClipPosition * 2F - 1F : 0F);
                    poseStack.translate(getEndLoadedDistance(model, gripAttachment, stack) * dYaw, -0.5F * dYaw, 0F);

                    float xDisplacement = (loadOnlyClipPosition < 0.5F ? loadOnlyClipPosition * 2F : 1F);
                    poseStack.translate(-getEndLoadedDistance(model, gripAttachment, stack) * xDisplacement, 0F, 0F);
                }
                default -> {
                    // no-op
                }
            }
        }
        poseStack.scale(model.getLeftArmScale().x, model.getLeftArmScale().y, model.getLeftArmScale().z);
        if (model.isLeftHandAmmo())
            renderPlayerArm(player, playerModel, HumanoidArm.LEFT, poseStack, buffer, packedLight);
        poseStack.popPose();

        poseStack.popPose();
    }

    /**
     * Places an arm by the gun's keyframe animations: the draw or reload animation while one plays, else the bolt or
     * pump action animation while the action cycles.
     *
     * @return false when the arm is not keyframe animated right now and keeps its legacy placement
     */
    private static boolean placeKeyframeArm(@Nullable GunKeyframeAnimator.Frame keyframes, boolean rightArm, PoseStack poseStack)
    {
        if (keyframes == null)
            return false;
        if (keyframes.partsAnimated() && keyframes.armAnimated(rightArm))
        {
            // A reload, draw or mode switch owns the arm even when its animation is missing, like in Tyrants and Plebeians
            if (keyframes.playback() != null)
                GunKeyframeAnimator.applyArm(poseStack, keyframes.playback().animation(), rightArm, keyframes.playback().progress());
            return true;
        }
        if (keyframes.state() == GunKeyframeAnimator.Kind.RELOAD || !(rightArm ? keyframes.config().isRightArmAnimated() : keyframes.config().isLeftArmAnimated()))
            return false;
        KeyframeAnimation action = keyframes.config().getAnimation(keyframes.config().getActionAnimation());
        if (action == null || keyframes.actionProgress() < 0F)
            return false;
        GunKeyframeAnimator.applyArm(poseStack, action, rightArm, keyframes.actionProgress());
        return true;
    }

    /** The resting arm pose; keyframe-animated arms of models with {@code enableNewArm} use the keyframe convention. */
    private static void renderArmRest(ModelGun model, @Nullable GunKeyframeAnimator.Frame keyframes, boolean rightArm, Vector3f rotationPoint, Vector3f armPosition, PoseStack poseStack)
    {
        boolean animated = keyframes != null && (rightArm ? keyframes.config().isRightArmAnimated() : keyframes.config().isLeftArmAnimated());
        if (animated && model.isEnableNewArm())
            GunKeyframeAnimator.applyNewArmRest(poseStack, rotationPoint, armPosition, rightArm);
        else
            renderArmDefault(model, rotationPoint, armPosition, poseStack);
    }

    /**
     * Resting pose of a left arm attached to the ammo. Tyrants and Plebeians swaps the two conventions here compared with
     * every other arm; models made for it expect that, so it is kept.
     */
    private static void renderAmmoHandLeftArmRest(ModelGun model, @Nullable GunKeyframeAnimator.Frame keyframes, PoseStack poseStack)
    {
        boolean animated = keyframes != null && keyframes.config().isLeftArmAnimated();
        if (!animated && model.isEnableNewArm())
            GunKeyframeAnimator.applyNewArmRest(poseStack, model.getLeftArmRot(), model.getLeftArmPos(), false);
        else
            renderArmDefault(model, model.getLeftArmRot(), model.getLeftArmPos(), poseStack);
    }

    // right hand pump action animation
    private static void renderArmPump(ModelGun model, GunAnimations anim, float smoothing, Vector3f rotationPoint, Vector3f armPosition, PoseStack poseStack)
    {
        poseStack.translate(-(armPosition.x - Math.abs(anim.getLastPumped() + (anim.getPumped() - anim.getLastPumped()) * smoothing) / model.getPumpModifier()), armPosition.y, armPosition.z);
        handleRotate(rotationPoint, model, poseStack);
    }

    // This moves the right hand if leftHandAmmo & handCharge are true (For left hand reload with right hand charge)
    private static void renderArmCharge(ModelGun model, GunAnimations anim, float smoothing, Vector3f rotationPoint, Vector3f armPosition, PoseStack poseStack)
    {
        handleRotate(rotationPoint, model, poseStack);
        poseStack.translate(-(armPosition.x - Math.abs(anim.getLastCharged() + (anim.getCharged() - anim.getLastCharged()) * smoothing) / model.getChargeModifier().x),
            -(armPosition.y - Math.abs(anim.getLastCharged() + (anim.getCharged() - anim.getLastCharged()) * smoothing) / model.getChargeModifier().y),
            -(armPosition.z - Math.abs(anim.getLastCharged() + (anim.getCharged() - anim.getLastCharged()) * smoothing) / model.getChargeModifier().z));
    }

    // This moves the right hand if leftHandAmmo & handBolt are true (For left hand reload with right hand bolt action)
    private static void renderArmBolt(ModelGun model, GunAnimations anim, float smoothing, Vector3f rotationPoint, Vector3f armPosition, PoseStack poseStack)
    {
        handleRotate(rotationPoint, model, poseStack);
        poseStack.translate(armPosition.x + Math.abs(anim.getLastPumped() + (anim.getPumped() - anim.getLastPumped()) * smoothing) / model.getChargeModifier().x,
            armPosition.y + Math.abs(anim.getLastPumped() + (anim.getPumped() - anim.getLastPumped()) * smoothing) / model.getChargeModifier().y,
            -(armPosition.z - Math.abs(anim.getLastCharged() + (anim.getCharged() - anim.getLastCharged()) * smoothing) / model.getChargeModifier().z));
    }

    private static void renderArmDefault(ModelGun model, Vector3f rotationPoint, Vector3f armPosition, PoseStack poseStack)
    {
        handleRotate(rotationPoint, model, poseStack);
        poseStack.translate(armPosition.x, armPosition.y, armPosition.z);
    }

    private static void handleRotate(Vector3f rotationPoint, ModelGun model, PoseStack poseStack)
    {
        if (model.isEasyArms())
            poseStack.translate(0.4F * model.getArmScale().getX(), 0.75F * model.getArmScale().getY(), -0F * model.getArmScale().getZ());
        poseStack.mulPose(Axis.YP.rotationDegrees(rotationPoint.y));
        poseStack.mulPose(Axis.ZP.rotationDegrees(rotationPoint.z));
        poseStack.mulPose(Axis.XP.rotationDegrees(rotationPoint.x));
        if (model.isEasyArms())
            poseStack.translate(-0.4F * model.getArmScale().getX(), -0.75F * model.getArmScale().getY(), 0F * model.getArmScale().getZ());
    }
}
