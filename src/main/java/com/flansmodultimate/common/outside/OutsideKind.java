package com.flansmodultimate.common.outside;

import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.common.entity.Shootable;
import com.flansmodultimate.common.entity.ThrownSaber;
import com.flansmodultimate.common.entity.Wheel;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.Projectile;

/** How an entity is treated behind the windows of a ship. */
enum OutsideKind
{
    /** With its seats, wheels and crew. */
    DRIVEABLE,
    /** Short-lived and fast, so it has to show at once. */
    EFFECT,
    /** Shows at once too, and not even heavy fire crowds it out. */
    LIGHTNING,
    OTHER,
    /** Not sent, or only along with what it belongs to. */
    NONE;

    static OutsideKind of(Entity entity)
    {
        if (entity instanceof Driveable)
            return DRIVEABLE;
        // A client has no blocks out there: it would let loose items fall through the ground.
        if (entity instanceof Seat || entity instanceof Wheel || entity instanceof ItemEntity || entity instanceof ExperienceOrb || entity instanceof FallingBlockEntity || entity instanceof PrimedTnt
            || entity instanceof HangingEntity || entity instanceof Marker)
            return NONE;
        if (entity instanceof Shootable || entity instanceof Projectile || entity instanceof ThrownSaber)
            return EFFECT;
        if (entity instanceof LightningBolt)
            return LIGHTNING;
        return entity.isSpectator() || entity.isPassenger() ? NONE : OTHER;
    }
}
