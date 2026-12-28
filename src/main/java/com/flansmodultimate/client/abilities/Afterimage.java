package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Corner;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.platform.render.PositionCollector;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import lombok.Getter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.util.Mth;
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
    /** Corners up to which the faces are cut into small pieces, so that light can run over them. */
    private static final int FINE_CORNERS = 2400;
    private static final double PIECE = 0.12D;
    private static final int MAX_PIECES = 8;
    /** How much a face too small to be cut counts as edge */
    private static final float SMALL_RIM = 0.3F;
    /** Sum of the colours below which a face is not worth drawing. */
    private static final float FAINTEST = 0.02F;
    /** Surface of a player without armour, for each square block of their height squared */
    private static final double BARE_SURFACE = 3.7D;

    /** Whether the shape of somebody cloaked is being taken, for which they are drawn after all */
    @Getter
    private static boolean taken;

    private final List<Vec3> points;
    /** The layers of armour add up their light, so each of them gets less of it the more there are. */
    private final float share;

    /** The light at a place of a figure. */
    @FunctionalInterface
    interface Shade
    {
        /**
         * @param rim
         *            1 at the edge of a face, 0 in the middle of it
         */
        Light at(Vec3 at, float rim);
    }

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
        share = share(points);
    }

    private static float share(List<Vec3> points)
    {
        double surface = 0D;
        double low = Double.MAX_VALUE;
        double high = -Double.MAX_VALUE;
        for (int i = 0; i + CORNERS <= points.size(); i += CORNERS)
        {
            Vec3 middle = points.get(i + 1);
            surface += middle.distanceTo(points.get(i)) * middle.distanceTo(points.get(i + 2));
            low = Math.min(low, middle.y);
            high = Math.max(high, middle.y);
        }
        double height = high - low;
        return surface <= 0D ? 1F : (float) Math.min(1D, BARE_SURFACE * height * height / surface);
    }

    /** Takes the shape the entity has at this part of the tick. */
    static Afterimage of(LivingEntity entity, float partialTick)
    {
        return of(entity, entity.getPosition(partialTick), partialTick);
    }

    /** Takes the shape of somebody cloaked, as they would look if they were not. */
    static Afterimage unveiled(LivingEntity entity, float partialTick)
    {
        boolean invisible = entity.isInvisible();
        taken = true;
        entity.setInvisible(false);
        try
        {
            return of(entity, partialTick);
        }
        finally
        {
            entity.setInvisible(invisible);
            taken = false;
        }
    }

    /** Takes the shape the entity has, as if it stood at the place. */
    static Afterimage of(LivingEntity entity, Vec3 at, float partialTick)
    {
        EntityRenderer<? super LivingEntity> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity);
        Figure figure = new Figure(at.add(renderer.getRenderOffset(entity, partialTick)));
        renderer.render(entity, entity.getViewYRot(partialTick), partialTick, new PoseStack(), figure, LightTexture.FULL_BRIGHT);
        return new Afterimage(figure.points);
    }

    /** Draws it in small pieces, each in the light that belongs to its place. */
    void render(GlowCanvas canvas, Shade shade)
    {
        boolean fine = points.size() <= FINE_CORNERS;
        Shade shared = (at, rim) -> shade.at(at, rim).times(share);
        for (int i = 0; i + CORNERS <= points.size(); i += CORNERS)
            render(canvas, shared, new Vec3[] { points.get(i), points.get(i + 1), points.get(i + 2), points.get(i + 3) }, fine);
    }

    private static void render(GlowCanvas canvas, Shade shade, Vec3[] face, boolean fine)
    {
        int columns = fine ? pieces(face[0].distanceTo(face[1])) : 1;
        int rows = fine ? pieces(face[1].distanceTo(face[2])) : 1;
        Corner[] before = null;
        for (int row = 0; row <= rows; row++)
        {
            Corner[] line = new Corner[columns + 1];
            for (int column = 0; column <= columns; column++)
            {
                Vec3 at = face[0].lerp(face[1], (double) column / columns).lerp(face[3].lerp(face[2], (double) column / columns), (double) row / rows);
                line[column] = new Corner(at, 0F, 0F, shade.at(at, Math.max(rim(row, rows), rim(column, columns))));
            }
            for (int column = 0; before != null && column < columns; column++)
                canvas.surface(before[column], before[column + 1], line[column + 1], line[column]);
            before = line;
        }
    }

    private static int pieces(double length)
    {
        return length < PIECE ? 1 : Mth.clamp((int) Math.round(length / PIECE), 3, MAX_PIECES);
    }

    private static float rim(int place, int pieces)
    {
        if (pieces == 1)
            return SMALL_RIM;
        return place == 0 || place == pieces ? 1F : 0F;
    }

    /** Draws it falling apart: the faces drift up and out from the middle, the highest ones first. */
    void scatter(GlowCanvas canvas, Vec3 feet, double height, float progress, Light light)
    {
        for (int i = 0; i + CORNERS <= points.size(); i += CORNERS)
        {
            Vec3 at = points.get(i).lerp(points.get(i + 2), 0.5D);
            double high = Mth.clamp((at.y - feet.y) / height, 0D, 1D);
            float gone = Mth.clamp(progress * 2F - (float) (1D - high), 0F, 1F);
            Light left = light.times(share * (1F - gone) * (1F - gone));
            if (left.red() + left.green() + left.blue() <= FAINTEST)
                continue;
            double turn = i * 2.399D;
            double out = gone * gone * (0.25D + 0.35D * (i * 7 % 13) / 13D);
            Vec3 aside = at.subtract(feet).multiply(1D, 0D, 1D).scale(gone * 0.7D).add(Math.cos(turn) * out, gone * (0.35D + 0.9D * (i * 5 % 11) / 11D), Math.sin(turn) * out);
            canvas.face(points.get(i).add(aside), points.get(i + 1).add(aside), points.get(i + 2).add(aside), points.get(i + 3).add(aside), left);
        }
    }

    /** Draws it moved aside, every face in the same light. */
    void render(GlowCanvas canvas, Vec3 aside, Light light)
    {
        Light shared = light.times(share);
        for (int i = 0; i + CORNERS <= points.size(); i += CORNERS)
            canvas.face(points.get(i).add(aside), points.get(i + 1).add(aside), points.get(i + 2).add(aside), points.get(i + 3).add(aside), shared);
    }
}
