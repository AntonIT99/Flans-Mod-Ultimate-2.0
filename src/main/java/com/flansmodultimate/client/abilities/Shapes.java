package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.CustomRenderType;
import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Corner;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.platform.render.VertexPlatform;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Shapes of light that several abilities draw around their caster. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class Shapes
{
    private static final ResourceLocation PLAIN = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    private static final int DOME_RINGS = 12;
    private static final int BALL_RINGS = 14;
    private static final int BALL_SEGMENTS = 28;
    private static final int VEIL_SEGMENTS = 36;
    /** Where a veil begins and is full, in halves of the height of the view */
    private static final double VEIL_INNER = 0.62D;
    private static final double VEIL_OUTER = 1.7D;
    private static final int PHANTOM_SEGMENTS = 14;
    private static final int SLEEVE_STEPS = 6;
    /** Half the width of a phantom from the tip of its hood to the hem, as shares of its height, and how dense it is there. */
    private static final double[] PHANTOM_WIDTH = {0.015D, 0.075D, 0.1D, 0.085D, 0.17D, 0.165D, 0.17D, 0.19D, 0.22D, 0.25D, 0.27D};
    private static final float[] PHANTOM_ALPHA = {1F, 1F, 1F, 1F, 1F, 0.95F, 0.85F, 0.7F, 0.45F, 0.2F, 0F};
    /** Blocks before the eye at which the edges of a view are darkened, near enough to lie before everything else. */
    private static final double TUNNEL_NEAR = 0.16D;
    /** From straight up to a little below the horizon. */
    private static final double DOME_ANGLE = Math.toRadians(102D);

    /** A ball of black that nothing shines through, as light alone cannot darken anything. */
    static void darkness(PoseStack poseStack, MultiBufferSource buffers, Camera camera, Vec3 centre, double radius)
    {
        if (radius < 0.01D)
            return;
        VertexConsumer consumer = buffers.getBuffer(CustomRenderType.entityTranslucentUnsorted(PLAIN, false));
        Matrix4f pose = poseStack.last().pose();
        Vec3 middle = centre.subtract(camera.getPosition());
        for (int ring = 0; ring < BALL_RINGS; ring++)
            for (int i = 0; i < BALL_SEGMENTS; i++)
            {
                dark(consumer, pose, middle, radius, ring, i);
                dark(consumer, pose, middle, radius, ring, i + 1);
                dark(consumer, pose, middle, radius, ring + 1, i + 1);
                dark(consumer, pose, middle, radius, ring + 1, i);
            }
    }

    private static void dark(VertexConsumer consumer, Matrix4f pose, Vec3 middle, double radius, int ring, int segment)
    {
        Vec3 at = middle.add(onDome(Math.PI * ring / BALL_RINGS, (double) segment / BALL_SEGMENTS * Mth.TWO_PI).scale(radius));
        Vector3f seen = pose.transformPosition((float) at.x, (float) at.y, (float) at.z, new Vector3f());
        VertexPlatform.vertex(consumer, seen.x, seen.y, seen.z, 0F, 0F, 0F, 1F, 0.5F, 0.5F, OverlayTexture.NO_OVERLAY, LightTexture.FULL_BRIGHT, 0F, 1F, 0F);
    }

    /**
     * A hooded figure of black smoke without legs, which frays out towards the ground.
     *
     * @param yaw
     *            the angle it looks at, in degrees
     * @param arms
     *            how far its arms are spread, from 0 for none to 1
     */
    // The place and look of the figure besides what everything is drawn with
    @SuppressWarnings("java:S107")
    static void phantom(PoseStack poseStack, MultiBufferSource buffers, Camera camera, Vec3 feet, float yaw, double height, float time, float alpha, float arms)
    {
        if (alpha < 0.02F)
            return;
        VertexConsumer consumer = buffers.getBuffer(CustomRenderType.entityTranslucentUnsorted(PLAIN, false));
        Matrix4f pose = poseStack.last().pose();
        double angle = Math.toRadians(yaw);
        Vec3 ahead = new Vec3(-Math.sin(angle), 0D, Math.cos(angle));
        Vec3 side = new Vec3(-ahead.z, 0D, ahead.x);
        Vec3 base = feet.subtract(camera.getPosition());
        for (int ring = 0; ring < PHANTOM_WIDTH.length - 1; ring++)
            for (int i = 0; i < PHANTOM_SEGMENTS; i++)
            {
                smoke(consumer, pose, robe(base, ahead, side, height, time, ring, i), alpha * PHANTOM_ALPHA[ring]);
                smoke(consumer, pose, robe(base, ahead, side, height, time, ring, i + 1), alpha * PHANTOM_ALPHA[ring]);
                smoke(consumer, pose, robe(base, ahead, side, height, time, ring + 1, i + 1), alpha * PHANTOM_ALPHA[ring + 1]);
                smoke(consumer, pose, robe(base, ahead, side, height, time, ring + 1, i), alpha * PHANTOM_ALPHA[ring + 1]);
            }
        if (arms > 0.02F)
            for (int hand = -1; hand <= 1; hand += 2)
                sleeve(consumer, pose, base, ahead, side.scale(hand), height, time + hand * 9F, alpha, arms);
    }

    /** A point of the robe: its rings lie from the tip of the hood to the hem, which waves. */
    private static Vec3 robe(Vec3 base, Vec3 ahead, Vec3 side, double height, float time, int ring, int segment)
    {
        double turn = (double) (segment % PHANTOM_SEGMENTS) / PHANTOM_SEGMENTS * Mth.TWO_PI;
        double down = (double) ring / (PHANTOM_WIDTH.length - 1);
        double wave = down * down * (0.16D * Math.sin(turn * 3D + time * 0.21D) + 0.1D * Math.sin(turn * 5D - time * 0.13D));
        double wide = height * (PHANTOM_WIDTH[ring] + 0.35D * wave);
        double lean = height * (0.07D * (1D - down) - 0.12D * down * down + 0.02D * Math.sin(time * 0.1D + down * 4D));
        double high = height * (1D - down) + height * 0.14D * wave * 3D;
        return base.add(side.scale(Math.cos(turn) * wide)).add(ahead.scale(Math.sin(turn) * wide * 0.72D + lean)).add(0D, high, 0D);
    }

    /** An arm that reaches out and forward, two crossed strips that end in smoke. */
    // The place and look of the arm besides what everything is drawn with
    @SuppressWarnings("java:S107")
    private static void sleeve(VertexConsumer consumer, Matrix4f pose, Vec3 base, Vec3 ahead, Vec3 out, double height, float time, float alpha, float spread)
    {
        Vec3 shoulder = base.add(out.scale(height * 0.1D)).add(0D, height * 0.74D, 0D);
        Vec3 reach = out.scale(height * 0.42D * spread).add(ahead.scale(height * 0.2D)).add(0D, height * (0.12D * spread + 0.03D * Math.sin(time * 0.12D)), 0D);
        for (int i = 0; i < SLEEVE_STEPS; i++)
        {
            double from = (double) i / SLEEVE_STEPS;
            double to = (double) (i + 1) / SLEEVE_STEPS;
            float before = alpha * (float) (1D - from * from);
            float after = alpha * (float) (1D - to * to);
            Vec3 near = shoulder.add(reach.scale(from));
            Vec3 far = shoulder.add(reach.scale(to));
            Vec3 hang = new Vec3(0D, -height * (0.07D + 0.13D * from + 0.02D * Math.sin(time * 0.2D + i)), 0D);
            Vec3 next = new Vec3(0D, -height * (0.07D + 0.13D * to + 0.02D * Math.sin(time * 0.2D + i + 1D)), 0D);
            smoke(consumer, pose, near, before);
            smoke(consumer, pose, far, after);
            smoke(consumer, pose, far.add(next), after * 0.25F);
            smoke(consumer, pose, near.add(hang), before * 0.4F);
            Vec3 thick = ahead.scale(height * 0.05D);
            smoke(consumer, pose, near.add(thick), before);
            smoke(consumer, pose, far.add(thick), after);
            smoke(consumer, pose, far.subtract(thick), after);
            smoke(consumer, pose, near.subtract(thick), before);
        }
    }

    private static void smoke(VertexConsumer consumer, Matrix4f pose, Vec3 at, float alpha)
    {
        Vector3f seen = pose.transformPosition((float) at.x, (float) at.y, (float) at.z, new Vector3f());
        VertexPlatform.vertex(consumer, seen.x, seen.y, seen.z, 0.012F, 0.004F, 0.02F, alpha, 0.5F, 0.5F, OverlayTexture.NO_OVERLAY, LightTexture.FULL_BRIGHT, 0F, 1F, 0F);
    }

    /** Black that closes in from the edges of what somebody sees and leaves this share of the view open. */
    // What the view is made of besides what everything is drawn with
    @SuppressWarnings("java:S107")
    static void tunnel(PoseStack poseStack, MultiBufferSource buffers, Camera camera, LivingEntity viewer, float partial, float time, double open, float alpha)
    {
        VertexConsumer consumer = buffers.getBuffer(CustomRenderType.entityTranslucentUnsorted(PLAIN, false));
        Matrix4f pose = poseStack.last().pose();
        Vec3 view = viewer.getViewVector(partial);
        Vec3 right = view.cross(new Vec3(0D, 1D, 0D));
        right = (right.lengthSqr() < 1.0E-4D ? new Vec3(1D, 0D, 0D) : right.normalize()).scale(1.5D * TUNNEL_NEAR);
        Vec3 up = right.cross(view).normalize().scale(TUNNEL_NEAR);
        Vec3 middle = viewer.getEyePosition(partial).add(view.scale(TUNNEL_NEAR)).subtract(camera.getPosition());
        double[] out = {open * 0.75D, open, open + 0.45D, 3D};
        float[] dark = {0F, alpha * 0.45F, alpha, alpha};
        for (int ring = 0; ring < out.length - 1; ring++)
            for (int i = 0; i < VEIL_SEGMENTS; i++)
            {
                smoke(consumer, pose, edge(middle, right, up, i, out[ring], time), dark[ring]);
                smoke(consumer, pose, edge(middle, right, up, i + 1, out[ring], time), dark[ring]);
                smoke(consumer, pose, edge(middle, right, up, i + 1, out[ring + 1], time), dark[ring + 1]);
                smoke(consumer, pose, edge(middle, right, up, i, out[ring + 1], time), dark[ring + 1]);
            }
    }

    /** Takes some of the light from everything somebody sees, without hiding what is drawn after it. */
    static void dim(PoseStack poseStack, MultiBufferSource buffers, Camera camera, float alpha)
    {
        VertexConsumer consumer = buffers.getBuffer(CustomRenderType.entityEmissiveAlphaNoDepthWrite(PLAIN, false));
        Matrix4f pose = poseStack.last().pose();
        Vec3 view = new Vec3(camera.getLookVector()).scale(TUNNEL_NEAR);
        Vec3 right = new Vec3(camera.getLeftVector()).scale(-4D * TUNNEL_NEAR);
        Vec3 up = new Vec3(camera.getUpVector()).scale(4D * TUNNEL_NEAR);
        smoke(consumer, pose, view.subtract(right).subtract(up), alpha);
        smoke(consumer, pose, view.add(right).subtract(up), alpha);
        smoke(consumer, pose, view.add(right).add(up), alpha);
        smoke(consumer, pose, view.subtract(right).add(up), alpha);
    }

    private static Vec3 edge(Vec3 middle, Vec3 right, Vec3 up, int segment, double out, float time)
    {
        double turn = (double) (segment % VEIL_SEGMENTS) / VEIL_SEGMENTS * Mth.TWO_PI;
        double wide = out * (1D + 0.07D * Math.sin(turn * 4D + time * 0.08D) + 0.05D * Math.sin(turn * 7D - time * 0.11D));
        return middle.add(right.scale(Math.cos(turn) * wide)).add(up.scale(Math.sin(turn) * wide));
    }

    /** @param fromTop angle from straight up */
    static Vec3 onDome(double fromTop, double around)
    {
        double side = Math.sin(fromTop);
        return new Vec3(Math.cos(around) * side, Math.cos(fromTop), Math.sin(around) * side);
    }

    /** A dome of wisps, brightest at its outline. */
    static void dome(GlowCanvas canvas, Vec3 origin, Light colour, float radius, float time, int segments, float strength)
    {
        if (radius < 0.5F || strength < 0.01F)
            return;
        Corner[] upper = null;
        for (int ring = 0; ring <= DOME_RINGS; ring++)
        {
            float share = (float) ring / DOME_RINGS;
            Corner[] lower = new Corner[segments + 1];
            for (int i = 0; i <= segments; i++)
            {
                float around = (float) i / segments;
                Vec3 normal = onDome(DOME_ANGLE * share, around * Mth.TWO_PI);
                Vec3 at = origin.add(normal.scale(radius));
                // From the middle one looks straight at all of it, so some light is left there for the caster.
                float bright = strength * (0.16F + 0.24F * share * share + 0.9F * canvas.outline(at, normal)) * AbilityEffect.rise(radius, 0.5F, 3F);
                lower[i] = new Corner(at, around * 4F, share * 2F - time * 0.05F, colour.whiter(0.2F).times(bright));
            }
            if (upper != null)
                for (int i = 0; i < segments; i++)
                    canvas.wisps(upper[i], upper[i + 1], lower[i + 1], lower[i]);
            upper = lower;
        }
    }

    /** The points of a level ring, which rises and falls by the waves twice around and is turned by an angle. */
    static List<Vec3> ring(Vec3 middle, double radius, double waves, double turn, int points)
    {
        List<Vec3> ring = new ArrayList<>(points);
        for (int i = 0; i < points; i++)
        {
            double angle = (double) i / points * Mth.TWO_PI;
            ring.add(middle.add(Math.cos(angle) * radius, waves * Math.sin(angle * 2D + turn), Math.sin(angle) * radius));
        }
        return ring;
    }

    /** Light at the edges of what somebody sees, which only they are to see. */
    static void veil(GlowCanvas canvas, LivingEntity viewer, float partial, float drift, Light edge)
    {
        Vec3 view = viewer.getViewVector(partial);
        Vec3 right = view.cross(new Vec3(0D, 1D, 0D));
        right = right.lengthSqr() < 1.0E-4D ? new Vec3(1D, 0D, 0D) : right.normalize();
        Vec3 up = right.cross(view);
        double open = Math.tan(Math.toRadians(Minecraft.getInstance().options.fov().get() * 0.5D));
        Vec3 wide = right.scale(1.5D * open);
        Vec3 high = up.scale(open);
        Vec3 middle = viewer.getEyePosition(partial).add(view);
        Light clear = edge.times(0F);
        for (int i = 0; i < VEIL_SEGMENTS; i++)
        {
            double angle = (double) i / VEIL_SEGMENTS * Mth.TWO_PI;
            double next = (double) (i + 1) / VEIL_SEGMENTS * Mth.TWO_PI;
            Vec3 from = wide.scale(Math.cos(angle)).add(high.scale(Math.sin(angle)));
            Vec3 to = wide.scale(Math.cos(next)).add(high.scale(Math.sin(next)));
            float u = (float) i / VEIL_SEGMENTS * 4F;
            float beside = u + 4F / VEIL_SEGMENTS;
            canvas.wisps(new Corner(middle.add(from.scale(VEIL_INNER)), u, drift, clear), new Corner(middle.add(to.scale(VEIL_INNER)), beside, drift, clear),
                new Corner(middle.add(to.scale(VEIL_OUTER)), beside, drift + 1F, edge), new Corner(middle.add(from.scale(VEIL_OUTER)), u, drift + 1F, edge));
        }
    }

    /** A smooth curve through all the points, with this many steps from each to the next. */
    static List<Vec3> curve(List<Vec3> points, int steps)
    {
        List<Vec3> curve = new ArrayList<>(points.size() * steps);
        for (int i = 0; i < points.size() - 1; i++)
        {
            Vec3 from = points.get(i);
            Vec3 to = points.get(i + 1);
            Vec3 before = points.get(Math.max(0, i - 1));
            Vec3 after = points.get(Math.min(points.size() - 1, i + 2));
            for (int step = 0; step < steps; step++)
            {
                double t = (double) step / steps;
                double square = t * t;
                double cube = square * t;
                // The curve of Catmull and Rom
                curve.add(before.scale(-0.5D * cube + square - 0.5D * t).add(from.scale(1.5D * cube - 2.5D * square + 1D)).add(to.scale(-1.5D * cube + 2D * square + 0.5D * t))
                    .add(after.scale(0.5D * cube - 0.5D * square)));
            }
        }
        if (!points.isEmpty())
            curve.add(points.get(points.size() - 1));
        return curve;
    }

    /** Draws branches of bark, or the leaves on them, in the light of the place they grow at. */
    static final class Branches
    {
        private static final ResourceLocation BARK = ResourceLocation.withDefaultNamespace("textures/block/dark_oak_log.png");
        private static final ResourceLocation LEAVES = ResourceLocation.withDefaultNamespace("textures/block/azalea_leaves.png");
        private static final int SIDES = 5;

        private final VertexConsumer consumer;
        private final Matrix4f pose;
        private final Vec3 eye;
        private final ClientLevel world;

        Branches(PoseStack poseStack, MultiBufferSource buffers, Camera camera, ClientLevel world, boolean leaves)
        {
            consumer = buffers.getBuffer(RenderType.entityCutoutNoCull(leaves ? LEAVES : BARK));
            pose = poseStack.last().pose();
            eye = camera.getPosition();
            this.world = world;
        }

        /** A round branch through all the points that grows thinner from the first to the last. */
        void draw(List<Vec3> points, double fromWidth, double toWidth)
        {
            int last = points.size() - 1;
            Vec3 right = null;
            Vec3[] before = null;
            double run = 0D;
            for (int i = 0; i <= last; i++)
            {
                Vec3 along = points.get(Math.min(last, i + 1)).subtract(points.get(Math.max(0, i - 1)));
                if (along.lengthSqr() < 1.0E-8D)
                    continue;
                along = along.normalize();
                // Each ring is turned like the one before, so that the bark does not twist.
                right = across(along, right);
                Vec3 up = right.cross(along);
                Vec3[] outwards = new Vec3[SIDES + 1];
                double width = Mth.lerp((double) i / last, fromWidth, toWidth);
                Vec3[] ring = new Vec3[SIDES + 1];
                for (int corner = 0; corner <= SIDES; corner++)
                {
                    double angle = (double) (corner % SIDES) / SIDES * Mth.TWO_PI;
                    outwards[corner] = right.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
                    ring[corner] = points.get(i).add(outwards[corner].scale(width));
                }
                double next = i == 0 ? 0D : run + points.get(i).distanceTo(points.get(i - 1));
                int light = light(points.get(i));
                if (before != null)
                    bark(before, ring, outwards, (float) run, (float) next, light);
                before = ring;
                run = next;
            }
        }

        /** The direction across the branch that is nearest to the one of the ring before, if there is one. */
        private static Vec3 across(Vec3 along, @Nullable Vec3 before)
        {
            Vec3 side;
            if (before != null)
                side = before.subtract(along.scale(before.dot(along)));
            else
                side = along.cross(Math.abs(along.y) < 0.9D ? new Vec3(0D, 1D, 0D) : new Vec3(1D, 0D, 0D));
            return side.lengthSqr() < 1.0E-8D ? new Vec3(1D, 0D, 0D) : side.normalize();
        }

        /** The bark between two rings. */
        private void bark(Vec3[] from, Vec3[] to, Vec3[] outwards, float run, float next, int light)
        {
            for (int corner = 0; corner < SIDES; corner++)
            {
                float u = (float) corner / SIDES;
                float beside = (corner + 1F) / SIDES;
                corner(from[corner], u, run, light, outwards[corner]);
                corner(from[corner + 1], beside, run, light, outwards[corner + 1]);
                corner(to[corner + 1], beside, next, light, outwards[corner + 1]);
                corner(to[corner], u, next, light, outwards[corner]);
            }
        }

        /** A leaf that hangs at the point and reaches out from there. */
        void leaf(Vec3 at, Vec3 out, double width)
        {
            Vec3 side = out.cross(new Vec3(0D, 1D, 0D));
            if (side.lengthSqr() < 1.0E-8D)
                return;
            side = side.normalize().scale(width);
            Vec3 up = new Vec3(0D, 1D, 0D);
            int light = light(at);
            corner(at.subtract(side), 0F, 0F, light, up);
            corner(at.add(side), 0.5F, 0F, light, up);
            corner(at.add(out).add(side), 0.5F, 0.5F, light, up);
            corner(at.add(out).subtract(side), 0F, 0.5F, light, up);
        }

        private int light(Vec3 at)
        {
            return LevelRenderer.getLightColor(world, BlockPos.containing(at.x, at.y + 0.3D, at.z));
        }

        private void corner(Vec3 at, float u, float v, int light, Vec3 normal)
        {
            Vector3f seen = pose.transformPosition((float) (at.x - eye.x), (float) (at.y - eye.y), (float) (at.z - eye.z), new Vector3f());
            Vector3f turned = pose.transformDirection((float) normal.x, (float) normal.y, (float) normal.z, new Vector3f());
            VertexPlatform.vertex(consumer, seen.x, seen.y, seen.z, 1F, 1F, 1F, 1F, u, v, OverlayTexture.NO_OVERLAY, light, turned.x, turned.y, turned.z);
        }
    }

    /** The ground around a place, over which walls and lines of light run. */
    record Ground(ClientLevel world, Vec3 origin, double feet)
    {
        /** A low wall of light that follows the ground, with the ground behind it glowing for a moment. */
        void wall(GlowCanvas canvas, Light colour, float radius, float time, int segments, float strength, float height)
        {
            if (radius < 0.6F || strength < 0.01F)
                return;
            Vec3[] foot = new Vec3[segments + 1];
            Vec3[] behind = new Vec3[segments + 1];
            float inner = Math.max(0.3F, radius - 3.5F);
            for (int i = 0; i <= segments; i++)
            {
                double around = (double) (i % segments) / segments * Mth.TWO_PI;
                foot[i] = at(Math.cos(around) * radius, Math.sin(around) * radius);
                behind[i] = at(Math.cos(around) * inner, Math.sin(around) * inner);
            }
            Light dark = colour.times(0F);
            Light lit = colour.whiter(0.15F).times(strength * 0.9F);
            Light floor = colour.times(strength * 0.55F);
            List<Vec3> line = new ArrayList<>();
            for (int i = 0; i <= segments; i++)
            {
                if (i < segments && foot[i] != null && foot[i + 1] != null && Math.abs(foot[i].y - foot[i + 1].y) < 2.5D)
                {
                    float u = (float) i / segments * 10F;
                    float next = (float) (i + 1) / segments * 10F;
                    float rise = height * (0.8F + 0.2F * Mth.sin(i * 1.7F + time * 0.9F));
                    canvas.wisps(new Corner(foot[i], u, time * 0.06F, lit), new Corner(foot[i + 1], next, time * 0.06F, lit), new Corner(foot[i + 1].add(0D, rise, 0D), next, 0.5F + time * 0.06F, dark),
                        new Corner(foot[i].add(0D, rise, 0D), u, 0.5F + time * 0.06F, dark));
                    if (behind[i] != null && behind[i + 1] != null)
                        canvas.wisps(new Corner(foot[i], u, 0F, floor), new Corner(foot[i + 1], next, 0F, floor), new Corner(behind[i + 1], next, 0.6F, dark), new Corner(behind[i], u, 0.6F, dark));
                    line.add(foot[i]);
                    continue;
                }
                // The line breaks off where the ground does.
                if (foot[i] != null)
                    line.add(foot[i]);
                edge(canvas, colour, line, strength);
                line.clear();
            }
        }

        private static void edge(GlowCanvas canvas, Light colour, List<Vec3> line, float strength)
        {
            canvas.path(line, false, 0.5D, colour.times(strength * 0.7F));
            canvas.path(line, false, 0.16D, colour.whiter(0.7F).times(strength));
        }

        /** @return the point on the ground at this offset from the caster, or null where there is none near their height */
        @Nullable
        Vec3 at(double x, double z)
        {
            double height = AbilityGround.height(world, origin.x + x, feet, origin.z + z, 4, 6);
            return Double.isNaN(height) ? null : new Vec3(origin.x + x, height + 0.07D, origin.z + z);
        }
    }
}
