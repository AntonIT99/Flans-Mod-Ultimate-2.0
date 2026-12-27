package com.flansmodultimate.common.guns;

import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.types.GunType;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;

/**
 * How far a weapon with {@code SecondaryFunction Draw} is drawn. The holder draws it by using the item, which the game
 * tells every client, so the bow bends, the string arm moves and the server's hitboxes follow from the same number.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class BowDraw
{
    /** Share of the full power below which releasing the string only lets it down, as with a vanilla bow */
    public static final float MIN_POWER = 0.1F;

    /** Yaw of the string arm away from where the head looks, in radians: with the hand at the resting string, and at the shoulder */
    private static final float ARM_YAW_NOCKED = 0.95F;
    @SuppressWarnings("java:S9133") // An angle, not the square root of 2
    private static final float ARM_YAW_DRAWN = 1.42F;
    /** Vanilla's yaw of the arm that holds the bow */
    private static final float BOW_ARM_YAW = -0.1F;

    /**
     * @param ticks
     *            for how long the weapon has been drawn
     * @param drawTime
     *            how long a full draw takes, in ticks
     * @return the share of its full power, from 0 to 1, along the curve of a vanilla bow
     */
    public static float power(float ticks, int drawTime)
    {
        float share = Math.max(0F, ticks) / Math.max(1, drawTime);
        return Math.min(1F, (share * share + share * 2F) / 3F);
    }

    /** @return the hand whose weapon the entity is drawing, or {@code null} when it draws none; either side */
    @Nullable
    public static InteractionHand drawingHand(LivingEntity entity)
    {
        if (!entity.isUsingItem())
            return null;
        InteractionHand hand = entity.getUsedItemHand();
        return drawnType(entity, hand) != null ? hand : null;
    }

    /** @return the share of its full power the weapon in the hand is drawn to, 0 when it is not drawn; either side */
    public static float power(LivingEntity entity, InteractionHand hand, float partialTick)
    {
        if (drawingHand(entity) != hand)
            return 0F;
        GunType type = drawnType(entity, hand);
        return type == null ? 0F : power(entity.getTicksUsingItem() + partialTick, type.getDrawTime());
    }

    @Nullable
    private static GunType drawnType(LivingEntity entity, InteractionHand hand)
    {
        return entity.getItemInHand(hand).getItem() instanceof GunItem gun && gun.getConfigType().isDrawn() ? gun.getConfigType() : null;
    }

    /**
     * @param headYaw
     *            yaw of the head relative to the body, in radians
     * @param side
     *            1 when the bow is held in the right hand, -1 for the left
     * @return the yaw of the arm that holds the bow, in radians
     */
    public static float bowArmYaw(float headYaw, float side)
    {
        return headYaw + side * BOW_ARM_YAW;
    }

    /** As {@link #bowArmYaw}, for the arm that pulls the string back. */
    public static float stringArmYaw(float headYaw, float side, float power)
    {
        return headYaw + side * Mth.lerp(power, ARM_YAW_NOCKED, ARM_YAW_DRAWN);
    }

    /** The bow points where the head looks. */
    public static float bowArmPitch(float headPitch)
    {
        return headPitch - Mth.HALF_PI;
    }

    /** The string hand stays on the line of the arrow, which rises less the closer it is to the shoulder. */
    public static float stringArmPitch(float headPitch, float power)
    {
        return headPitch * Mth.cos(Mth.lerp(power, ARM_YAW_NOCKED, ARM_YAW_DRAWN)) - Mth.HALF_PI;
    }
}
