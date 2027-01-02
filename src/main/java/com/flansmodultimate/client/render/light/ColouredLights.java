package com.flansmodultimate.client.render.light;

import com.flansmodultimate.FlansModTextures;
import com.flansmodultimate.client.ModClient;
import com.flansmodultimate.client.outside.OutsideScene;
import com.flansmodultimate.client.render.effects.GlowOverSky;
import com.flansmodultimate.common.entity.Bullet;
import com.flansmodultimate.common.entity.Shootable;
import com.flansmodultimate.common.guns.ImpactSparks;
import com.flansmodultimate.common.guns.TracerBeam;
import com.flansmodultimate.common.types.*;
import com.flansmodultimate.platform.render.VertexPlatform;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Vector3f;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * Gathers the coloured lights of a frame: glowing rounds and grenades, lit blades, flashlights and this mod's own glowing blocks. While a renderer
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
    /** For rounds that light up their surroundings like a torch, such as flares */
    private static final float BRIGHT_ROUND_RADIUS = 12F;
    private static final Vector3f BURNING_POWDER = new Vector3f(1F, 0.68F, 0.36F);
    private static final Vector3f LAMP = new Vector3f(1F, 0.95F, 0.82F);
    private static final float MIN_SATURATION = 0.35F;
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

    private record Blade(Vector3f base, Vector3f tip, BladeEffects effects, float strength, boolean inView)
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

    /** Takes up a blade where it was just drawn, in the space of its pose. {@link GlowOverSky} draws those of the frame a second time. */
    public static void addBlade(BladeEffects effects, Vector3f base, Vector3f tip, float strength, boolean firstPerson)
    {
        // Blades outside a ship are drawn nearer than they are, and the hull keeps their light out.
        if (!active || GlowOverSky.isDrawing() || OutsideScene.isActive())
            return;
        boolean inView = firstPerson && VertexPlatform.isHandPoseInView();
        Matrix3f toWorld = inView ? new Matrix3f() : VertexPlatform.poseToWorld();
        blades.add(new Blade(toWorld.transform(new Vector3f(base)), toWorld.transform(new Vector3f(tip)), effects, strength, inView));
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
            if (entity instanceof Shootable round && round.distanceToSqr(camera) < MAX_DISTANCE_SQUARED)
                addRound(round, camera, partialTick, lights);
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
        if (blade.inView)
        {
            viewToWorld.transform(base);
            viewToWorld.transform(tip);
        }
        BladeEffects.Glow glow = blade.effects.glow();
        float radius = Math.max(BLADE_MIN_RADIUS, blade.effects.heldLight() * BLADE_RADIUS_PER_LEVEL);
        return ColouredLight.around(base, tip, glow.red(), glow.green(), glow.blue(), radius, BLADE_STRENGTH * blade.strength);
    }

    /** Whether the light of a round or grenade is drawn here, so that it needs no light block. */
    public static boolean covers(ShootableType type)
    {
        return active && colour(type) != null;
    }

    private static void addRound(Shootable round, Vec3 camera, float partialTick, List<ColouredLight> lights)
    {
        if (round.isRemoved() || round.getConfigType() == null)
            return;
        Vector3f colour = colour(round.getConfigType());
        if (colour == null)
            return;
        Vec3 head = round.getPosition(partialTick).subtract(camera);
        if (round instanceof Bullet bullet)
            head = head.add(bullet.muzzleOffset(partialTick));
        Vec3 tail = head.subtract(round.getDeltaMovement().normalize().scale(BOLT_LENGTH));
        float radius = round.getConfigType().isHasDynamicLight() ? BRIGHT_ROUND_RADIUS : BOLT_RADIUS;
        lights.add(ColouredLight.around(head.toVector3f(), tail.toVector3f(), colour.x, colour.y, colour.z, radius, BOLT_STRENGTH));
    }

    /**
     * The colour in which a round lights up what it passes: the one its definition names, else that of its beam or sparks.
     * Any other glowing round shines like its texture, or like burning powder if that is nearly grey. {@code null} if it does not shine.
     */
    @Nullable
    private static Vector3f colour(ShootableType type)
    {
        LightColour own = type.getLightColour();
        if (own != null)
            return own.visible() ? new Vector3f(own.red(), own.green(), own.blue()) : null;
        if (type instanceof BulletType bullet)
        {
            TracerBeam beam = bullet.getTracerBeam();
            if (beam.visible())
                return new Vector3f(beam.red(), beam.green(), beam.blue());
            ImpactSparks sparks = bullet.getImpactSparks();
            if (sparks.visible())
                return new Vector3f(sparks.red(), sparks.green(), sparks.blue());
        }
        if (!type.isHasLight() && !type.isHasDynamicLight())
            return null;
        Vector3f texture = type.getTexture() == null || type.getTexture().equals(FlansModTextures.FALLBACK_TEXTURE) ? null : TextureColours.of(type.getTexture());
        return texture == null || TextureColours.saturation(texture) < MIN_SATURATION ? BURNING_POWDER : texture;
    }

    /** Forgets what was read from textures, which may have changed with the resource packs. */
    static void clearColours()
    {
        TextureColours.clear();
        BlockLights.clear();
    }

    private static ColouredLight flashlight(Player player, AttachmentType flashlight, Vec3 camera, float partialTick)
    {
        Vec3 look = player.getViewVector(partialTick);
        float yaw = player.getViewYRot(partialTick) * Mth.DEG_TO_RAD;
        Vec3 right = new Vec3(-Mth.cos(yaw), 0D, -Mth.sin(yaw));
        Vec3 lamp = player.getEyePosition(partialTick).add(look.scale(0.5D)).add(right.scale(0.2D)).add(0D, -0.2D, 0D).subtract(camera);
        float strength = FLASHLIGHT_STRENGTH * Mth.clamp(flashlight.getFlashlightStrength() / MAX_LIGHT_LEVEL, 0F, 1F);
        LightColour own = flashlight.getLightColour();
        Vector3f colour = own == null || !own.visible() ? LAMP : new Vector3f(own.red(), own.green(), own.blue());
        return ColouredLight.cone(lamp.toVector3f(), look.toVector3f(), colour.x, colour.y, colour.z, flashlight.getFlashlightRange() * FLASHLIGHT_REACH, strength, FLASHLIGHT_INNER_DEGREES,
            FLASHLIGHT_OUTER_DEGREES);
    }
}