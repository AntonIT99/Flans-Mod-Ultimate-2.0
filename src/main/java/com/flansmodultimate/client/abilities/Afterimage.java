package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.platform.render.PositionCollector;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** The shape of somebody at one moment, with all they wear and carry, which stays behind as light where they were. */
final class Afterimage
{
    /** Corners beyond which the rest of a figure is left out. */
    private static final int MAX_CORNERS = 6000;
    private static final int CORNERS = 4;

    private final List<Vec3> points;

    /** Collects the corners of all faces that are drawn like entities, and lets go of everything else, such as names. */
    private static final class Figure extends PositionCollector implements MultiBufferSource
    {
        private final Vec3 at;
        private final List<Vec3> points = new ArrayList<>();
        private boolean wanted;

        private Figure(Vec3 at)
        {
            this.at = at;
        }

        @Override
        public VertexConsumer getBuffer(RenderType type)
        {
            wanted = type.format() == DefaultVertexFormat.NEW_ENTITY && type.mode() == VertexFormat.Mode.QUADS;
            return this;
        }

        @Override
        public void vertexPosition(float x, float y, float z)
        {
            if (wanted && points.size() < MAX_CORNERS)
                points.add(at.add(x, y, z));
        }
    }

    private Afterimage(List<Vec3> points)
    {
        this.points = points;
    }

    /** Takes the shape the entity has at this part of the tick. */
    static Afterimage of(LivingEntity entity, float partialTick)
    {
        EntityRenderer<? super LivingEntity> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity);
        Figure figure = new Figure(entity.getPosition(partialTick).add(renderer.getRenderOffset(entity, partialTick)));
        renderer.render(entity, entity.getViewYRot(partialTick), partialTick, new PoseStack(), figure, LightTexture.FULL_BRIGHT);
        return new Afterimage(figure.points);
    }

    /** Draws it moved aside, every face in the same light. */
    void render(GlowCanvas canvas, Vec3 aside, Light light)
    {
        for (int i = 0; i + CORNERS <= points.size(); i += CORNERS)
            canvas.face(points.get(i).add(aside), points.get(i + 1).add(aside), points.get(i + 2).add(aside), points.get(i + 3).add(aside), light);
    }
}
