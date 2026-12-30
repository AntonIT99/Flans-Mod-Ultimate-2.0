package com.flansmodultimate.common.species;

import com.flansmodultimate.api.entity.HumanoidBody;
import lombok.Getter;

import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * How large a body is and where it can be hit.
 *
 * @param height
 *            height of the standing body in blocks
 * @param eyeHeight
 *            height of its eyes while standing, in blocks
 * @param realHeight
 *            whether a body taller than a player also collides at its full height, instead of fitting wherever a player fits
 * @param hitboxes
 *            the boxes rounds meet, or an empty list for the boxes of a player scaled to the height
 * @param proportions
 *            how its parts differ from those of a player
 */
public record SpeciesBody(float height, float eyeHeight, boolean realHeight, List<SpeciesHitbox> hitboxes, SpeciesProportions proportions)
{
    public static final float PLAYER_HEIGHT = 1.8F;
    public static final float PLAYER_EYE_HEIGHT = 1.62F;
    public static final float MIN_HEIGHT = 0.3F;
    public static final float MAX_HEIGHT = 8F;
    /** The eyes stay this share of the box below its top, so that a ceiling just above the head never blinds the player. */
    private static final float EYE_CLEARANCE = 0.05F;
    /** How far a player's body and arms reach sideways, in blocks. */
    private static final float PLAYER_HIT_RADIUS = 0.5F;

    /** The furthest any body of the loaded packs reaches out of the box of its entity, in blocks. */
    @Getter
    private static float largestOverhang;

    public static final SpeciesBody STANDARD = new SpeciesBody(PLAYER_HEIGHT, PLAYER_EYE_HEIGHT, false, List.of(), SpeciesProportions.STANDARD);

    public SpeciesBody
    {
        height = Math.max(MIN_HEIGHT, Math.min(MAX_HEIGHT, height));
        eyeHeight = Math.max(0.1F, Math.min(height, eyeHeight));
        hitboxes = List.copyOf(hitboxes);
    }

    /** Has the search for whatever a round can hit reach far enough to find this body. */
    // The reach is shared by all bodies and only ever grows while content loads.
    @SuppressWarnings("java:S2696")
    public void register()
    {
        largestOverhang = Math.max(largestOverhang, Math.max(hitHeight() - PLAYER_HEIGHT * collisionScale(), hitRadius()));
    }

    /** The eye height a body of this height has when none is given. */
    public static float defaultEyeHeight(float height)
    {
        return height * PLAYER_EYE_HEIGHT / PLAYER_HEIGHT;
    }

    /** The same body, larger or smaller as a whole. */
    public SpeciesBody resize(float factor)
    {
        List<SpeciesHitbox> boxes = hitboxes.stream().map(box -> box.resize(factor)).toList();
        return new SpeciesBody(height * factor, eyeHeight * factor, realHeight, boxes, proportions);
    }

    /** Whether the body collides, sees and is hit as a player is. */
    public boolean isStandard()
    {
        return equals(STANDARD);
    }

    /** The body's height as a share of a player's, which its drawn proportions and hit boxes follow. */
    public float bodyScale()
    {
        return height / PLAYER_HEIGHT;
    }

    /** What the collision box of every pose is multiplied by. */
    public float collisionScale()
    {
        return realHeight ? bodyScale() : Math.min(1F, bodyScale());
    }

    /** What the eye height of every pose is multiplied by. The eyes always stay inside the collision box. */
    public float eyeScale()
    {
        float highest = PLAYER_HEIGHT * collisionScale() * (1F - EYE_CLEARANCE);
        return Math.min(eyeHeight, highest) / PLAYER_EYE_HEIGHT;
    }

    /** How far above the feet the body reaches as it is hit, in blocks. */
    public float hitHeight()
    {
        if (hitboxes.isEmpty())
            return proportions.isStandard() ? height : Math.max(height, proportions.top() * bodyScale());
        return (float) hitboxes.stream().mapToDouble(SpeciesHitbox::top).max().orElse(height);
    }

    /** How far from its middle the body reaches as it is hit, in blocks. */
    public float hitRadius()
    {
        if (hitboxes.isEmpty())
            return Math.max(PLAYER_HIT_RADIUS, proportions.reach()) * bodyScale();
        return (float) hitboxes.stream().mapToDouble(SpeciesHitbox::reach).max().orElse(PLAYER_HIT_RADIUS);
    }

    /** The box grown so that every part of the body a round can hit lies inside it. The box of an ordinary body stays as it is. */
    public AABB enclose(AABB box)
    {
        if (isStandard())
            return box;
        double sideways = Math.max(0D, hitRadius() - Math.min(box.getXsize(), box.getZsize()) / 2D);
        double upwards = Math.max(0D, hitHeight() - box.getYsize());
        return new AABB(box.minX - sideways, box.minY, box.minZ - sideways, box.maxX + sideways, box.maxY + upwards, box.maxZ + sideways);
    }

    /** A body as drawn for a player, with the proportions of this one and scaled to its height. Hit boxes of its own are given at the size the body has, so nothing is scaled then. */
    public HumanoidBody scale(HumanoidBody drawn)
    {
        HumanoidBody shape = proportions.applyTo(drawn);
        if (!hitboxes.isEmpty() || height == PLAYER_HEIGHT)
            return shape;
        float scale = bodyScale();
        return new HumanoidBody(shape.scaleX() * scale, shape.scaleY() * scale, shape.scaleZ() * scale, shape.offsetY(), shape.head(), shape.body(), shape.rightArm(), shape.leftArm(),
            shape.rightLeg(), shape.leftLeg());
    }
}
