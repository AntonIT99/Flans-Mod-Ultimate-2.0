package com.flansmodultimate.client.render.effects;

import com.flansmodultimate.client.render.CustomRenderType;
import com.flansmodultimate.platform.render.VertexPlatform;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Draws soft light in the world for one frame: spots that face the camera, lines and bolts that glow along their length, and surfaces
 * covered with wisps. All of it is added to what is behind it. Positions are world coordinates.
 */
public final class GlowCanvas
{
    private static final double MIN_LENGTH = 1.0E-5D;

    private final Matrix4f pose;
    private final MultiBufferSource.BufferSource buffers;
    private final Vec3 cameraPosition;
    private final Vec3 cameraRight;
    private final Vec3 cameraUp;
    private final RenderType glowType;
    private final RenderType wispType;
    /** The one that draws through walls, once something was drawn that way */
    @Nullable
    private GlowCanvas through;

    /** A colour with a strength from 0 to 1, which fades light out by darkening it. */
    public record Light(float red, float green, float blue)
    {
        public static final Light WHITE = new Light(1F, 1F, 1F);

        public static Light of(int rgb)
        {
            return new Light((rgb >> 16 & 0xFF) / 255F, (rgb >> 8 & 0xFF) / 255F, (rgb & 0xFF) / 255F);
        }

        public Light times(float strength)
        {
            float limited = Math.max(0F, strength);
            return new Light(Math.min(1F, red * limited), Math.min(1F, green * limited), Math.min(1F, blue * limited));
        }

        /** @return this colour with a share of white mixed in */
        public Light whiter(float share)
        {
            return new Light(red + (1F - red) * share, green + (1F - green) * share, blue + (1F - blue) * share);
        }

        private Light towards(Light other, float share)
        {
            return new Light(red + (other.red - red) * share, green + (other.green - green) * share, blue + (other.blue - blue) * share);
        }

        private boolean isDark()
        {
            return red < 0.004F && green < 0.004F && blue < 0.004F;
        }
    }

    /** A corner of a wispy surface: where it is, where in the picture, and its light. */
    public record Corner(Vec3 at, float u, float v, Light light)
    {}

    public GlowCanvas(PoseStack poseStack, MultiBufferSource.BufferSource buffers, Camera camera)
    {
        pose = poseStack.last().pose();
        this.buffers = buffers;
        cameraPosition = camera.getPosition();
        cameraRight = new Vec3(camera.getLeftVector()).reverse();
        cameraUp = new Vec3(camera.getUpVector());
        glowType = CustomRenderType.smoothGlow(GlowTextures.glow());
        wispType = CustomRenderType.smoothGlow(GlowTextures.wisps());
    }

    /** The same canvas, but nothing hides what it draws. */
    private GlowCanvas(GlowCanvas source)
    {
        pose = source.pose;
        buffers = source.buffers;
        cameraPosition = source.cameraPosition;
        cameraRight = source.cameraRight;
        cameraUp = source.cameraUp;
        glowType = CustomRenderType.smoothGlowSeeThrough(GlowTextures.glow());
        wispType = CustomRenderType.smoothGlowSeeThrough(GlowTextures.wisps());
        through = this;
    }

    /** @return a canvas whose light shines through everything in front of it; it is finished along with this one */
    public GlowCanvas seeThrough()
    {
        if (through == null)
            through = new GlowCanvas(this);
        return through;
    }

    public Vec3 getCameraPosition()
    {
        return cameraPosition;
    }

    /** Draws what was collected. Without this it would wait for a later draw with another state. */
    public void finish()
    {
        buffers.endBatch(wispType);
        buffers.endBatch(glowType);
        if (through != null && through != this)
            through.finish();
    }

