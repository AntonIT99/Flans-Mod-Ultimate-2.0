package com.flansmodultimate.client.distant;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Decides, once per tick, which distant shapes the mod draws itself and which it leaves to the far-terrain renderer.
 * The far-terrain renderer only copies the colour of what it drew into Minecraft's framebuffer, and the vanilla
 * terrain is drawn over that wherever it has geometry, behind a shape as much as in front of it. A shape whose
 * nearest point lies on the vanilla terrain is therefore drawn by the mod, depth tested against that terrain, and
 * one beyond it is left to the far terrain, which hides it behind its own hills.
 *
 * <p>
 * The vanilla renderer draws the built sections within the render distance of the camera's section along each
 * axis: a square, which towards its corners reaches well past the render distance. Within the hand-off distance a
 * shape is always drawn by the mod, as the far terrain leaves the nearest chunks to the vanilla ones. Render thread.
 * </p>
 */
final class DistantHandoff
{
    private final Vec3 camera;
    private final double distance;
    private final int range;
    private final int minY;
    private final int maxY;
    @Nullable
    private final LevelRenderer renderer;

    DistantHandoff(Vec3 camera, double distance, int range, int minY, int maxY, @Nullable LevelRenderer renderer)
    {
        this.camera = camera;
        this.distance = distance;
        this.range = range;
        this.minY = minY;
        this.maxY = maxY;
        this.renderer = renderer;
    }

    static DistantHandoff of(Minecraft minecraft, ClientLevel level, Vec3 camera, double distance)
    {
        return new DistantHandoff(camera, distance, minecraft.options.getEffectiveRenderDistance(), level.getMinBuildHeight(), level.getMaxBuildHeight(), minecraft.levelRenderer);
    }

    /**
     * Whether the mod draws a shape about {@code position} itself this tick.
     *
     * @param radius
     *            how far the shape reaches from {@code position}, in blocks
     */
    boolean near(Vec3 position, double radius)
    {
        double toCamera = position.distanceTo(camera);
        // Nowhere to draw it from is left to the far terrain, as a shape beyond reach always was
        if (!Double.isFinite(toCamera))
            return false;
        if (toCamera < distance)
            return true;
        // Any part over the vanilla terrain would be painted over by what lies behind it there
        Vec3 nearest = nearestPoint(position, radius, camera);
        return withinSections(nearest, camera, range, minY, maxY) && built(nearest);
    }

    /**
     * Whether the mod draws an aircraft beyond the vanilla chunks itself, against the sky. Without far terrain it
     * always does. Far terrain that can take pictures hides and fogs an aircraft better than the mod can, and keeps
     * it; one that can only take boxes, as under a shader pack, leaves the aircraft to the mod while nothing of that
     * terrain stands between it and the camera, so that it is a picture there as it is without far terrain.
     *
     * @param candidate
     *            whether this is an aircraft in flight beyond the vanilla chunks and within the aircraft range
     * @param farTerrain
     *            whether far terrain is drawn
     * @param farPictures
     *            whether that far terrain draws pictures itself
     * @param sightClear
     *            whether the far terrain was last found to leave the sightline to the aircraft open
     */
    static boolean againstSky(boolean candidate, boolean farTerrain, boolean farPictures, boolean sightClear)
    {
        return candidate && (!farTerrain || !farPictures && sightClear);
    }

    /** The point of a sphere about {@code position} nearest the camera, or the camera itself when the sphere holds it. */
    static Vec3 nearestPoint(Vec3 position, double radius, Vec3 camera)
    {
        // Written so that a NaN radius leaves the position
        if (radius > 0D)
        {
            Vec3 toCamera = camera.subtract(position);
            double length = toCamera.length();
            return length <= radius ? camera : position.add(toCamera.scale(radius / length));
        }
        return position;
    }

    /**
     * Whether a point lies in a section the vanilla renderer considers drawing: one within {@code range} sections of
     * the camera's on each axis. A point above or below the build height is taken to the section nearest it, which
     * stands for the terrain a view down onto it or up from below it would show behind it.
     */
    static boolean withinSections(Vec3 point, Vec3 camera, int range, int minY, int maxY)
    {
        if (maxY <= minY)
            return false;
        int y = Mth.clamp(Mth.floor(point.y), minY, maxY - 1);
        return Math.abs(SectionPos.blockToSectionCoord(Mth.floor(point.x)) - SectionPos.blockToSectionCoord(Mth.floor(camera.x))) <= range
            && Math.abs(SectionPos.blockToSectionCoord(y) - SectionPos.blockToSectionCoord(Mth.floor(camera.y))) <= range
            && Math.abs(SectionPos.blockToSectionCoord(Mth.floor(point.z)) - SectionPos.blockToSectionCoord(Mth.floor(camera.z))) <= range;
    }

    /** Whether the vanilla renderer has built the section of a point that {@link #withinSections} accepted. */
    private boolean built(Vec3 point)
    {
        if (renderer == null)
            return true;
        BlockPos section = BlockPos.containing(point.x, Mth.clamp(point.y, minY, maxY - 1D), point.z);
        try
        {
            return renderer.isChunkCompiled(section);
        }
        catch (RuntimeException exception)
        {
            // A renderer another mod replaced may keep no sections of its own here; its terrain is taken to be drawn
            return true;
        }
    }
}
