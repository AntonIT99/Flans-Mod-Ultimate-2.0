package com.flansmodultimate.client.distant;

import com.flansmod.client.model.ModelDriveable;
import com.flansmodultimate.client.render.entity.DriveableImpostorCache;
import com.flansmodultimate.client.render.entity.DriveableRenderer;
import com.flansmodultimate.common.driveables.damage.DamageVisualCurves;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.util.FlansLog;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Keeps the voxel shapes of {@link DistantVoxelShapes}: the sampled surface of each model and skin, and its boxes for
 * each way it was lately turned. A model's angles are rounded to steps, so that a parked or steadily driving
 * driveable keeps one shape rather than a new one every tick. Only a few shapes are built per tick; until its own is
 * ready, a driveable keeps the boxes of its parts. Render thread.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class DistantVoxelCache
{
    /** Steps of a full turn that a model's angles are rounded to. */
    static final int ANGLE_STEPS = 64;
    private static final int MAX_MODELS = 48;
    private static final int MAX_SHAPES = 192;
    private static final int BUILDS_PER_TICK = 2;
    /** Most times the cubes of a shape are doubled for a driveable too far away to show smaller ones. */
    static final int MAX_LEVEL = 4;

    private static final Map<ModelKey, Optional<Sampled>> models = new HashMap<>();
    @SuppressWarnings("java:S2160") // Only the eviction is overridden; equality stays that of the map
    private static final Map<ShapeKey, List<DistantBox>> shapes = new LinkedHashMap<>(64, 0.75F, true)
    {
        @Override
        protected boolean removeEldestEntry(Map.Entry<ShapeKey, List<DistantBox>> eldest)
        {
            return size() > MAX_SHAPES;
        }
    };
    private static int budget;

    /** How a shape is coloured. */
    enum Look
    {
        /** The colours of its skin. */
        SKIN,
        /** Its skin charred dark, as a wreck. */
        WRECK,
        /** One colour, as its heat shows in a thermal sight. */
        THERMAL
    }

    /** Call once at the start of every client tick. */
    static void tick()
    {
        budget = BUILDS_PER_TICK;
    }

    static void clear()
    {
        models.clear();
        shapes.clear();
    }

    /** The step, from 0 to {@link #ANGLE_STEPS} - 1, nearest to an angle in degrees. */
    static int step(float degrees)
    {
        return Math.floorMod(Math.round(degrees * ANGLE_STEPS / 360F), ANGLE_STEPS);
    }

    /** How often cubes of {@code voxel} blocks are doubled until they are {@code wanted} blocks or {@link #MAX_LEVEL} is reached. */
    static int level(float voxel, float wanted)
    {
        int level = 0;
        while (level < MAX_LEVEL && voxel * (1 << level) < wanted)
            level++;
        return level;
    }

    /**
     * The boxes of a model turned as given, relative to its origin, or null: while they wait their turn to be built,
     * and for a model that cannot be drawn this way.
     *
     * @param yaw
     *            degrees the model is turned about its origin, as {@link DriveableImpostorCache} takes its rotation
     * @param turretYaw
     *            the yaw in degrees the model turns its turret by, as the driveable renderer turns it
     * @param smallest
     *            edge in blocks of the smallest cube worth drawing from where the camera is
     */
    @Nullable
    // One argument per value that tells one shape from another.
    @SuppressWarnings("java:S107")
    static List<DistantBox> boxes(ModelDriveable model, DriveableType type, int paintjob, float yaw, float pitch, float roll, float turretYaw, float smallest, Look look)
    {
        ResourceLocation texture = DriveableRenderer.skin(type, paintjob);
        ModelKey modelKey = new ModelKey(model, type, texture);
        if (!models.containsKey(modelKey))
        {
            if (budget <= 0)
                return null;
            budget--;
            if (models.size() >= MAX_MODELS)
                clear();
            models.put(modelKey, sample(model, type, paintjob, texture));
        }
        Sampled sampled = models.get(modelKey).orElse(null);
        if (sampled == null)
            return null;

        ShapeKey shapeKey = new ShapeKey(sampled, step(yaw), step(pitch), step(roll), sampled.turret ? step(turretYaw) : 0, level(sampled.voxels.voxel(), smallest), look);
        List<DistantBox> boxes = shapes.get(shapeKey);
        if (boxes == null)
        {
            if (budget <= 0)
                return null;
            budget--;
            boxes = build(sampled, shapeKey);
            shapes.put(shapeKey, boxes);
        }
        return boxes.isEmpty() ? null : boxes;
    }

    private static Optional<Sampled> sample(ModelDriveable model, DriveableType type, int paintjob, ResourceLocation texture)
    {
        try
        {
            float[][] quads = DriveableImpostorCache.surfaceQuads(model, type);
            DistantVoxelShapes.Model voxels = DistantVoxelShapes.model(quads, DistantTextureColors.skin(texture, type.getColour(), DistantTextureColors.of(type, paintjob)));
            return voxels == null ? Optional.empty() : Optional.of(new Sampled(model, type, voxels, quads.length > 1));
        }
        catch (RuntimeException | LinkageError exception)
        {
            // A custom model can fail while it is drawn; its driveables keep the boxes of their parts
            FlansLog.log.debug("Could not sample model {} for its distant shape", model.getClass().getName(), exception);
            return Optional.empty();
        }
    }

    /** The boxes for one way a model is turned; empty when it cannot be drawn with few enough. */
    private static List<DistantBox> build(Sampled sampled, ShapeKey key)
    {
        float degrees = 360F / ANGLE_STEPS;
        // As the driveable renderer turns the model
        Quaternionf rotation = new Quaternionf().rotateY(key.yaw * degrees * Mth.DEG_TO_RAD).rotateZ(key.pitch * degrees * Mth.DEG_TO_RAD).rotateX(key.roll * degrees * Mth.DEG_TO_RAD);
        DistantVoxelShapes.Cloud[] clouds = sampled.voxels.layers();
        List<DistantVoxelShapes.Placed> layers = new ArrayList<>(clouds.length);
        layers.add(new DistantVoxelShapes.Placed(clouds[0], rotation, new Vector3f()));
        if (sampled.turret)
        {
            Quaternionf turn = new Quaternionf();
            Vector3f shift = new Vector3f();
            if (DriveableImpostorCache.turnTurret(sampled.model, sampled.type, key.turret * degrees, turn, shift))
                layers.add(new DistantVoxelShapes.Placed(clouds[1], new Quaternionf(rotation).mul(turn), shift.rotate(rotation)));
            else
                layers.add(new DistantVoxelShapes.Placed(clouds[1], rotation, new Vector3f()));
        }

        float tint = key.look == Look.WRECK ? DamageVisualCurves.WRECK_TINT : 1F;
        List<DistantBox> boxes = DistantVoxelShapes.boxes(layers, sampled.voxels.voxel() * (1 << key.level), tint, key.look == Look.THERMAL ? DistantContactsClient.THERMAL_COLOR : 0);
        return boxes == null ? List.of() : List.copyOf(boxes);
    }

    private record ModelKey(ModelDriveable model, DriveableType type, ResourceLocation texture)
    {}

    /** A model's sampled surface; compared by identity, so a shape belongs to the sampling it was built from. */
    private static final class Sampled
    {
        private final ModelDriveable model;
        private final DriveableType type;
        private final DistantVoxelShapes.Model voxels;
        /** Whether the second layer is a turret that turns apart from the hull. */
        private final boolean turret;

        private Sampled(ModelDriveable model, DriveableType type, DistantVoxelShapes.Model voxels, boolean turret)
        {
            this.model = model;
            this.type = type;
            this.voxels = voxels;
            this.turret = turret;
        }
    }

    private record ShapeKey(Sampled sampled, int yaw, int pitch, int roll, int turret, int level, Look look)
    {}
}
