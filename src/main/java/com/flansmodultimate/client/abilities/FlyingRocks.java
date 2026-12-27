package com.flansmodultimate.client.abilities;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Lumps of the ground that are thrown up and fall back, or hang in the air for as long as something holds them. Nothing but a picture. */
final class FlyingRocks
{
    private static final double GRAVITY = 0.05D;
    private static final int MOST = 90;
    private static final int LONGEST = 80;
    /** Ticks in which a rock that hangs in the air gets up there. */
    private static final float LIFT_TICKS = 26F;

    private final ClientLevel world;
    private final List<Rock> rocks = new ArrayList<>();

    private static final class Rock
    {
        private final BlockState state;
        private final Vec3 from;
        private final Vec3 velocity;
        private final float size;
        private final float turn;
        private final Vec3 axis;
        private final int light;
        /** Blocks above the ground it hangs at, 0 for one that is thrown */
        private final double hanging;
        private float born;
        private float letGo = Float.POSITIVE_INFINITY;

        // One argument per property
        @SuppressWarnings("java:S107")
        private Rock(BlockState state, Vec3 from, Vec3 velocity, float size, float turn, Vec3 axis, int light, double hanging, float born)
        {
            this.state = state;
            this.from = from;
            this.velocity = velocity;
            this.size = size;
            this.turn = turn;
            this.axis = axis;
            this.light = light;
            this.hanging = hanging;
            this.born = born;
        }

        private Vec3 at(float time)
        {
            float life = time - born;
            if (hanging <= 0D)
                return from.add(velocity.scale(life)).add(0D, -GRAVITY * 0.5D * life * life, 0D);
            float held = Math.min(time, letGo) - born;
            float share = Mth.clamp(held / LIFT_TICKS, 0F, 1F);
            double height = hanging * share * share * (3F - 2F * share) + 0.12D * Mth.sin(held * 0.12F + turn * 40F) * share;
            float falling = Math.max(0F, time - letGo);
            return from.add(0D, height - GRAVITY * 0.5D * falling * falling, 0D);
        }

        private boolean isOver(float time)
        {
            float life = time - Math.max(born, Float.isInfinite(letGo) ? born : letGo);
            if (hanging > 0D && Float.isInfinite(letGo))
                return false;
            return life > LONGEST || life > 2F && at(time).y < from.y - size;
        }
    }

    FlyingRocks(ClientLevel world)
    {
        this.world = world;
    }

    /** Tears a lump out of the ground at the place and throws it. */
    void fling(Random random, Vec3 at, Vec3 velocity, float size, float time)
    {
        add(random, at, velocity, size, 0D, time);
    }

    /** Lifts a lump out of the ground at the place, which stays in the air at this height until all are let go. */
    void lift(Random random, Vec3 at, double height, float size, float time)
    {
        add(random, at, Vec3.ZERO, size, height, time);
    }

    private void add(Random random, Vec3 at, Vec3 velocity, float size, double hanging, float time)
    {
        double ground = AbilityGround.height(world, at.x, at.y, at.z, 2, 4);
        if (Double.isNaN(ground) || rocks.size() >= MOST)
            return;
        BlockPos below = BlockPos.containing(at.x, ground - 0.05D, at.z);
        BlockState state = world.getBlockState(below);
        if (state.isAir() || state.getRenderShape() != RenderShape.MODEL || state.hasBlockEntity())
            return;
        Vec3 axis = Arcs.aside(random, 2D);
        rocks.add(new Rock(state, new Vec3(at.x, ground - size * 0.4D, at.z), velocity, size, (random.nextFloat() - 0.5F) * (hanging > 0D ? 0.1F : 0.6F),
            axis.lengthSqr() < 1.0E-4D ? new Vec3(0D, 1D, 0D) : axis.normalize(), LevelRenderer.getLightColor(world, below.above()), hanging, time));
    }

    /** Whatever hangs in the air falls. */
    void letGo(float time)
    {
        for (Rock rock : rocks)
            rock.letGo = Math.min(rock.letGo, time);
    }

    void tick(float time)
    {
        rocks.removeIf(rock -> rock.isOver(time));
    }

    boolean isEmpty()
    {
        return rocks.isEmpty();
    }

    // Both versions of the game still draw a single block like this; the ones meant to replace it belong to the loaders.
    @SuppressWarnings({"deprecation", "java:S1874"})
    void render(PoseStack poseStack, MultiBufferSource buffers, Camera camera, float time)
    {
        for (Rock rock : rocks)
        {
            Vec3 at = rock.at(time).subtract(camera.getPosition());
            float turned = rock.turn * (time - rock.born);
            poseStack.pushPose();
            poseStack.translate(at.x, at.y + rock.size * 0.5D, at.z);
            poseStack.mulPose(Axis.YP.rotation((float) rock.axis.y * turned + rock.turn * 20F));
            poseStack.mulPose(Axis.XP.rotation((float) rock.axis.x * turned + rock.turn * 9F));
            poseStack.mulPose(Axis.ZP.rotation((float) rock.axis.z * turned));
            poseStack.scale(rock.size, rock.size, rock.size);
            poseStack.translate(-0.5F, -0.5F, -0.5F);
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(rock.state, poseStack, buffers, rock.light, OverlayTexture.NO_OVERLAY);
            poseStack.popPose();
        }
    }
}