    /** A spot of light with this radius that always faces the camera. */
    public void spot(Vec3 centre, double radius, Light light)
    {
        if (light.isDark() || radius <= 0D)
            return;
        VertexConsumer consumer = buffers.getBuffer(glowType);
        Vec3 right = cameraRight.scale(radius);
        Vec3 up = cameraUp.scale(radius);
        vertex(consumer, centre.subtract(right).subtract(up), 0F, 1F, light);
        vertex(consumer, centre.add(right).subtract(up), 1F, 1F, light);
        vertex(consumer, centre.add(right).add(up), 1F, 0F, light);
        vertex(consumer, centre.subtract(right).add(up), 0F, 0F, light);
    }

    /** A line of light turned to the camera, each end with its own half width and light. */
    public void line(Vec3 from, Vec3 to, double fromWidth, double toWidth, Light fromLight, Light toLight)
    {
        if (fromLight.isDark() && toLight.isDark())
            return;
        Vec3 side = side(to.subtract(from), from.add(to).scale(0.5D));
        VertexConsumer consumer = buffers.getBuffer(glowType);
        section(consumer, from, to, side.scale(fromWidth), side.scale(toWidth), fromLight, toLight);
    }

    /** A bright line within a wide faint one of its colour, which looks like something too bright to have a colour. */
    public void beam(Vec3 from, Vec3 to, double width, Light fromLight, Light toLight)
    {
        line(from, to, width, width, fromLight, toLight);
        line(from, to, width * 0.35D, width * 0.35D, fromLight.whiter(0.75F), toLight.whiter(0.75F));
    }

    /** A line of light through all the points, without gaps at its bends; closed ones run back to the first point. */
    public void path(List<Vec3> points, boolean closed, double width, Light light)
    {
        strip(points, closed, width, width, light, light);
    }

    /** A line of light through all the points whose width and light change evenly from the first to the last. */
    public void taper(List<Vec3> points, double fromWidth, double toWidth, Light fromLight, Light toLight)
    {
        strip(points, false, fromWidth, toWidth, fromLight, toLight);
    }

    private void strip(List<Vec3> points, boolean closed, double fromWidth, double toWidth, Light fromLight, Light toLight)
    {
        int count = points.size();
        if (count < 2 || fromLight.isDark() && toLight.isDark())
            return;
        VertexConsumer consumer = buffers.getBuffer(glowType);
        int sections = closed ? count : count - 1;
        Light light = fromLight;
        double width = fromWidth;
        Vec3 side = pathSide(points, 0, closed);
        for (int i = 0; i < sections; i++)
        {
            int next = (i + 1) % count;
            Vec3 nextSide = pathSide(points, next, closed);
            // Neighbours that face opposite ways would twist the line into a knot.
            if (nextSide.dot(side) < 0D)
                nextSide = nextSide.reverse();
            float share = (float) (i + 1) / sections;
            double nextWidth = fromWidth + (toWidth - fromWidth) * share;
            Light nextLight = fromLight.towards(toLight, share);
            section(consumer, points.get(i), points.get(next), side.scale(width), nextSide.scale(nextWidth), light, nextLight);
            side = nextSide;
            width = nextWidth;
            light = nextLight;
        }
    }

    private Vec3 pathSide(List<Vec3> points, int index, boolean closed)
    {
        int count = points.size();
        Vec3 before = points.get(closed ? (index + count - 1) % count : Math.max(0, index - 1));
        Vec3 after = points.get(closed ? (index + 1) % count : Math.min(count - 1, index + 1));
        return side(after.subtract(before), points.get(index));
    }

    /** One four-cornered piece of a surface covered with wisps. The picture repeats after every whole u and v. */
    public void wisps(Corner first, Corner second, Corner third, Corner fourth)
    {
        if (first.light.isDark() && second.light.isDark() && third.light.isDark() && fourth.light.isDark())
            return;
        VertexConsumer consumer = buffers.getBuffer(wispType);
        corner(consumer, first);
        corner(consumer, second);
        corner(consumer, third);
        corner(consumer, fourth);
    }

