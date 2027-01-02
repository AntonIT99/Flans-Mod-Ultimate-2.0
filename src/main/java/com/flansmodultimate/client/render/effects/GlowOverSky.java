package com.flansmodultimate.client.render.effects;

import com.flansmodultimate.client.render.CustomRenderType;
import com.flansmodultimate.platform.render.PositionCollector;
import com.flansmodultimate.platform.render.VertexPlatform;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.joml.Matrix4f;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Draws the light of entities and blocks once more that writes no depth, such as the halo of a blaster bolt or a hologram.
 * For mods that draw a sky of their own over the finished picture of a shader pack: where nothing but light was in front
 * of the old sky, the new one covers it.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class GlowOverSky
{
    private static final int BUFFER_BYTES = 64 * 1024;
    /** How far away blocks are looked for, in chunks, as far as Minecraft draws those that are models. */
    private static final int BLOCK_CHUNKS = 4;
    /** How far the model of a block may reach beyond it. */
    private static final double BLOCK_REACH = 4D;
    private static final VertexConsumer NOTHING = new PositionCollector()
    {
        @Override
        public void vertexPosition(float x, float y, float z)
        {
            // Left out
        }
    };

    /** Whether that is happening right now, without the shaders of the pack. */
    @Getter
    private static boolean drawing;

    /** The caller sees to it that only places without anything but sky are drawn to, and to the projection. */
    public static void draw(Matrix4f view, Matrix4f projection, Camera camera, float partialTick)
    {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null)
            return;
        Vec3 eye = camera.getPosition();
        Frustum frustum = new Frustum(view, projection);
        frustum.prepare(eye.x, eye.y, eye.z);
        PoseStack poseStack = new PoseStack();
        poseStack.last().pose().mul(view);
        MultiBufferSource.BufferSource light = VertexPlatform.immediateBuffers(BUFFER_BYTES);
        MultiBufferSource buffers = type -> CustomRenderType.leavesNoDepth(type) ? light.getBuffer(type) : NOTHING;
        drawing = true;
        try
        {
            drawEntities(level, camera, frustum, partialTick, poseStack, buffers);
            drawBlocks(level, eye, frustum, partialTick, poseStack, buffers);
            light.endBatch();
        }
        finally
        {
            drawing = false;
        }
    }

    private static void drawEntities(ClientLevel level, Camera camera, Frustum frustum, float partialTick, PoseStack poseStack, MultiBufferSource buffers)
    {
        EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
        Vec3 eye = camera.getPosition();
        for (Entity entity : level.entitiesForRendering())
        {
            if (entity == camera.getEntity() && !camera.isDetached() || !dispatcher.shouldRender(entity, frustum, eye.x, eye.y, eye.z))
                continue;
            Vec3 place = entity.getPosition(partialTick).subtract(eye);
            dispatcher.render(entity, place.x, place.y, place.z, Mth.lerp(partialTick, entity.yRotO, entity.getYRot()), partialTick, poseStack, buffers,
                dispatcher.getPackedLightCoords(entity, partialTick));
        }
    }

    private static void drawBlocks(ClientLevel level, Vec3 eye, Frustum frustum, float partialTick, PoseStack poseStack, MultiBufferSource buffers)
    {
        int chunkX = SectionPos.blockToSectionCoord(eye.x);
        int chunkZ = SectionPos.blockToSectionCoord(eye.z);
        for (int x = chunkX - BLOCK_CHUNKS; x <= chunkX + BLOCK_CHUNKS; x++)
        {
            for (int z = chunkZ - BLOCK_CHUNKS; z <= chunkZ + BLOCK_CHUNKS; z++)
            {
                LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null)
                    continue;
                for (BlockEntity block : chunk.getBlockEntities().values())
                    drawBlock(block, eye, frustum, partialTick, poseStack, buffers);
            }
        }
    }

    private static void drawBlock(BlockEntity block, Vec3 eye, Frustum frustum, float partialTick, PoseStack poseStack, MultiBufferSource buffers)
    {
        BlockPos place = block.getBlockPos();
        if (!frustum.isVisible(new AABB(place).inflate(BLOCK_REACH)))
            return;
        poseStack.pushPose();
        poseStack.translate(place.getX() - eye.x, place.getY() - eye.y, place.getZ() - eye.z);
        Minecraft.getInstance().getBlockEntityRenderDispatcher().render(block, partialTick, poseStack, buffers);
        poseStack.popPose();
    }
}
