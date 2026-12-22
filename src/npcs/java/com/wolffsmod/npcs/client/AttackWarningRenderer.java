package com.wolffsmod.npcs.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.wolffsmod.npcs.network.AttackWarningPacket;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.joml.Matrix4f;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/**
 * Draws the markings of {@link AttackWarning}: a red disc laid over the ground as wide as the blast, which deepens as the
 * round closes in and flashes once it is about to land.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AttackWarningRenderer
{
    private static final Map<Integer, Shown> ACTIVE = new HashMap<>();
    /** Markings kept at once; a barrage beyond them is not drawn. */
    private static final int MAX_WARNINGS = 48;
    private static final double MAX_DISTANCE = 160D;
    private static final int SEGMENTS = 32;
    private static final int RINGS = 3;
    /** Blocks above the ground the disc floats, against flicker. */
    private static final double LIFT = 0.03D;
    /** Blocks above and below its centre the disc looks for the ground. */
    private static final double SEARCH_UP = 2.5D;
    private static final double SEARCH_DOWN = 3.5D;
    private static final float BORDER = 0.15F;
    private static final float RED = 1F;
    private static final float GREEN = 0.18F;
    private static final float BLUE = 0.1F;

    /** Where a disc is drawn: into which buffer, round which centre, and seen from where. */
    private record Frame(Matrix4f matrix, VertexConsumer buffer, Vec3 centre, Vec3 eye)
    {}

    /** A marking and the heights of the ground under it, found again when its centre moves. */
    private static final class Shown
    {
        private final AttackWarning warning;
        private double[][] heights;
        private Vec3 measured;

        private Shown(AttackWarning warning)
        {
            this.warning = warning;
        }
    }

    public static void receive(AttackWarningPacket packet)
    {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || packet.radius() <= 0F || ACTIVE.size() >= MAX_WARNINGS && !ACTIVE.containsKey(packet.entityId()))
            return;
        ACTIVE.put(packet.entityId(), new Shown(new AttackWarning(packet.impact(), packet.radius(), level.getGameTime(), packet.ticks())));
    }

    public static void clear()
    {
        ACTIVE.clear();
    }

    public static void render(PoseStack pose, Camera camera, float partialTick)
    {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (ACTIVE.isEmpty() || level == null || minecraft.player == null)
            return;
        long now = level.getGameTime();
        ACTIVE.entrySet().removeIf(entry -> !stays(level, entry.getKey(), entry.getValue().warning, now));
        if (ACTIVE.isEmpty())
            return;
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        VertexConsumer buffer = buffers.getBuffer(RenderType.debugQuads());
        Vec3 eye = camera.getPosition();
        for (Shown shown : ACTIVE.values())
        {
            AttackWarning warning = shown.warning;
            if (warning.getCentre().distanceToSqr(eye) > MAX_DISTANCE * MAX_DISTANCE)
                continue;
            if (shown.heights == null || shown.measured.distanceToSqr(warning.getCentre()) > 0.0625D)
            {
                shown.heights = heights(level, minecraft.player, warning);
                shown.measured = warning.getCentre();
            }
            draw(pose.last().pose(), buffer, shown, eye, now, partialTick);
        }
        buffers.endBatch(RenderType.debugQuads());
    }

    private static boolean stays(ClientLevel level, int id, AttackWarning warning, long now)
    {
        Entity round = level.getEntity(id);
        if (round == null || round.isRemoved())
            return warning.update(null, false, now);
        boolean resting = round.onGround() || round.getDeltaMovement().lengthSqr() < 0.0025D;
        return warning.update(round.position(), resting, now);
    }

    /** @return the height of the ground at each ring and segment of the disc, the centre being ring 0 */
    private static double[][] heights(ClientLevel level, Entity viewer, AttackWarning warning)
    {
        Vec3 centre = warning.getCentre();
        double[][] heights = new double[RINGS + 1][SEGMENTS];
        for (int ring = 0; ring <= RINGS; ring++)
        {
            double distance = warning.getRadius() * ring / RINGS;
            for (int segment = 0; segment < SEGMENTS; segment++)
            {
                double angle = Math.PI * 2D * segment / SEGMENTS;
                double x = centre.x + Math.cos(angle) * distance;
                double z = centre.z + Math.sin(angle) * distance;
                var hit = level.clip(new ClipContext(new Vec3(x, centre.y + SEARCH_UP, z), new Vec3(x, centre.y - SEARCH_DOWN, z), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, viewer));
                heights[ring][segment] = (hit.getType() == HitResult.Type.MISS ? centre.y : hit.getLocation().y) + LIFT;
            }
        }
        return heights;
    }

    private static void draw(Matrix4f matrix, VertexConsumer buffer, Shown shown, Vec3 eye, long now, float partialTick)
    {
        AttackWarning warning = shown.warning;
        float progress = warning.progress(now, partialTick);
        float flash = warning.imminent(now, partialTick) ? 0.75F + 0.25F * (float) Math.sin((now + partialTick) * 1.2F) : 1F;
        float fill = (0.12F + 0.26F * progress) * flash;
        float edge = (0.55F + 0.4F * progress) * flash;
        float radius = warning.getRadius();
        Frame frame = new Frame(matrix, buffer, warning.getCentre(), eye);
        for (int ring = 0; ring < RINGS; ring++)
        {
            float inner = radius * ring / RINGS;
            float outer = radius * (ring + 1) / RINGS;
            band(frame, shown.heights[ring], shown.heights[ring + 1], inner, outer, fill);
        }
        double[] rim = shown.heights[RINGS];
        band(frame, rim, rim, Math.max(0F, radius - BORDER), radius, edge);
    }

    /** Draws the ring between two radii, each with the ground heights measured for it. */
    private static void band(Frame frame, double[] innerHeights, double[] outerHeights, float inner, float outer, float alpha)
    {
        for (int segment = 0; segment < SEGMENTS; segment++)
        {
            int next = (segment + 1) % SEGMENTS;
            vertex(frame, segment, inner, innerHeights[segment], alpha);
            vertex(frame, segment, outer, outerHeights[segment], alpha);
            vertex(frame, next, outer, outerHeights[next], alpha);
            vertex(frame, next, inner, innerHeights[next], alpha);
        }
    }

    private static void vertex(Frame frame, int segment, float distance, double height, float alpha)
    {
        double angle = Math.PI * 2D * segment / SEGMENTS;
        float x = (float) (frame.centre.x + Math.cos(angle) * distance - frame.eye.x);
        float y = (float) (height - frame.eye.y);
        float z = (float) (frame.centre.z + Math.sin(angle) * distance - frame.eye.z);
        frame.buffer.vertex(frame.matrix, x, y, z).color(RED, GREEN, BLUE, alpha).endVertex();
    }
}
