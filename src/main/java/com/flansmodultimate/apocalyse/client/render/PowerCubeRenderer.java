package com.flansmodultimate.apocalyse.client.render;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.apocalyse.common.block.entity.PowerCubeBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import org.jetbrains.annotations.NotNull;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Draws the 1.12.2 core: three cubes tumbling and pulsing through one another inside the frame. */
public class PowerCubeRenderer implements BlockEntityRenderer<PowerCubeBlockEntity>
{
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(FlansMod.APOCALYPSE_ID, "textures/block/powercube.png");
    private static final Core[] CORES = {new Core(0.01F, false, 1.345F, 0.8925F, 0.245F), new Core(0.0134F, true, 1.783F, 1.145F, 0.3567F), new Core(0.0254F, false, 1.9993F, 1.111F, 0.578F)};
    /** Below this there is nothing to see, and normals can no longer be worked out. */
    private static final float MIN_SCALE = 0.001F;

    private final PowerCubeCoreModel model = new PowerCubeCoreModel();

    public PowerCubeRenderer(BlockEntityRendererProvider.Context context)
    {
        // The core needs nothing from the baked model set.
    }

    @Override
    public void render(@NotNull PowerCubeBlockEntity cube, float partialTick, @NotNull PoseStack poseStack, @NotNull MultiBufferSource buffer, int packedLight, int packedOverlay)
    {
        VertexConsumer vertices = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        float angle = (cube.getAge() + partialTick) * 10F;
        poseStack.pushPose();
        poseStack.translate(0.5F, 0.5F, 0.5F);
        // The legacy model is drawn upside down.
        poseStack.mulPose(Axis.ZP.rotationDegrees(180F));
        for (Core core : CORES)
        {
            // A cube shrunk through zero comes out the same, so the sign would only turn its normals inwards.
            float scale = Math.abs(core.pulse(angle));
            poseStack.pushPose();
            poseStack.mulPose(Axis.XP.rotationDegrees(angle * core.pitch()));
            poseStack.mulPose(Axis.YP.rotationDegrees(angle * core.yaw()));
            poseStack.mulPose(Axis.ZP.rotationDegrees(angle * core.roll()));
            poseStack.scale(scale, scale, scale);
            if (scale > MIN_SCALE)
                model.render(poseStack, vertices, packedLight, packedOverlay);
            poseStack.popPose();
        }
        poseStack.popPose();
    }

    /** One of the cubes: how fast it pulses, from nothing or from full size, and how fast it turns about each axis. */
    private record Core(float speed, boolean startsFull, float pitch, float yaw, float roll)
    {
        private float pulse(float angle)
        {
            return startsFull ? Mth.cos(angle * speed) : Mth.sin(angle * speed);
        }
    }
}
