package com.flansmodultimate.compat.customnpcs;

import com.flansmodultimate.common.species.SpeciesOptions;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.client.parts.ModelPartWrapper;
import noppes.npcs.client.parts.MpmPart;
import noppes.npcs.client.parts.MpmPartAbstractClient;
import noppes.npcs.client.parts.MpmPartData;
import noppes.npcs.client.parts.MpmPartEyes;
import noppes.npcs.client.parts.MpmPartReader;
import noppes.npcs.client.parts.PartBehaviorType;
import noppes.npcs.client.parts.PartRenderType;
import noppes.npcs.constants.BodyPart;
import noppes.npcs.shared.client.model.Model2DRenderer;
import noppes.npcs.shared.common.util.NopVector3f;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Everything of the part support that needs the classes of Custom NPCs. Only {@link CustomNpcsParts} may load it. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class CustomNpcsPartsLink
{
    /** The movements Custom NPCs numbers this way. */
    private static final int WALKING = 15;
    private static final int STANDING = 16;
    private static final int IN_THE_AIR = 17;
    private static final int ALWAYS = 19;
    private static final float WALKS = 0.01F;

    static List<CustomNpcsParts.PartGroup> groups()
    {
        Map<String, List<CustomNpcsParts.Part>> found = new TreeMap<>();
        MpmPartReader.PARTS.forEach((id, part) ->
        {
            if (isUsable(part))
                found.computeIfAbsent(part.menu, menu -> new ArrayList<>()).add(new CustomNpcsParts.Part(id.toString(), Component.translatable(part.name)));
        });
        List<CustomNpcsParts.PartGroup> groups = new ArrayList<>();
        found.forEach((menu, parts) ->
        {
            parts.sort(Comparator.comparing(part -> part.name().getString(), String.CASE_INSENSITIVE_ORDER));
            groups.add(new CustomNpcsParts.PartGroup(SpeciesOptions.FOREIGN_PREFIX + menu.substring(menu.lastIndexOf('.') + 1), Component.translatable(menu), parts));
        });
        return groups;
    }

    /** The eyes need an NPC, and what stands in for legs would need them hidden. */
    private static boolean isUsable(MpmPart part)
    {
        return part.isEnabled && part.renderType != PartRenderType.NONE && part.hiddenParts.isEmpty() && !(part instanceof MpmPartEyes) && part instanceof MpmPartAbstractClient;
    }

    static void render(ResourceLocation id, @Nullable Integer colour, LivingEntity entity, PoseStack poseStack, MultiBufferSource buffers, CustomNpcsParts.Pose pose, boolean covered)
    {
        MpmPart found = MpmPartReader.PARTS.get(id);
        if (found == null || !isUsable(found) || covered && found.bodyPart == BodyPart.HEAD)
            return;
        MpmPartAbstractClient part = (MpmPartAbstractClient) found;
        MpmPartData data = new MpmPartData();
        data.partId = id;
        if (colour != null)
            data.setColor(colour);
        ResourceLocation texture = part.defaultUsePlayerSkins || part.texture == null ? pose.skin() : part.texture;
        move(part, entity, pose);
        poseStack.pushPose();
        if (part.bodyPart == BodyPart.HEAD)
            pose.model().head.translateAndRotate(poseStack);
        else if (part.bodyPart == BodyPart.BODY)
            pose.model().body.translateAndRotate(poseStack);
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityTranslucent(texture));
        // Flat parts look at the picture itself to find their edges.
        Model2DRenderer.textureOverride = texture;
        try
        {
            part.render(data, poseStack, consumer, pose.light(), entity);
        }
        finally
        {
            Model2DRenderer.textureOverride = null;
            poseStack.popPose();
        }
    }

    /** Brings a part, which every wearer shares, into the pose of this one. */
    private static void move(MpmPartAbstractClient part, LivingEntity entity, CustomNpcsParts.Pose pose)
    {
        HumanoidModel<?> model = pose.model();
        int age = (int) pose.age();
        part.animationData.animation(ALWAYS, age, pose.partialTicks());
        if (pose.walkSpeed() > WALKS)
            part.animationData.animation(entity.onGround() ? WALKING : IN_THE_AIR, Mth.cos(pose.walk() * 0.6662F) * pose.walkSpeed() / 2F + 0.5F);
        else
            part.animationData.animation(STANDING, age, pose.partialTicks());

        PartBehaviorType behaviour = part.animationType;
        if (behaviour == PartBehaviorType.LEGS)
        {
            follow(part.getPart("right_leg"), model.rightLeg);
            follow(part.getPart("left_leg"), model.leftLeg);
        }
        else if (behaviour == PartBehaviorType.ARMS)
        {
            follow(part.getPart("right_arm"), model.rightArm);
            follow(part.getPart("left_arm"), model.leftArm);
        }
        else if (behaviour == PartBehaviorType.BEARD)
            part.rot = new NopVector3f(-Math.max(0F, model.head.xRot), part.rot.y, part.rot.z);
        else if (behaviour == PartBehaviorType.HAIR)
        {
            // Long hair hangs down the back while the wearer looks up.
            float up = Math.max(0F, -model.head.xRot);
            float lift = Math.min(1F, up) * 1.5F;
            part.rot = new NopVector3f(up * 1.2F, part.rot.y, part.rot.z);
            part.pos = new NopVector3f(0F, lift, lift);
        }
        else if (behaviour == PartBehaviorType.WINGS || behaviour == PartBehaviorType.WINGS2)
            flap(part, entity, pose.age(), behaviour == PartBehaviorType.WINGS);
    }

    private static void follow(@Nullable ModelPartWrapper part, ModelPart limb)
    {
        if (part == null)
            return;
        part.setVisible(true);
        part.setRot(new NopVector3f(limb.xRot, limb.yRot, limb.zRot));
        part.setPos(new NopVector3f(limb.x, limb.y, limb.z));
    }

    /** Wings beat quickly in the air and slowly on the ground. */
    private static void flap(MpmPartAbstractClient part, LivingEntity entity, float age, boolean feathered)
    {
        ModelPartWrapper right = part.getPart("right_wing");
        ModelPartWrapper left = part.getPart("left_wing");
        if (right == null || left == null)
            return;
        float restingBeat = feathered ? 0.05F : 0.4F;
        float beat = entity.onGround() ? Mth.sin(age * 0.07F) * restingBeat : Mth.sin(age * 0.35F) * 0.3F;
        NopVector3f turn = feathered ? new NopVector3f(beat, beat, beat) : new NopVector3f(0F, beat, 0F);
        right.setRot(right.oriRot.add(turn.x, turn.y, turn.z));
        left.setRot(left.oriRot.add(turn.x, -turn.y, -turn.z));
    }
}
