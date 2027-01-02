package com.flansmodultimate.client.render.effects;

import com.flansmodultimate.client.outside.SceneLocal;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.driveables.DriveablePart;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.types.HullDeflectorType;
import com.flansmodultimate.platform.render.ShaderPlatform;
import com.mojang.blaze3d.vertex.PoseStack;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** The light of hull deflector shields where something strikes them: a ring that runs over the hull through a honeycomb of short arcs. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DeflectorEffects
{
    private static final int MAX_EFFECTS = 64;
    /** A hit glows for this long and a tick longer per block of its radius, so that the light outlasts the fireball of a torpedo. */
    private static final int HIT_TICKS = 10;
    private static final int BREAK_TICKS = 24;
    private static final float HALF = 0.6F;
    private static final float WEAK = 0.35F;
    private static final float EMPTY = 0.1F;
    private static final Light ORANGE = Light.of(0xFF9426);
    private static final Light RED = Light.of(0xFF2A18);
    private static final double RING_WIDTH = 0.05D;
    private static final double EDGE_WIDTH = 0.022D;
    /** Lines far away keep about this width on the screen. */
    private static final double WIDTH_PER_DISTANCE = 0.0012D;

    private static final SceneLocal<List<Strike>> STRIKES = new SceneLocal<>(ArrayList::new);

    private static final class Strike
    {
        private final Driveable driveable;
        private final DeflectorSurface surface;
        private final float radius;
        private final Light light;
        private final int duration;
        private final float[] shine;
        private int age;

        private Strike(Driveable driveable, DeflectorSurface surface, float radius, Light light, int duration)
        {
            this.driveable = driveable;
            this.surface = surface;
            this.radius = radius;
            this.light = light;
            this.duration = duration;
            Random random = new Random();
            shine = new float[surface.edges().size()];
            for (int i = 0; i < shine.length; i++)
                shine[i] = 0.35F + 0.65F * random.nextFloat();
        }
    }

    /** Where the model of a driveable is within a frame. */
    private record Pose(Vec3 root, Vec3 right, Vec3 up, Vec3 back)
    {
        private static Pose of(Driveable driveable, float partialTick)
        {
            Vec3 root = driveable.modelLocalToWorld(Vec3.ZERO, partialTick);
            return new Pose(root, driveable.modelLocalToWorld(new Vec3(1D, 0D, 0D), partialTick).subtract(root), driveable.modelLocalToWorld(new Vec3(0D, 1D, 0D), partialTick).subtract(root),
                driveable.modelLocalToWorld(new Vec3(0D, 0D, 1D), partialTick).subtract(root));
        }

        private Vec3 at(Vec3 local)
        {
            return root.add(right.scale(local.x)).add(up.scale(local.y)).add(back.scale(local.z));
        }
    }

    public static void strike(Driveable driveable, HullDeflectorType type, Vec3 point, Vec3 normal, float radius, float strength, boolean broke)
    {
        List<AABB> boxes = new ArrayList<>();
        for (DriveablePart part : driveable.getDriveableData().getParts().values())
            if (part.getBox() != null && !driveable.isDefinedAndDestroyed(part.getType()))
                boxes.add(driveable.partBoxModelLocal(part.getBox()));
        List<Strike> strikes = STRIKES.get();
        if (strikes.size() >= MAX_EFFECTS)
            strikes.remove(0);
        strikes.add(new Strike(driveable, new DeflectorSurface(boxes, point, normal, radius), radius, broke ? RED.whiter(0.25F) : colour(Light.of(type.getColour()), strength),
            broke ? BREAK_TICKS : HIT_TICKS + Math.round(radius)));
    }

    /** @return blue for a strong shield, then orange and red, as portable shields show their strength */
    static Light colour(Light full, float strength)
    {
        if (strength >= WEAK)
            return blend(ORANGE, full, (strength - WEAK) / (HALF - WEAK));
        return blend(RED, ORANGE, (strength - EMPTY) / (WEAK - EMPTY));
    }

    private static Light blend(Light from, Light to, float share)
    {
        float part = Mth.clamp(share, 0F, 1F);
        return new Light(Mth.lerp(part, from.red(), to.red()), Mth.lerp(part, from.green(), to.green()), Mth.lerp(part, from.blue(), to.blue()));
    }

    /** Client side, once per tick. */
    public static void tick()
    {
        if (!STRIKES.get().isEmpty())
            STRIKES.get().removeIf(strike -> ++strike.age >= strike.duration || strike.driveable.isRemoved() || strike.driveable.level() != Minecraft.getInstance().level);
    }

    /** Forgets every light, as when the player leaves the world. */
    public static void reset()
    {
        STRIKES.get().clear();
    }

    public static void render(PoseStack poseStack, MultiBufferSource.BufferSource buffers, Camera camera, float partialTick)
    {
        if (STRIKES.get().isEmpty() || ShaderPlatform.isRenderingShadowPass())
            return;
        GlowCanvas canvas = new GlowCanvas(poseStack, buffers, camera);
        for (Strike strike : STRIKES.get())
            render(canvas, strike, Pose.of(strike.driveable, partialTick), Math.min(1F, (strike.age + partialTick) / strike.duration));
        canvas.finish();
    }

    private static void render(GlowCanvas canvas, Strike strike, Pose pose, float progress)
    {
        float left = 1F - progress;
        float front = 1F - left * left;
        Vec3 centre = pose.at(strike.surface.centre());
        double distant = WIDTH_PER_DISTANCE * canvas.getCameraPosition().distanceTo(centre);
        canvas.spot(centre, strike.radius * (0.35D + 0.25D * progress), strike.light.whiter(0.5F).times(left * left * left));
        renderRing(canvas, strike, pose, front, Math.max(distant, strike.radius * RING_WIDTH), strike.light.times(left));
        double width = Math.max(distant, strike.radius * EDGE_WIDTH);
        List<DeflectorSurface.Edge> edges = strike.surface.edges();
        for (int i = 0; i < edges.size(); i++)
        {
            DeflectorSurface.Edge edge = edges.get(i);
            Light light = strike.light.times(edgeLight(edge.distance(), front) * left * strike.shine[i]);
            canvas.line(pose.at(edge.from()), pose.at(edge.to()), width, width, light, light);
        }
    }

    /** Edges flare up as the ring passes them and then glow on faintly, less so towards the rim. */
    static float edgeLight(float distance, float front)
    {
        float apart = (distance - front) / 0.2F;
        float flare = (float) Math.exp(-apart * apart);
        return (flare + (distance < front ? 0.35F : 0F)) * (1F - 0.5F * distance);
    }

    private static void renderRing(GlowCanvas canvas, Strike strike, Pose pose, float front, double width, Light light)
    {
        Vec3 last = ringPoint(strike, pose, DeflectorSurface.SPOKES - 1, front);
        for (int spoke = 0; spoke < DeflectorSurface.SPOKES; spoke++)
        {
            Vec3 next = ringPoint(strike, pose, spoke, front);
            if (last != null && next != null)
                canvas.beam(last, next, width, light, light);
            last = next;
        }
    }

    @Nullable
    private static Vec3 ringPoint(Strike strike, Pose pose, int spoke, float front)
    {
        Vec3 local = strike.surface.ring(spoke, front);
        return local == null ? null : pose.at(local);
    }
}
