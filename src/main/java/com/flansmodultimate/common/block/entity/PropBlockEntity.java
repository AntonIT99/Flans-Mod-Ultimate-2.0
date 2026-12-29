package com.flansmodultimate.common.block.entity;

import com.flansmodultimate.FlansModBlocks;
import com.flansmodultimate.common.block.PropBlock;
import com.flansmodultimate.common.block.PropDoorBlock;
import com.flansmodultimate.common.driveables.ParticleEmitter;
import com.flansmodultimate.common.types.PackBlockType;
import com.flansmodultimate.hooks.ClientHooks;
import com.flansmodultimate.platform.block.FlanBlockEntity;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Lets a prop draw its 3D model. It saves nothing: the block knows the type, the facing and whether a door is open. */
public class PropBlockEntity extends FlanBlockEntity
{
    /** Models may be several blocks larger than their block, such as a telephone pole or a wrecked car. */
    private static final double RENDER_REACH = 8D;
    /** The effects are small, so nobody sees them from farther away. */
    private static final double PARTICLE_RANGE = 48D;
    private static final int PHASES = 1200;
    private static final Vec3 BLOCK_CENTRE = new Vec3(0.5D, 0D, 0.5D);

    /** How far a door has opened on this client, from 0 to 1, now and one tick ago; negative until its first tick. */
    private float openness = -1F;
    private float previousOpenness = -1F;

    public PropBlockEntity(BlockPos pos, BlockState state)
    {
        super(FlansModBlocks.propBlockEntity.get(), pos, state);
    }

    @Nullable
    public PackBlockType getPackBlockType()
    {
        return getBlockState().getBlock() instanceof PropBlock block ? block.getConfigType() : null;
    }

    /** Sets props of the same type apart, so that they do not all blink and puff in the same tick. */
    public int getPhase()
    {
        return Math.floorMod(Mth.getSeed(worldPosition), PHASES);
    }

    /** How far a door has opened, from 0 to 1. It starts and stops gently. */
    public float getOpenness(float partialTick)
    {
        if (openness < 0F)
            return isOpen(getBlockState()) ? 1F : 0F;
        return (float) Mth.smoothstep(Mth.lerp(partialTick, previousOpenness, openness));
    }

    private static boolean isOpen(BlockState state)
    {
        return state.hasProperty(PropDoorBlock.OPEN) && state.getValue(PropDoorBlock.OPEN);
    }

    private void moveDoor(BlockState state, PackBlockType type)
    {
        float target = isOpen(state) ? 1F : 0F;
        previousOpenness = openness < 0F ? target : openness;
        openness = Mth.approach(previousOpenness, target, 1F / type.getDoorTime());
    }

    /** Each client moves the doors and makes the particles itself; the server knows nothing of them. */
    public static void clientTick(Level level, BlockPos pos, BlockState state, PropBlockEntity prop)
    {
        PackBlockType type = prop.getPackBlockType();
        if (type == null)
            return;
        if (type.getDoor() != PackBlockType.Door.NONE)
            prop.moveDoor(state, type);
        if (type.getEmitters().isEmpty() || level.getNearestPlayer(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, PARTICLE_RANGE, player -> true) == null)
            return;
        long time = level.getGameTime() + prop.getPhase();
        for (ParticleEmitter emitter : type.getEmitters())
        {
            if (time % emitter.getEmitRate() == 0)
                emit(level.random, pos, state.getValue(PropBlock.FACING), emitter);
        }
    }

    private static void emit(RandomSource random, BlockPos pos, Direction facing, ParticleEmitter emitter)
    {
        Vec3 spread = new Vec3((random.nextFloat() - 0.5F) * emitter.getExtents().x, (random.nextFloat() - 0.5F) * emitter.getExtents().y, (random.nextFloat() - 0.5F) * emitter.getExtents().z);
        Vec3 origin = turn(new Vec3(emitter.getOrigin().x, emitter.getOrigin().y, emitter.getOrigin().z).add(spread).subtract(BLOCK_CENTRE), facing).add(BLOCK_CENTRE);
        Vec3 velocity = turn(new Vec3(emitter.getVelocityVector().x, emitter.getVelocityVector().y, emitter.getVelocityVector().z), facing);
        ClientHooks.RENDER.spawnParticle(emitter.getParticleType(), pos.getX() + origin.x, pos.getY() + origin.y, pos.getZ() + origin.z, velocity.x, velocity.y, velocity.z, 1F);
    }

    /** Turns a vector written for a prop facing north to another facing. */
    public static Vec3 turn(Vec3 vector, Direction facing)
    {
        return switch (facing)
        {
            case EAST -> new Vec3(-vector.z, vector.y, vector.x);
            case SOUTH -> new Vec3(-vector.x, vector.y, -vector.z);
            case WEST -> new Vec3(vector.z, vector.y, -vector.x);
            default -> vector;
        };
    }

    /** Overrides a Forge method on 1.20.1; on 1.21.1 the renderer passes it on, so there is no annotation. */
    @SuppressWarnings("java:S1161") // The overridden method exists on Forge only.
    public AABB getRenderBoundingBox()
    {
        return new AABB(worldPosition).inflate(RENDER_REACH);
    }
}
