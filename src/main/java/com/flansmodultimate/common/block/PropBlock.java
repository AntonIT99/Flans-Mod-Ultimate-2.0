package com.flansmodultimate.common.block;

import com.flansmodultimate.common.block.entity.PropBlockEntity;
import com.flansmodultimate.common.types.PropType;
import com.flansmodultimate.platform.block.FlanEntityBlock;
import lombok.Getter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

/** A decorative block of a content pack. It faces the way its placer looked; a wall prop hangs on the block in that direction. */
@SuppressWarnings({"deprecation", "java:S110"}) // Supported 1.20.1 hooks; the class extends Minecraft's existing block hierarchy.
public class PropBlock extends FlanEntityBlock implements IFlanBlock<PropType>
{
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    /** Minecraft takes a factor of zero for no slowdown at all; this one is as slow as a cobweb. */
    private static final double MIN_CONTACT_SPEED = 0.05D;

    @Getter
    protected final PropType configType;
    /** Indexed by {@link Direction#get2DDataValue()}. */
    private final VoxelShape[] shapes = new VoxelShape[4];

    public PropBlock(PropType type)
    {
        super(properties(type).noOcclusion());
        configType = type;
        for (Direction facing : Direction.Plane.HORIZONTAL)
            shapes[facing.get2DDataValue()] = shape(type.getHitbox(), facing);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    /** Block properties every shape of prop shares. */
    static Properties properties(PropType type)
    {
        BlockBehaviour.Properties properties = BlockBehaviour.Properties.of().mapColor(mapColour(type.getMaterial())).sound(sound(type.getMaterial()))
            .strength(type.getHardness(), type.getBlastResistance()).lightLevel(state -> type.getLightLevel());
        return type.isSolid() ? properties : properties.noCollission();
    }

    private static SoundType sound(PropType.Material material)
    {
        return switch (material)
        {
            case STONE -> SoundType.STONE;
            case WOOD -> SoundType.WOOD;
            case METAL -> SoundType.METAL;
            case CLOTH -> SoundType.WOOL;
            case SAND -> SoundType.SAND;
            case GRAVEL -> SoundType.GRAVEL;
            case GLASS -> SoundType.GLASS;
            case GRASS -> SoundType.GRASS;
        };
    }

    private static MapColor mapColour(PropType.Material material)
    {
        return switch (material)
        {
            case STONE, GRAVEL -> MapColor.STONE;
            case WOOD -> MapColor.WOOD;
            case METAL -> MapColor.METAL;
            case CLOTH -> MapColor.WOOL;
            case SAND -> MapColor.SAND;
            case GLASS -> MapColor.NONE;
            case GRASS -> MapColor.GRASS;
        };
    }

    /** Turns a hitbox written for a prop facing north to another facing. */
    static VoxelShape shape(float[] hitbox, Direction facing)
    {
        double x1 = hitbox[0];
        double z1 = hitbox[2];
        double x2 = hitbox[3];
        double z2 = hitbox[5];
        return switch (facing)
        {
            case EAST -> box(16D - z2, hitbox[1], x1, 16D - z1, hitbox[4], x2);
            case SOUTH -> box(16D - x2, hitbox[1], 16D - z2, 16D - x1, hitbox[4], 16D - z1);
            case WEST -> box(z1, hitbox[1], 16D - x2, z2, hitbox[4], 16D - x1);
            default -> box(x1, hitbox[1], z1, x2, hitbox[4], z2);
        };
    }

    @Override
    @NotNull
    public PropBlock asBlock()
    {
        return this;
    }

    @Override
    public BlockEntity newBlockEntity(@NotNull BlockPos pos, @NotNull BlockState state)
    {
        return new PropBlockEntity(pos, state);
    }

    @Override
    @NotNull
    public RenderShape getRenderShape(@NotNull BlockState state)
    {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder)
    {
        builder.add(FACING);
    }

    @Override
    @NotNull
    public BlockState rotate(@NotNull BlockState state, @NotNull Rotation rotation)
    {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    @NotNull
    public BlockState mirror(@NotNull BlockState state, @NotNull Mirror mirror)
    {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    @NotNull
    public VoxelShape getShape(@NotNull BlockState state, @NotNull BlockGetter level, @NotNull BlockPos pos, @NotNull CollisionContext context)
    {
        return shapes[state.getValue(FACING).get2DDataValue()];
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(@NotNull BlockPlaceContext context)
    {
        if (configType.getMount() != PropType.Mount.WALL)
            return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
        for (Direction direction : context.getNearestLookingDirections())
        {
            if (!direction.getAxis().isHorizontal())
                continue;
            BlockState state = defaultBlockState().setValue(FACING, direction);
            if (state.canSurvive(context.getLevel(), context.getClickedPos()))
                return state;
        }
        return null;
    }

    /** The direction of the block this prop rests on, or {@code null} when it needs none. */
    @Nullable
    private Direction supportDirection(BlockState state)
    {
        return switch (configType.getMount())
        {
            case FREE -> null;
            case FLOOR -> Direction.DOWN;
            case WALL -> state.getValue(FACING);
        };
    }

    @Override
    public boolean canSurvive(@NotNull BlockState state, @NotNull LevelReader level, @NotNull BlockPos pos)
    {
        Direction direction = supportDirection(state);
        if (direction == null)
            return true;
        BlockPos support = pos.relative(direction);
        return level.getBlockState(support).isFaceSturdy(level, support, direction.getOpposite());
    }

    @Override
    @NotNull
    public BlockState updateShape(@NotNull BlockState state, @NotNull Direction direction, @NotNull BlockState neighborState, @NotNull LevelAccessor level, @NotNull BlockPos pos,
        @NotNull BlockPos neighborPos)
    {
        if (direction == supportDirection(state) && !state.canSurvive(level, pos))
            return Blocks.AIR.defaultBlockState();
        return super.updateShape(state, direction, neighborState, level, pos, neighborPos);
    }

    @Override
    public void entityInside(@NotNull BlockState state, @NotNull Level level, @NotNull BlockPos pos, @NotNull Entity entity)
    {
        if (!(entity instanceof LivingEntity))
            return;
        if (configType.getContactSlowdown() > 0F)
        {
            double speed = Math.max(MIN_CONTACT_SPEED, 1D - configType.getContactSlowdown());
            entity.makeStuckInBlock(state, new Vec3(speed, speed, speed));
        }
        if (configType.getContactDamage() > 0F && !level.isClientSide)
            entity.hurt(level.damageSources().cactus(), configType.getContactDamage());
    }

    /** Content packs define these blocks, so no loot table exists for them. */
    @Override
    @NotNull
    public List<ItemStack> getDrops(@NotNull BlockState state, @NotNull LootParams.Builder params)
    {
        return List.of(new ItemStack(this));
    }
}
