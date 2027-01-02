package com.flansmodultimate.client.outside;

import org.joml.Quaternionf;

import net.minecraft.world.phys.Vec3;

/** Where a camera is and looks to. */
public record CameraPose(Vec3 position, Quaternionf rotation, float pitch, float yaw)
{}
