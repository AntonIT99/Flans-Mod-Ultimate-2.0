package com.flansmodultimate.client.model.legacy;

import com.flansmod.client.model.ModelDriveable;
import com.flansmodultimate.common.driveables.visual.DriveableVisual;
import com.mojang.blaze3d.vertex.PoseStack;
import org.jetbrains.annotations.Nullable;

/**
 * A driveable model that draws meshes of its own besides its box parts. The renderer calls {@link #renderMeshes}
 * between {@link LegacyMeshRenderer#begin} and {@link LegacyMeshRenderer#end}, at the pose the box parts were drawn at.
 */
public interface LegacyMeshModel
{
    /**
     * @param driveable
     *            the driveable drawn, or {@code null} for a preview of its type
     */
    void renderMeshes(@Nullable DriveableVisual driveable, ModelDriveable.RenderState state, PoseStack poseStack);
}
