package com.flansmodultimate.client.distant;

import com.flansmod.client.model.ModelDriveable;
import com.flansmodultimate.common.types.DriveableType;

import net.minecraft.resources.ResourceLocation;

/**
 * What a distant driveable too large on screen for a picture is drawn from.
 *
 * @param reach
 *            how far the model reaches from its origin, in blocks
 */
public record DistantModel(ModelDriveable model, DriveableType type, ResourceLocation texture, float reach)
{}
