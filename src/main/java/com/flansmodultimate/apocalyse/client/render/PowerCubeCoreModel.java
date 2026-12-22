package com.flansmodultimate.apocalyse.client.render;

import com.flansmod.client.tmt.ModelRendererTurbo;
import com.flansmodultimate.client.model.ModelBase;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/** The half-block core of the 1.12.2 power cube, centred on its own origin. The frame around it is a block model. */
public final class PowerCubeCoreModel extends ModelBase
{
    private final ModelRendererTurbo core;

    public PowerCubeCoreModel()
    {
        textureWidth = 512;
        textureHeight = 32;
        core = new ModelRendererTurbo(this, 329, 1, 512, 32);
        core.addBox(-4F, -4F, -4F, 8, 8, 8);
    }

    public void render(PoseStack pose, VertexConsumer vertices, int light, int overlay)
    {
        core.render(pose, vertices, light, overlay, 1F, 1F, 1F, 1F, 1F);
    }
}