    /** One four-cornered piece of a surface that shines evenly. */
    public void face(Vec3 first, Vec3 second, Vec3 third, Vec3 fourth, Light light)
    {
        if (light.isDark())
            return;
        VertexConsumer consumer = buffers.getBuffer(glowType);
        // The middle of the glow is the brightest place of the picture.
        vertex(consumer, first, 0.5F, 0.5F, light);
        vertex(consumer, second, 0.5F, 0.5F, light);
        vertex(consumer, third, 0.5F, 0.5F, light);
        vertex(consumer, fourth, 0.5F, 0.5F, light);
    }

    /** One four-cornered piece of a surface that shines, with a light of its own for each corner. The place in the picture does not matter. */
    public void surface(Corner first, Corner second, Corner third, Corner fourth)
    {
        if (first.light.isDark() && second.light.isDark() && third.light.isDark() && fourth.light.isDark())
            return;
        VertexConsumer consumer = buffers.getBuffer(glowType);
        vertex(consumer, first.at, 0.5F, 0.5F, first.light);
        vertex(consumer, second.at, 0.5F, 0.5F, second.light);
        vertex(consumer, third.at, 0.5F, 0.5F, third.light);
        vertex(consumer, fourth.at, 0.5F, 0.5F, fourth.light);
    }

    /** How strongly a surface with this normal shines at the point, from 0 where one looks straight at it to 1 at its outline. */
    public float outline(Vec3 at, Vec3 normal)
    {
        Vec3 view = cameraPosition.subtract(at);
        double length = view.length();
        if (length < MIN_LENGTH)
            return 0F;
        float facing = (float) Math.min(1D, Math.abs(view.dot(normal)) / length);
        return (1F - facing) * (1F - facing);
    }

    /** The points of a jagged bolt between two others: each half is bent aside in turn, by less the shorter it is. */
    public static List<Vec3> bolt(Random random, Vec3 from, Vec3 to, int bends, double spread)
    {
        List<Vec3> points = new ArrayList<>(List.of(from, to));
        double reach = spread * from.distanceTo(to);
        for (int bend = 0; bend < bends; bend++)
        {
            List<Vec3> finer = new ArrayList<>(points.size() * 2);
            for (int i = 0; i < points.size() - 1; i++)
            {
                Vec3 middle = points.get(i).add(points.get(i + 1)).scale(0.5D);
                finer.add(points.get(i));
                finer.add(middle.add(aside(random) * reach, aside(random) * reach, aside(random) * reach));
            }
            finer.add(points.get(points.size() - 1));
            points = finer;
            reach *= 0.52D;
        }
        return points;
    }

    private static double aside(Random random)
    {
        return random.nextDouble() * 2D - 1D;
    }

    private Vec3 side(Vec3 along, Vec3 at)
    {
        Vec3 side = along.cross(cameraPosition.subtract(at));
        double length = side.length();
        return length < MIN_LENGTH ? cameraRight : side.scale(1D / length);
    }

    private void section(VertexConsumer consumer, Vec3 from, Vec3 to, Vec3 fromSide, Vec3 toSide, Light fromLight, Light toLight)
    {
        vertex(consumer, from.subtract(fromSide), 0F, 0.5F, fromLight);
        vertex(consumer, from.add(fromSide), 1F, 0.5F, fromLight);
        vertex(consumer, to.add(toSide), 1F, 0.5F, toLight);
        vertex(consumer, to.subtract(toSide), 0F, 0.5F, toLight);
    }

    private void corner(VertexConsumer consumer, Corner corner)
    {
        vertex(consumer, corner.at, corner.u, corner.v, corner.light);
    }

    private void vertex(VertexConsumer consumer, Vec3 at, float u, float v, Light light)
    {
        Vector3f seen = pose.transformPosition((float) (at.x - cameraPosition.x), (float) (at.y - cameraPosition.y), (float) (at.z - cameraPosition.z), new Vector3f());
        VertexPlatform.vertex(consumer, seen.x, seen.y, seen.z, light.red, light.green, light.blue, 1F, u, v, OverlayTexture.NO_OVERLAY, LightTexture.FULL_BRIGHT, 0F, 1F, 0F);
    }
}
