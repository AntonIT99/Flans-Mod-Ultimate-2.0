package com.flansmodultimate.common.entity;

import com.flansmodultimate.FlansModEntities;
import com.flansmodultimate.common.block.PropBlock;
import com.flansmodultimate.common.block.entity.PropBlockEntity;
import com.flansmodultimate.common.types.PackBlockType;
import com.flansmodultimate.platform.entity.FlanSpawnEntity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Holds a player who sits on a prop, such as a chair. Nobody sees it, and it is gone as soon as the player stands up. */
@SuppressWarnings("java:S2160") // Entities are equal by their ID.
public final class PropSeat extends FlanSpawnEntity
{
    /** Height of the underside of a sitting player's thighs above their feet. */
    private static final double THIGH_HEIGHT = 0.6D;
    /** How far a sitting player can turn their head and upper body to either side, as in a boat. */
    private static final float MAX_TURN = 105F;
    private static final double SEARCH_REACH = 2D;
    /** Models are built around the middle of the block's floor. */
    private static final Vec3 BLOCK_CENTRE = new Vec3(0.5D, 0D, 0.5D);

    /** The prop, on the server. */
    @Nullable
    private BlockPos prop;
    @Nullable
    private Block block;
    /** Where the player stood before they sat down. */
    @Nullable
    private Vec3 origin;

    public PropSeat(EntityType<?> type, Level level)
    {
        super(type, level);
        noPhysics = true;
    }

    /** Lets a player sit down on a prop, on the server. Returns whether the seat was free. */
    public static boolean sitDown(Player player, BlockPos pos, BlockState state, PackBlockType type)
    {
        Level level = player.level();
        if (type.getSeat() == null || player.isPassenger() || !level.getEntitiesOfClass(PropSeat.class, new AABB(pos).inflate(SEARCH_REACH), seat -> pos.equals(seat.prop) && seat.isVehicle()).isEmpty())
            return false;
        PropSeat seat = new PropSeat(FlansModEntities.propSeatEntity.get(), level);
        seat.prop = pos.immutable();
        seat.block = state.getBlock();
        seat.origin = player.position();
        Direction facing = state.getValue(PropBlock.FACING);
        Vec3 place = position(pos, facing, type.getSeat());
        seat.moveTo(place.x, place.y, place.z, facing.toYRot() + type.getSeatRotation(), 0F);
        if (!level.addFreshEntity(seat))
            return false;
        if (player.startRiding(seat))
            return true;
        seat.discard();
        return false;
    }

    /** Where the seat is in the world; {@code seat} is in sixteenths of a block, for a prop facing north. */
    static Vec3 position(BlockPos pos, Direction facing, float[] seat)
    {
        Vec3 place = new Vec3(seat[0] / 16D, seat[1] / 16D, seat[2] / 16D);
        return PropBlockEntity.turn(place.subtract(BLOCK_CENTRE), facing).add(BLOCK_CENTRE).add(Vec3.atLowerCornerOf(pos));
    }

    @Override
    public void tick()
    {
        super.tick();
        if (level().isClientSide)
            return;
        if (prop == null || block == null || !level().getBlockState(prop).is(block))
            ejectPassengers();
        if (!isVehicle())
            discard();
    }

    @Override
    protected void addPassenger(@NotNull Entity passenger)
    {
        super.addPassenger(passenger);
        passenger.setYRot(getYRot());
        passenger.yRotO = getYRot();
        passenger.setYHeadRot(getYRot());
        turnWithSeat(passenger);
    }

    @Override
    protected void positionRider(@NotNull Entity passenger, @NotNull MoveFunction move)
    {
        if (!hasPassenger(passenger))
            return;
        move.accept(passenger, getX(), getY() - THIGH_HEIGHT, getZ());
        turnWithSeat(passenger);
    }

    @Override
    public void onPassengerTurned(@NotNull Entity passenger)
    {
        turnWithSeat(passenger);
    }

    private void turnWithSeat(Entity passenger)
    {
        passenger.setYBodyRot(getYRot());
        float turn = Mth.wrapDegrees(passenger.getYRot() - getYRot());
        float allowed = Mth.clamp(turn, -MAX_TURN, MAX_TURN);
        passenger.yRotO += allowed - turn;
        passenger.setYRot(passenger.getYRot() + allowed - turn);
        passenger.setYHeadRot(passenger.getYRot());
    }

    /** Back to where the player came from, unless something stands there now. */
    @Override
    @NotNull
    public Vec3 getDismountLocationForPassenger(@NotNull LivingEntity passenger)
    {
        if (origin != null && level().noCollision(passenger, passenger.getLocalBoundsForPose(passenger.getPose()).move(origin)))
            return origin;
        return new Vec3(getX(), getY(), getZ());
    }

    @Override
    protected void readAdditionalSaveData(@NotNull CompoundTag tag)
    {
        // Never saved.
    }

    @Override
    protected void addAdditionalSaveData(@NotNull CompoundTag tag)
    {
        // Never saved.
    }
}
