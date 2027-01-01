package com.flansmodultimate.client.render.light;

import com.flansmodultimate.client.ModClient;
import com.flansmodultimate.common.entity.Bullet;
import com.flansmodultimate.common.guns.ImpactSparks;
import com.flansmodultimate.common.types.AttachmentType;
import com.flansmodultimate.common.types.BladeEffects;
import com.flansmodultimate.platform.render.VertexPlatform;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.joml.Matrix3f;
import org.joml.Vector3f;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * Gathers the coloured lights of a frame: bolts, lit blades, flashlights and this mod's own glowing blocks. While a renderer
 * draws them, blades and flashlights place no light blocks, whose white light would drown the colour. Render thread.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ColouredLights
{
    /** The nearest lights are drawn, up to this many. */
    private static final int MAX_LIGHTS = 24;
    private static final double MAX_DISTANCE_SQUARED = 64D * 64D;
    private static final float BOLT_RADIUS = 6F;
    private static final float BOLT_STRENGTH = 2F;
    private static final double BOLT_LENGTH = 1D;
    private static final float BLADE_MIN_RADIUS = 6F;
    private static final float BLADE_RADIUS_PER_LEVEL = 0.75F;
    private static final float BLADE_STRENGTH = 1.7F;
    private static final float MAX_LIGHT_LEVEL = 15F;
    /** A beam still shows beyond the distance at which a flashlight used to place its light */
    private static final float FLASHLIGHT_REACH = 2F;
    private static final float FLASHLIGHT_STRENGTH = 4F;
    private static final float FLASHLIGHT_INNER_DEGREES = 9F;
    private static final float FLASHLIGHT_OUTER_DEGREES = 21F;

    private record Blade(Vector3f base, Vector3f tip, BladeEffects effects, float strength, boolean firstPerson)
    {}

    /** Blades drawn since the last frame's lights. Those in the player's own hands are drawn after the level, so they are a frame old. */
    private static final List<Blade> blades = new ArrayList<>();
    private static boolean active;

    /** Whether coloured lights are being drawn, and replace the light blocks of their sources. */
    public static boolean isActive()
    {
        return active;
    }

    public static void setActive(boolean value)
    {
        active = value;
        if (!value)
            blades.clear();
    }

    /** Takes up a blade where it was just drawn, in the space of its pose. */
    public static void addBlade(BladeEffects effects, Vector3f base, Vector3f tip, float strength, boolean firstPerson)
    {
        if (!active)
            return;
        Matrix3f toWorld = firstPerson ? new Matrix3f() : VertexPlatform.poseToWorld();
        blades.add(new Blade(toWorld.transform(new Vector3f(base)), toWorld.transform(new Vector3f(tip)), effects, strength, firstPerson));
    }

    /** The lights to draw this frame: the nearest moving ones, then those of blocks. */
    public static List<ColouredLight> collect(ClientLevel level, Vec3 camera, Matrix3f viewToWorld, float partialTick)
    {
        List<ColouredLight> lights = new ArrayList<>();
        for (Blade blade : blades)
            lights.add(bladeLight(blade, viewToWorld));
        blades.clear();

        for (Entity entity : level.entitiesForRendering())
        {
            if (entity instanceof Bullet bullet && bullet.distanceToSqr(camera) < MAX_DISTANCE_SQUARED)
                addBolt(bullet, camera, partialTick, lights);
        }
        for (Player player : level.players())
        {
            AttachmentType flashlight = player.distanceToSqr(camera) < MAX_DISTANCE_SQUARED ? ModClient.getFlashlightGrip(player) : null;
            if (flashlight != null)
                lights.add(flashlight(player, flashlight, camera, partialTick));
        }
        lights.sort(Comparator.comparingDouble(ColouredLight::distanceSquared));
        List<ColouredLight> nearest = new ArrayList<>(lights.subList(0, Math.min(lights.size(), MAX_LIGHTS)));
        nearest.addAll(BlockLights.collect(level, camera));
        return nearest;
    }

    private static ColouredLight bladeLight(Blade blade, Matrix3f viewToWorld)
    {
        Vector3f base = new Vector3f(blade.base);
        Vector3f tip = new Vector3f(blade.tip);
        if (blade.firstPerson)
        {
            viewToWorld.transform(base);
            viewToWorld.transform(tip);
        }
        BladeEffects.Glow glow = blade.effects.glow();
        float radius = Math.max(BLADE_MIN_RADIUS, blade.effects.heldLight() * BLADE_RADIUS_PER_LEVEL);
        return ColouredLight.around(base, tip, glow.red(), glow.green(), glow.blue(), radius, BLADE_STRENGTH * blade.strength);
    }

    /** Rounds that spray sparks in a colour of their own are bolts, and glow in it. */
    private static void addBolt(Bullet bullet, Vec3 camera, float partialTick, List<ColouredLight> lights)
    {
        if (bullet.isRemoved() || bullet.getConfigType() == null)
            return;
        ImpactSparks colour = bullet.getConfigType().getImpactSparks();
        if (!colour.visible())
            return;
        Vec3 head = bullet.getPosition(partialTick).add(bullet.muzzleOffset(partialTick)).subtract(camera);
        Vec3 tail = head.subtract(bullet.getDeltaMovement().normalize().scale(BOLT_LENGTH));
        lights.add(ColouredLight.around(head.toVector3f(), tail.toVector3f(), colour.red(), colour.green(), colour.blue(), BOLT_RADIUS, BOLT_STRENGTH));
    }

    private static ColouredLight flashlight(Player player, AttachmentType flashlight, Vec3 camera, float partialTick)
    {
        Vec3 look = player.getViewVector(partialTick);
        float yaw = player.getViewYRot(partialTick) * Mth.DEG_TO_RAD;
        Vec3 right = new Vec3(-Mth.cos(yaw), 0D, -Mth.sin(yaw));
        Vec3 lamp = player.getEyePosition(partialTick).add(look.scale(0.5D)).add(right.scale(0.2D)).add(0D, -0.2D, 0D).subtract(camera);
        float strength = FLASHLIGHT_STRENGTH * Mth.clamp(flashlight.getFlashlightStrength() / MAX_LIGHT_LEVEL, 0F, 1F);
        return ColouredLight.cone(lamp.toVector3f(), look.toVector3f(), 1F, 0.95F, 0.82F, flashlight.getFlashlightRange() * FLASHLIGHT_REACH, strength, FLASHLIGHT_INNER_DEGREES,
            FLASHLIGHT_OUTER_DEGREES);
    }
}