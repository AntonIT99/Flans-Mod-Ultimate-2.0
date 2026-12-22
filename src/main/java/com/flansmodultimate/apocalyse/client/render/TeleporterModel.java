package com.flansmodultimate.apocalyse.client.render;

import com.flansmod.client.tmt.ModelRendererTurbo;
import com.flansmodultimate.client.model.ModelBase;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/** The 1.12.2 portal sphere, one block in radius, on the original 64 by 64 texture. */
public final class TeleporterModel extends ModelBase
{
    private final ModelRendererTurbo sphere;

    public TeleporterModel()
    {
        textureWidth = 64;
        textureHeight = 64;
        sphere = new ModelRendererTurbo(this, 0, 0, 64, 64);
        sphere.addSphere(0F, 0F, 0F, 16F, 16, 16, 64, 64);
    }

    public void render(PoseStack pose, VertexConsumer vertices, int light, int overlay)
    {
        // The legacy sphere faces inwards. Mirroring it, as 1.12.2 did, turns its faces out.
        pose.pushPose();
        pose.scale(-1F, 1F, 1F);
        sphere.render(pose, vertices, light, overlay, 1F, 1F, 1F, 1F, 1F);
        pose.popPose();
    }
}
