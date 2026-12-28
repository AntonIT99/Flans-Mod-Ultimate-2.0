package com.flansmodultimate.client.render.layer;

import com.flansmodultimate.client.render.gpu.GpuModelCache;
import com.flansmodultimate.platform.render.ShaderPlatform;
import com.flansmodultimate.platform.render.VertexPlatform;
import com.mojang.blaze3d.vertex.VertexConsumer;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/**
 * Holds back glowing armour that writes no depth, such as a deflector shield, until everything seen through it is drawn.
 *
 * <p>
 * Drawn with its wearer, it would tint only the entities that happened to be drawn before, and water would cover it. It
 * is drawn after the water instead, unless water or a block lies between the camera and the wearer: that has to cover the
 * glow, whose hidden part would otherwise fail the depth test. Such glow is drawn after the entities.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class LateArmorGlow
{
    private static final int BUFFER_BYTES = 64 * 1024;

    private static final Batch AFTER_ENTITIES = new Batch();
    private static final Batch AFTER_WATER = new Batch();

    /** One buffer per render type: a shared one would draw what it holds as soon as another type is asked for. */
    private static final class Batch implements MultiBufferSource
    {
        private final Map<RenderType, BufferSource> buffers = new HashMap<>();

        @Override
        @NotNull
        public VertexConsumer getBuffer(@NotNull RenderType type)
        {
            return buffers.computeIfAbsent(type, ignored -> VertexPlatform.immediateBuffers(BUFFER_BYTES)).getBuffer(type);
        }

        private void draw()
        {
            buffers.values().forEach(BufferSource::endBatch);
        }
    }

    /**
     * @return where to draw the wearer's glow to, or {@code null} to draw it at once: outside the world, and with a shader
     *         pack, which orders translucent geometry itself
     */
    @Nullable
    static MultiBufferSource collect(LivingEntity wearer)
    {
        if (!GpuModelCache.isLevelPass() || ShaderPlatform.isShaderPackInUse())
            return null;
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        ClipContext view = new ClipContext(camera, wearer.getBoundingBox().getCenter(), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, wearer);
        return wearer.level().clip(view).getType() == HitResult.Type.MISS ? AFTER_WATER : AFTER_ENTITIES;
    }

    public static void drawAfterEntities()
    {
        AFTER_ENTITIES.draw();
    }

    public static void drawAfterWater()
    {
        AFTER_WATER.draw();
    }
}
