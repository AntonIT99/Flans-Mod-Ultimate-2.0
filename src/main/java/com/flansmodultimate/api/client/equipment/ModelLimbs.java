/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.client.equipment;

import com.mojang.blaze3d.vertex.PoseStack;
import org.jetbrains.annotations.ApiStatus;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.HumanoidArm;

/**
 * The limbs of a model drawn for a two-legged mob, seen as a humanoid's, so that an entity wearing another mob's model
 * still holds and aims Flan weapons. {@link #model()} writes through to the real parts: posing it poses the mob.
 *
 * <p>
 * A villager's model is the usual case. It is no {@link HumanoidModel}, its two arms are one part, and the layer that
 * draws what it holds keeps the item in front of its chest, so without this an NPC wearing it never aims. Obtain the
 * limbs with {@link FlansEquipmentRender#limbsOf}. Render thread only.
 * </p>
 */
@ApiStatus.Experimental
public interface ModelLimbs
{
    /** The humanoid view of the model; its parts are the real model's, so {@link FlansEquipmentRender#applyWeaponPose} poses the mob. */
    @SuppressWarnings("java:S1452") // The view stands for any model; only its parts matter, never the entity it was drawn for.
    HumanoidModel<?> model();

    /** Whether both hands share one arm part, as a villager's joined arms do, so that only the main hand's pose shows. */
    boolean sharedArms();

    /**
     * Positions the pose stack at the hand of that arm, as the vanilla held-item layer does for a humanoid: the caller may
     * draw the held item straight after it. The hand is taken from the arm's own boxes, so a short arm holds its item at
     * its own length.
     */
    void translateToHand(PoseStack pose, HumanoidArm arm);
}
