package com.flansmodultimate.client.render.item;

import com.flansmod.client.model.ModelMG;
import org.joml.Vector3f;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Where a deployable gun is held when it is carried as an item. The models are placed for a gun that stands on its mount,
 * so the grip is found from the measured bounds.
 *
 * @param grip
 *            the point in the fist, in blocks before {@code ModelScale}
 * @param center
 *            the centre of the unloaded gun with its mount, in blocks before {@code ModelScale}
 * @param length
 *            its longest side, in blocks before {@code ModelScale}; 0 when there is nothing to draw
 * @param yaw
 *            the turn about Y, in degrees, that points the barrel down negative Z
 */
public record HeldDeployableShape(Vector3f grip, Vector3f center, float length, float yaw)
{
    /** Guns keep their real size between these limits, in blocks; only ship and tank guns are longer */
    static final float MIN_SIZE = 0.5F;
    static final float MAX_SIZE = 2F;
    /** The part of the gun behind the fist */
    private static final double REAR_SHARE = 0.3D;
    private static final double PIXELS_PER_BLOCK = 16D;

    public static HeldDeployableShape of(ModelMG model)
    {
        AABB bounds = model.getUnloadedBounds();
        if (bounds == null)
            return new HeldDeployableShape(new Vector3f(), new Vector3f(), 0F, 0F);

        Vec3 center = bounds.getCenter();
        ModelMG.MuzzleOriginData barrel = model.getModelMuzzleOriginData();
        double width = bounds.maxX - bounds.minX;
        double depth = bounds.maxZ - bounds.minZ;
        // The barrel points down negative Z and turns up and down about its pivot, above the legs
        double gripY = barrel == null ? center.y : Mth.clamp(barrel.pivot().y, bounds.minY, bounds.maxY);
        Vec3 grip = new Vec3(center.x, gripY, Mth.lerp(REAR_SHARE, bounds.maxZ, bounds.minZ));
        float yaw = 0F;
        if (barrel == null && width > depth)
        {
            // Mounts in one piece, such as ship guns, may lie along X instead; their barrel reaches further out than their rear
            boolean towardsPositiveX = bounds.maxX >= -bounds.minX;
            yaw = towardsPositiveX ? 90F : -90F;
            grip = new Vec3(towardsPositiveX ? Mth.lerp(REAR_SHARE, bounds.minX, bounds.maxX) : Mth.lerp(REAR_SHARE, bounds.maxX, bounds.minX), gripY, center.z);
        }
        double longest = Math.max(bounds.maxY - bounds.minY, Math.max(width, depth));
        return new HeldDeployableShape(inBlocks(grip), inBlocks(center), (float) (longest / PIXELS_PER_BLOCK), yaw);
    }

    private static Vector3f inBlocks(Vec3 pixels)
    {
        return pixels.scale(1D / PIXELS_PER_BLOCK).toVector3f();
    }

    /** The drawn length of the longest side in blocks, or 0 when there is nothing to draw. */
    public float drawnSize(float modelScale)
    {
        float size = length * Math.abs(modelScale);
        return size > 0F ? Mth.clamp(size, MIN_SIZE, MAX_SIZE) : 0F;
    }
}
