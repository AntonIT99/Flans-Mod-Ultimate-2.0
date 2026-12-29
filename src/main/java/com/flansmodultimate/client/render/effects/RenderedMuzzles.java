package com.flansmodultimate.client.render.effects;

import com.flansmodultimate.client.render.entity.DriveableRenderer;
import com.flansmodultimate.client.render.preview.WorldModelPreview;
import com.flansmodultimate.client.render.thermal.VehicleThermalRenderer;
import com.flansmodultimate.platform.render.ShaderPlatform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.EnumMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Where in the world the muzzles of held guns were last drawn. Read off the picture itself, so that they are right whatever the size of the
 * holder, the armor that carries the weapon in arms of its own, the pose and the attachments. Render thread only.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class RenderedMuzzles
{
    /** A muzzle not drawn for longer than this says nothing about where the weapon is now. */
    private static final int MAX_AGE = 4;

    private static final Map<LivingEntity, Map<InteractionHand, Muzzle>> THIRD_PERSON = new WeakHashMap<>();
    private static final Map<LivingEntity, Map<InteractionHand, Muzzle>> FIRST_PERSON = new WeakHashMap<>();

    /** Turns the poses of the entity being drawn into blocks from its position. */
    private static final Matrix4f ENTITY_FROM_POSE = new Matrix4f();
    @Nullable
    private static LivingEntity drawn;
    private static Vec3 drawnAt = Vec3.ZERO;

    /**
     * @param raised
     *            whether the weapon was drawn aimed rather than hanging down
     */
    private record Muzzle(Vec3 position, int tick, boolean raised)
    {}

    /** Call before an entity is drawn, with the pose its renderer starts from. Menu previews, silhouettes and shadow maps are left out. */
    public static void beginEntity(LivingEntity entity, PoseStack poseStack, float partialTick)
    {
        drawn = null;
        if (ShaderPlatform.isRenderingShadowPass() || DriveableRenderer.isRenderingPreview() || VehicleThermalRenderer.isRenderingMask()
            || !WorldModelPreview.perspectiveProjection(RenderSystem.getProjectionMatrix()))
            return;
        drawn = entity;
        drawnAt = entity.getPosition(partialTick).add(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity).getRenderOffset(entity, partialTick));
        ENTITY_FROM_POSE.set(poseStack.last().pose()).invert();
    }

    public static void endEntity()
    {
        drawn = null;
    }

    /** Notes the muzzle of a gun in the hand of the entity being drawn, given in the pose the gun is drawn with. */
    public static void thirdPerson(LivingEntity holder, InteractionHand hand, boolean raised, PoseStack poseStack, float x, float y, float z)
    {
        if (drawn != holder)
            return;
        Vector3f point = ENTITY_FROM_POSE.transformPosition(poseStack.last().pose().transformPosition(new Vector3f(x, y, z)));
        remember(THIRD_PERSON, holder, hand, drawnAt.add(point.x, point.y, point.z), raised);
    }

    /** Notes the muzzle of a gun drawn in the player's own view, in world coordinates. */
    public static void firstPerson(LivingEntity holder, InteractionHand hand, Vec3 position)
    {
        remember(FIRST_PERSON, holder, hand, position, true);
    }

    private static void remember(Map<LivingEntity, Map<InteractionHand, Muzzle>> muzzles, LivingEntity holder, InteractionHand hand, Vec3 position, boolean raised)
    {
        muzzles.computeIfAbsent(holder, ignored -> new EnumMap<>(InteractionHand.class)).put(hand, new Muzzle(position, holder.tickCount, raised));
    }

    /** Whether the player sees through this entity's eyes, with its weapon drawn in first person if at all. */
    public static boolean isFirstPerson(Entity entity)
    {
        Minecraft minecraft = Minecraft.getInstance();
        return entity == minecraft.getCameraEntity() && minecraft.options.getCameraType().isFirstPerson();
    }

    /** @return the muzzle as it is seen now, or {@code null} when the weapon has not been drawn just before */
    @Nullable
    public static Vec3 find(LivingEntity holder, InteractionHand hand)
    {
        Muzzle muzzle = current(holder, hand);
        return muzzle == null ? null : muzzle.position();
    }

    /** Whether the weapon was last seen hanging down, so that a shot raises it and its muzzle is elsewhere from the next picture on. */
    public static boolean isLowered(LivingEntity holder, InteractionHand hand)
    {
        Muzzle muzzle = current(holder, hand);
        return muzzle != null && !muzzle.raised();
    }

    @Nullable
    private static Muzzle current(LivingEntity holder, InteractionHand hand)
    {
        Map<InteractionHand, Muzzle> muzzles = (isFirstPerson(holder) ? FIRST_PERSON : THIRD_PERSON).get(holder);
        Muzzle muzzle = muzzles == null ? null : muzzles.get(hand);
        if (muzzle == null)
            return null;
        int age = holder.tickCount - muzzle.tick();
        return age >= 0 && age <= MAX_AGE ? muzzle : null;
    }
}
